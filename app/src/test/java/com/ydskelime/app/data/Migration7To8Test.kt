package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.YdsExamSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Gerçek Room v7 şemasından (schemas/.../7.json) v8'e MIGRATION_7_8 geçişini,
 * mevcut kullanıcı ilerlemesi + geçmiş YDS denemelerinin korunmasını,
 * 7/14/28 zorunlu deneme eşiğinin geriye dönük kilit oluşturmamasını,
 * numaralı Türkçe anlamların virgüllü biçime temizlenmesini,
 * yeni gramer ilerleme + gramer quiz tablolarını ve eş anlamlı indeksini doğrular.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration7To8Test {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before fun setUp() {
        createV7()
        db = AppDatabase.create(context)
        repo = Repository(context, db) { "2026-12-28" }
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    private fun createV7() {
        context.deleteDatabase(AppDatabase.NAME)
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/7.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v7 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v7.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length()) {
                    v7.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v7.execSQL(setup.getString(i))

            v7.beginTransaction()
            val sampleWords = WordImporter.parse(WordImporter.readAsset(context)).take(20)
            sampleWords.forEachIndexed { i, r ->
                val legacyTurkish = if (r.id == 8) "1) Erişim, Giriş 2) Yol" else r.turkish
                v7.execSQL(
                    "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, " +
                        "imageFile, emoji, needsReview, groupIndex, position, studied, inReviewList, " +
                        "timesCorrect, timesWrong, exampleGlosses, grammarNote, isFavorite, isStuck, isUser, " +
                        "frequencyRank, partOfSpeech, usageFunction, usageReason, synonyms) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf(
                        r.id, r.word, legacyTurkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm,
                        null, r.emoji, 0, i / 10, i % 10, if (i < 10) 1 else 0, if (i < 2) 1 else 0,
                        if (i < 10) 4 else 0, if (i < 2) 1 else 0, r.glosses, r.grammarNote,
                        if (i == 3) 1 else 0, if (i == 4) 1 else 0, 0,
                        r.frequencyRank, r.partOfSpeech, r.usageFunction, r.usageReason, r.synonyms,
                    ),
                )
            }
            // 10 çalışma tamamlamış mevcut kullanıcı (10 -> eşik 7 geçmiş sayılmalı, geriye dönük kilit olmamalı)
            v7.execSQL("INSERT INTO app_state VALUES (1, 10, 1, '9', 10, 400, 360, 289, 10, '2026-12-28', '')")
            v7.execSQL("INSERT INTO quiz_results VALUES (1, 'STUDY', 1000, 38, 2, '1,2')")
            v7.execSQL("INSERT INTO yds_exams VALUES (1, 1700000000000, 'MINI', 15, 12, 2, 1, 80, NULL)")
            v7.execSQL(
                "INSERT INTO yds_exam_questions (examId, position, itemId, bankGroupId, section, prompt, " +
                    "optionsJson, correctIndex, selectedIndex, explanation, passageTitle, passageText, wordId, askedAt) " +
                    "VALUES (1, 0, 'cl_001', 'cl_001', 'CLOZE', 'Sample _____ stem.', " +
                    "'[\"a\",\"b\",\"c\",\"d\",\"e\"]', 0, 0, 'Açıklama', NULL, NULL, NULL, 1700000000000)",
            )
            v7.setTransactionSuccessful()
            v7.endTransaction()
            v7.version = 7
        }
    }

    @Test fun `v7 den v8 e geciste ilerleme korunur, geriye donuk kilit olusmaz ve anlamlar temizlenir`() = runBlocking {
        repo.ensureInitialized()

        assertEquals(10, repo.studiedWordIds().size)
        assertEquals(2, repo.reviewListIds().size)
        val lists = repo.reviewListsFlow().first()
        assertEquals(1, lists.favorite.size)
        assertEquals(1, lists.stuck.size)
        assertEquals(1, repo.ydsExamsFlow().first().size)

        val st = db.state().get()!!
        assertEquals(10, st.completedStudies)
        assertEquals(7, st.lastMandatoryExamMilestone)
        assertEquals(WordImporter.CONTENT_VERSION, st.contentVersion)

        // Geriye dönük zorunlu sınav kilidi olmamalı; sonraki zorunlu sınav 14'te (4 çalışma kaldı, Orta Deneme)
        val status = repo.status()
        assertEquals(StudyGate.OPEN, status.gate)
        assertEquals(YdsExamSize.MEDIUM to 4, StudyRules.nextMandatoryExamInfo(status.progress))

        // Eski sınav kaydı yeni alanlar boş/varsayılan olarak sorunsuz okunur
        val oldExam = repo.ydsExamRecord(1L)
        assertNotNull(oldExam)
        assertEquals(1, oldExam!!.answers.size)
        assertEquals("", oldExam.answers.single().question.sentenceTr)

        // Tüm 3.109 kelimede 1- / 2) biçiminde numaralı Türkçe anlam kalmamış olmalı
        val pool = repo.pool()
        assertEquals(3109, pool.size)
        val numberedRe = Regex("(?:^|\\s)[1-9]\\s*[-.)]\\s*")
        val remaining = pool.filter { numberedRe.containsMatchIn(it.turkish) }
        assertTrue("Numaralı Türkçe anlam kalmamalı: ${remaining.take(5).map { it.word to it.turkish }}", remaining.isEmpty())
        val access = pool.first { it.id == 8 }
        assertEquals("Erişim, Giriş, Yol", access.turkish)

        // v5.1 eksik eş anlamlı kartları ve YDS öncelikli sıralama doğrulanır
        val index = repo.wordIdIndex()
        for (addedWord in listOf("change", "cause", "continue", "suitable", "since")) {
            assertNotNull("Yeni eş anlamlı kartı veritabanında olmalı: $addedWord", index[addedWord])
        }
        val entitiesByWord = db.words().all().associateBy { it.word.lowercase() }
        assertTrue(entitiesByWord.getValue("change").frequencyRank < entitiesByWord.getValue("airport").frequencyRank)
        assertTrue(entitiesByWord.getValue("since").partOfSpeech == "conj" && entitiesByWord.getValue("since").usageReason.isNotBlank())
    }

    @Test fun `gramer ilerleme, 5 sikli gramer quiz, cloze bankasi ve es anlamli indeksi calisir`() = runBlocking {
        repo.ensureInitialized()

        // Eş anlamlı indeksi DB'deki kelimeyi O(1) bulur, olmayanı null döner
        val index = repo.wordIdIndex()
        assertTrue(index.size >= 2800)
        val abolish = repo.pool().first { it.id == 1 }
        val eliminateId = index["eliminate"]
        assertNotNull("eliminate veritabanında bulunmalı", eliminateId)
        assertTrue(abolish.synonymList.any { it.equals("eliminate", ignoreCase = true) })
        assertEquals(null, index["nonexistent_synonym_xyz"])

        // Gramer ilerleme ve 5 şıklı quiz kayıtları kalıcıdır
        assertTrue(repo.grammarProgressFlow().first().isEmpty())
        repo.markGrammarTopicCompleted("inv_negative_adverbs", "Inversion")
        repo.recordGrammarTopicReview("inv_negative_adverbs", "Inversion")
        val progress = repo.grammarProgressFlow().first()
        assertEquals(1, progress.size)
        assertTrue(progress["inv_negative_adverbs"]!!.completed)
        assertEquals(2, progress["inv_negative_adverbs"]!!.reviewCount)

        val quizzes = repo.grammarQuizQuestions()
        assertEquals("42 konu x (4 paragraf + tekil sorular) = 322 gramer sınav sorusu olmalı", 322, quizzes.size)
        val categories = repo.grammarTopics().map { it.category }.toSet()
        for (cat in categories) {
            val catQs = quizzes.filter { it.category == cat }
            assertTrue("$cat için en az 10 soru olmalı", catQs.size >= 10)
            assertTrue(catQs.all { it.options.size == 5 && it.sentenceTr.isNotBlank() && it.tips.isNotBlank() })
            assertEquals(4, catQs.map { it.questionType }.toSet().size)
        }
        val topicIds = repo.grammarTopics().map { it.id }
        for (tid in topicIds) {
            val tQs = quizzes.filter { it.grammarTopicId == tid }
            val pQs = tQs.filter { it.questionType == com.ydskelime.app.domain.GrammarQuizType.PARAGRAPH_CLOZE }
            assertEquals("$tid için 4 paragraf boşluğu olmalı", 4, pQs.size)
            assertTrue("$tid için en az 3 tekil soru olmalı", tQs.size - pQs.size >= 3)
            assertTrue(pQs.all { it.passageText.isNotBlank() && it.passageTitle.isNotBlank() })
        }

        repo.saveGrammarQuizResult("Inversion", totalQuestions = 5, correctCount = 4, finishedAt = 3000L)
        val results = repo.grammarQuizResultsFlow().first()
        assertEquals(1, results.size)
        assertEquals("Inversion", results.single().category)
        assertEquals(4, results.single().correctCount)

        // Gerçek YDS bankasında 6 Cloze Test paragrafı ve zengin inceleme alanları eksiksiz
        val bank = repo.ydsBank()
        assertEquals(6, bank.clozePassages.size)
        assertTrue(bank.clozePassages.all { it.blanks.size == 5 && it.textTr.isNotBlank() })
        val allSingles = bank.cloze + bank.prepConj + bank.translation + bank.restatement
        assertTrue(allSingles.all { it.sentenceTr.isNotBlank() && it.tips.isNotBlank() && it.grammarTopicIds.isNotEmpty() })
    }
}
