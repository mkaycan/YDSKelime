package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsSection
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
import kotlin.random.Random

/**
 * Gerçek Room v5 şemasından (schemas/.../5.json) v6'ya MIGRATION_5_6 geçişini,
 * mevcut kullanıcı ilerlemesinin korunduğunu, geçmiş deneme sınavı kaydını ve
 * bağımsız deneme cümlelerinin quiz/kart cümleleriyle çakışmadığını doğrular.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration5To6Test {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before fun setUp() {
        createV5()
        db = AppDatabase.create(context)
        repo = Repository(context, db) { "2026-12-18" }
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    private fun createV5() {
        context.deleteDatabase(AppDatabase.NAME)
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/5.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v5 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v5.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length()) {
                    v5.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v5.execSQL(setup.getString(i))

            v5.beginTransaction()
            val sampleWords = WordImporter.parse(WordImporter.readAsset(context)).take(20)
            sampleWords.forEachIndexed { i, r ->
                v5.execSQL(
                    "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, " +
                        "imageFile, emoji, needsReview, groupIndex, position, studied, inReviewList, " +
                        "timesCorrect, timesWrong, exampleGlosses, grammarNote, isFavorite, isStuck, isUser, " +
                        "frequencyRank, partOfSpeech, usageFunction, usageReason) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf(
                        r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm,
                        null, r.emoji, 0, i / 10, i % 10, if (i < 10) 1 else 0, if (i < 2) 1 else 0,
                        if (i < 10) 4 else 0, if (i < 2) 1 else 0, r.glosses, r.grammarNote,
                        if (i == 3) 1 else 0, if (i == 4) 1 else 0, 0,
                        r.frequencyRank, r.partOfSpeech, r.usageFunction, r.usageReason,
                    ),
                )
            }
            v5.execSQL("INSERT INTO app_state VALUES (1, 1, 1, '0', 1, 40, 38, 2, 6, '2026-12-18', '')")
            v5.execSQL("INSERT INTO quiz_results VALUES (1, 'STUDY', 1000, 38, 2, '1,2')")
            v5.setTransactionSuccessful()
            v5.endTransaction()
            v5.version = 5
        }
    }

    @Test fun `v5 ten v6 ya geciste ilerleme korunur ve gecmis yds denemeleri kaydedilip okunur`() = runBlocking {
        repo.ensureInitialized()

        // Mevcut kullanıcı ilerlemesi eksiksiz korunur
        assertEquals(10, repo.studiedWordIds().size)
        assertEquals(2, repo.reviewListIds().size)
        val lists = repo.reviewListsFlow().first()
        assertEquals(1, lists.favorite.size)
        assertEquals(1, lists.stuck.size)
        val st = db.state().get()!!
        assertEquals(1, st.nextGroup)
        assertEquals(1, st.completedStudies)
        assertEquals(WordImporter.CONTENT_VERSION, st.contentVersion)
        assertTrue(repo.ydsExamsFlow().first().isEmpty())

        // Bağımsız 5 şıklı YDS denemesi üret, bir kısmını doğru/yanlış/boş çözüp kaydet
        val bank = repo.ydsBank()
        val gen = YdsExamGenerator(bank, Random(11))
        val studied = repo.studiedWordIds().toSet()
        val firstExam = gen.generate(studied, YdsExamSize.MINI, repo.ydsUsageMap())
        assertEquals(20, firstExam.questions.size)
        assertFalse(firstExam.usedRecycledItems)

        val answers = firstExam.questions.mapIndexed { idx, q ->
            val sel = when {
                idx < 14 -> q.correctIndex
                idx < 17 -> (q.correctIndex + 1) % 5
                else -> YdsAnswer.BLANK_OPTION
            }
            YdsAnswer(q, sel)
        }
        val examId = repo.saveYdsExam(YdsExamSize.MINI, answers, createdAt = 1_700_000_000_000L)

        // Geçmiş listeden ve detay sorgusundan eksiksiz geri gelir
        val history = repo.ydsExamsFlow().first()
        assertEquals(1, history.size)
        assertEquals(examId, history.single().id)
        assertEquals(14, history.single().correctCount)
        assertEquals(3, history.single().wrongCount)
        assertEquals(3, history.single().blankCount)
        assertEquals(70, history.single().scorePercent)

        val detail = repo.ydsExamRecord(examId)
        assertNotNull(detail)
        assertEquals(20, detail!!.answers.size)
        assertEquals(firstExam.questions.map { it.id }, detail.answers.map { it.question.id })
        assertEquals(14, detail.answers.count { it.correct })
        assertEquals(3, detail.answers.count { it.isWrong })
        assertEquals(3, detail.answers.count { it.isBlank })

        // Sonraki yeni sınavda önceki denemede sorulan HİÇBİR soru tekrar gelmez
        val usageAfterFirst = repo.ydsUsageMap()
        val secondExam = gen.generate(studied, YdsExamSize.MINI, usageAfterFirst)
        assertEquals(20, secondExam.questions.size)
        val firstIds = firstExam.questions.map { it.id }.toSet()
        val secondIds = secondExam.questions.map { it.id }.toSet()
        assertTrue("İkinci deneme tamamen yeni sorulardan oluşmalı", (firstIds intersect secondIds).isEmpty())

        // Yeniden çözüm (sourceExamId) aynı soruları ayrı kayıt olarak saklar
        val replayQuestions = gen.prepareReplay(detail.answers.map { it.question })
        val replayAnswers = replayQuestions.map { YdsAnswer(it, it.correctIndex) }
        val replayId = repo.saveYdsExam(YdsExamSize.MINI, replayAnswers, sourceExamId = examId, createdAt = 1_700_000_100_000L)
        val history2 = repo.ydsExamsFlow().first()
        assertEquals(2, history2.size)
        assertEquals(replayId, history2.first().id)
        assertEquals(examId, history2.first().sourceExamId)
        assertEquals(100, history2.first().scorePercent)

        // Çalışmaları sıfırlama geçmiş denemeleri de temizler
        repo.resetProgress(deleteUserWords = false)
        assertTrue(repo.ydsExamsFlow().first().isEmpty())
        assertTrue(repo.ydsUsageMap().isEmpty())
    }

    @Test fun `gercek yds_exam asset cumleleri words json quiz cumleleriyle hic cakismaz`() = runBlocking {
        repo.ensureInitialized()
        val pool = repo.pool()
        val bank = repo.ydsBank()

        fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ").trim('"', '\'', '.', ',', ';', ':', '!', '?', ' ')
        val quizSentences = HashSet<String>(pool.size * 2)
        for (w in pool) {
            if (w.exampleEn.isNotBlank()) quizSentences += norm(w.exampleEn)
            if (w.exampleTr.isNotBlank()) quizSentences += norm(w.exampleTr)
        }

        val allItems = bank.cloze + bank.prepConj + bank.translation + bank.restatement + bank.passages.flatMap { it.questions }
        assertTrue("Bankada en az 140 bağımsız soru olmalı", allItems.size >= 140)
        assertTrue("Bankada en az 6 Cloze Test paragrafı olmalı", bank.clozePassages.size >= 6)
        assertEquals(6, YdsSection.entries.size)
        for (it in allItems) {
            assertFalse("Prompt çakışması: ${it.id}", norm(it.prompt) in quizSentences)
            if ("_____" in it.prompt) {
                val filled = it.prompt.replace("_____", it.options[it.correctIndex])
                assertFalse("Boşluk tamamlanınca çakışma: ${it.id}", norm(filled) in quizSentences)
            }
            for (opt in it.options) {
                assertFalse("Şık çakışması: ${it.id}", norm(opt) in quizSentences)
            }
        }
        for (pg in bank.passages) {
            for (sent in pg.text.split(Regex("(?<=[.!?])\\s+"))) {
                assertFalse("Paragraf cümlesi çakışması: ${pg.id}", norm(sent) in quizSentences)
            }
        }
        for (cp in bank.clozePassages) {
            for (sent in cp.renderForBlanks(0).split(Regex("(?<=[.!?])\\s+"))) {
                assertFalse("Cloze paragraf cümlesi çakışması: ${cp.id}", norm(sent) in quizSentences)
            }
        }
    }
}
