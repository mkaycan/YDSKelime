package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.GrammarMatcher
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizGenerator
import com.ydskelime.app.domain.Word
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/**
 * Gerçek Room v6 şemasından (schemas/.../6.json) v7'ye MIGRATION_6_7 geçişini,
 * kullanıcı ilerlemesi + geçmiş YDS deneme kaydının korunmasını,
 * Drive kelimeleri + eş anlamlılar (synonyms) senkronizasyonunu ve Gramer kartlarını doğrular.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration6To7Test {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before fun setUp() {
        createV6()
        db = AppDatabase.create(context)
        repo = Repository(context, db) { "2026-12-23" }
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    private fun createV6() {
        context.deleteDatabase(AppDatabase.NAME)
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/6.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v6 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v6.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length()) {
                    v6.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v6.execSQL(setup.getString(i))

            v6.beginTransaction()
            val sampleWords = WordImporter.parse(WordImporter.readAsset(context)).take(20)
            sampleWords.forEachIndexed { i, r ->
                v6.execSQL(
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
            v6.execSQL("INSERT INTO app_state VALUES (1, 1, 1, '0', 1, 40, 38, 2, 7, '2026-12-23', '')")
            v6.execSQL("INSERT INTO quiz_results VALUES (1, 'STUDY', 1000, 38, 2, '1,2')")
            v6.execSQL("INSERT INTO yds_exams VALUES (1, 1700000000000, 'MINI', 15, 12, 2, 1, 80, NULL)")
            v6.setTransactionSuccessful()
            v6.endTransaction()
            v6.version = 6
        }
    }

    @Test fun `v6 dan v7 ye geciste ilerleme korunur, yeni kelimeler ve es anlamlilar dolar`() = runBlocking {
        repo.ensureInitialized()

        // Mevcut kullanıcı ilerlemesi ve YDS sınav geçmişi korunur
        assertEquals(10, repo.studiedWordIds().size)
        assertEquals(2, repo.reviewListIds().size)
        val lists = repo.reviewListsFlow().first()
        assertEquals(1, lists.favorite.size)
        assertEquals(1, lists.stuck.size)
        assertEquals(1, repo.ydsExamsFlow().first().size)

        val st = db.state().get()!!
        assertEquals(1, st.nextGroup)
        assertEquals(1, st.completedStudies)
        assertEquals(WordImporter.CONTENT_VERSION, st.contentVersion)

        // Yeni Drive kelimeleri eklendi ve eş anlamlılar doldu
        val pool = repo.pool()
        assertTrue("Havuzda en az 2880 kelime olmalı: ${pool.size}", pool.size >= 2880)
        val withSyns = pool.count { it.synonymList.isNotEmpty() }
        assertTrue("En az 2600 kelimenin eş anlamlısı olmalı: $withSyns", withSyns >= 2600)

        val abolish = pool.first { it.word.equals("abolish", ignoreCase = true) }
        assertTrue(abolish.synonymList.any { it.equals("eliminate", ignoreCase = true) })

        val inViewOf = pool.first { it.word.equals("in view of", ignoreCase = true) }
        assertEquals("prep", inViewOf.partOfSpeech)
        assertTrue(inViewOf.synonymList.isNotEmpty())
        assertTrue(inViewOf.usageFunction.isNotBlank())
    }

    @Test fun `gramer kartlari cevrimdisi yuklenir ve tum zorunlu alanlari tasir`() = runBlocking {
        val topics = repo.grammarTopics()
        assertEquals("42 alt başlıklı gramer kartı olmalı", 42, topics.size)
        assertEquals(topics.map { it.order }.sorted(), topics.map { it.order })
        val categories = topics.map { it.category }.toSet()
        assertTrue("En az 12 ana gramer başlığı olmalı: ${categories.size}", categories.size >= 12)
        assertTrue(topics.count { it.category == "Tenses" } >= 6)
        var conjEntries = 0
        var prepEntries = 0
        for (t in topics) {
            assertTrue(t.title.isNotBlank())
            assertTrue(t.summary.isNotBlank())
            assertTrue(t.keyPatterns.size >= 3)
            assertTrue("${t.id} açıklama boş olmamalı", t.explanation.isNotBlank())
            assertTrue("${t.id} önemli vurgular >= 2 olmalı", t.keyHighlights.size >= 2)
            assertTrue("${t.id} orta seviye örnekler >= 2 olmalı", t.intermediateExamples.size >= 2)
            assertTrue("${t.id} YDS örnekleri >= 2 olmalı", t.ydsExamples.size >= 2)
            assertTrue(t.tactics.size >= 2)
            assertTrue(t.commonTraps.size >= 2)
            if (t.category == "Conjunctions") {
                assertTrue("${t.id} tekil bağlaç tanımları >= 5 olmalı", t.entries.size >= 5)
                conjEntries += t.entries.size
            }
            if (t.category == "Prepositions") {
                assertTrue("${t.id} tekil edat tanımları >= 5 olmalı", t.entries.size >= 5)
                prepEntries += t.entries.size
            }
        }
        assertTrue("Tekil bağlaç tanımı >= 50 olmalı: $conjEntries", conjEntries >= 50)
        assertTrue("Tekil edat tanımı >= 30 olmalı: $prepEntries", prepEntries >= 30)
    }

    @Test fun `tum havuz kelimelerinin gramer eslesmeleri gecerli gramer kartina gider`() = runBlocking {
        repo.ensureInitialized()
        val topicsById = repo.grammarTopics().associateBy { it.id }
        val pool = repo.pool()
        var withNote = 0
        var matched = 0
        for (w in pool) {
            if (w.grammarNote.isNotBlank()) withNote++
            val topicId = GrammarMatcher.matchTopicId(w)
            if (topicId != null) {
                assertTrue("Geçersiz gramer kartı eşleşmesi: word=${w.word}, id=$topicId", topicId in topicsById)
                matched++
            }
        }
        assertTrue("Havuzdaki gramer notlu kelimelerin >= %95'i eşleşmeli ($matched / $withNote)", matched * 100 >= withNote * 95)
    }

    @Test fun `quiz uretici es anlamli kelimeleri celdirici olarak secmez`() {
        val target = Word(1, "abolish", "yürürlükten kaldırmak", synonyms = "eliminate, annul")
        val synWord = Word(2, "eliminate", "ortadan kaldırmak", synonyms = "abolish")
        val others = (3..10).map { i -> Word(i, "word$i", "farklı anlam $i") }
        val gen = QuizGenerator(listOf(target, synWord) + others, Random(42))
        repeat(20) {
            val distractors = gen.pickDistractors(target, QuestionType.TR_TO_EN)
            assertFalse("Eş anlamlı çeldirici seçilmemeli", distractors.any { it.id == synWord.id })
        }
    }
}
