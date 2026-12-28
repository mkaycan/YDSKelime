package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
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
 * Gerçek Room v8 şemasından (schemas/.../8.json) v9'a MIGRATION_8_9 geçişini,
 * mevcut kullanıcı ilerlemesi + gramer ilerlemesi + geçmiş YDS denemelerinin korunmasını,
 * clientId geriye dönük dolumunu ve yerel değişikliklerde syncDirty/updatedAt işaretlemesini doğrular.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration8To9Test {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository
    private var mutationCount = 0

    @Before fun setUp() {
        mutationCount = 0
        createV8()
        db = AppDatabase.create(context)
        repo = Repository(context, db, today = { "2026-12-28" }, onLocalMutation = { mutationCount++ })
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    private fun createV8() {
        context.deleteDatabase(AppDatabase.NAME)
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/8.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v8 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v8.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length()) {
                    v8.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v8.execSQL(setup.getString(i))

            v8.beginTransaction()
            val sampleWords = WordImporter.parse(WordImporter.readAsset(context)).take(12)
            sampleWords.forEachIndexed { i, r ->
                v8.execSQL(
                    "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, " +
                        "imageFile, emoji, needsReview, groupIndex, position, studied, inReviewList, " +
                        "timesCorrect, timesWrong, exampleGlosses, grammarNote, isFavorite, isStuck, isUser, " +
                        "frequencyRank, partOfSpeech, usageFunction, usageReason, synonyms) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf(
                        r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm,
                        null, r.emoji, 0, i / 10, i % 10, if (i < 6) 1 else 0, if (i < 2) 1 else 0,
                        if (i < 6) 3 else 0, if (i < 2) 1 else 0, r.glosses, r.grammarNote,
                        if (i == 2) 1 else 0, if (i == 3) 1 else 0, 0,
                        r.frequencyRank, r.partOfSpeech, r.usageFunction, r.usageReason, r.synonyms,
                    ),
                )
            }
            v8.execSQL("INSERT INTO app_state VALUES (1, 2, 1, '1', 7, 210, 190, 311, 12, '2026-12-28', '', 7)")
            v8.execSQL("INSERT INTO quiz_results VALUES (1, 'STUDY', 1700000001000, 28, 2, '1,2')")
            v8.execSQL("INSERT INTO yds_exams VALUES (1, 1700000002000, 'MINI', 20, 16, 3, 1, 80, NULL)")
            v8.execSQL(
                "INSERT INTO yds_exam_questions (examId, position, itemId, bankGroupId, section, prompt, " +
                    "optionsJson, correctIndex, selectedIndex, explanation, passageTitle, passageText, wordId, askedAt, " +
                    "sentenceTr, tips, grammarTopicIdsCsv, wordIdsCsv) " +
                    "VALUES (1, 0, 'cl_001', 'cl_001', 'CLOZE', 'Sample _____ stem.', " +
                    "'[\"a\",\"b\",\"c\",\"d\",\"e\"]', 0, 0, 'Açıklama', NULL, NULL, NULL, 1700000002000, " +
                    "'Örnek çeviri', 'İpucu', 'tenses_present_simple', '1')",
            )
            v8.execSQL("INSERT INTO grammar_progress VALUES ('tenses_present_simple', 'Tenses', 1, 1700000003000, 2)")
            v8.execSQL("INSERT INTO grammar_quiz_results VALUES (1, 'Tenses', 1700000004000, 5, 4, 80)")
            v8.setTransactionSuccessful()
            v8.endTransaction()
            v8.version = 8
        }
    }

    @Test fun `v8 den v9 a geciste tum ilerleme korunur ve clientId doldurulur`() = runBlocking {
        repo.ensureInitialized()

        assertEquals(6, repo.studiedWordIds().size)
        assertEquals(2, repo.reviewListIds().size)
        val lists = repo.reviewListsFlow().first()
        assertEquals(1, lists.favorite.size)
        assertEquals(1, lists.stuck.size)

        // Geriye dönük deterministik clientId dolumu (MIGRATION_8_9)
        val quiz = db.results().all().single()
        assertEquals("qr_1_1700000001000", quiz.clientId)

        val exam = db.ydsExams().allExams().single()
        assertEquals("and_1_1700000002000", exam.clientId)
        val fullExam = repo.ydsExamRecord(exam.id)
        assertNotNull(fullExam)
        assertEquals("Örnek çeviri", fullExam!!.answers.single().question.sentenceTr)

        val gProg = db.grammarProgress().all().single()
        assertEquals("tenses_present_simple", gProg.topicId)
        assertTrue(gProg.completed)
        assertEquals(2, gProg.reviewCount)

        val gQuiz = db.grammarQuizResults().all().single()
        assertEquals("gqr_1_1700000004000", gQuiz.clientId)
        assertEquals(4, gQuiz.correctCount)

        val state = db.state().get()!!
        assertEquals(7, state.completedStudies)
        assertEquals(7, state.lastMandatoryExamMilestone)
    }

    @Test fun `yerel degisiklikler updatedAt ve syncDirty isaretler, callback tetikler`() = runBlocking {
        repo.ensureInitialized()
        val beforeMutations = mutationCount

        val targetId = repo.pool().first().id
        repo.setFavorite(targetId, true)
        val updatedWord = db.words().byIds(listOf(targetId)).single()
        assertTrue(updatedWord.isFavorite)
        assertTrue(updatedWord.syncDirty)
        assertTrue(updatedWord.updatedAt > 0L)
        assertTrue(mutationCount > beforeMutations)

        db.words().clearSyncDirty(listOf(targetId))
        val cleared = db.words().byIds(listOf(targetId)).single()
        assertFalse(cleared.syncDirty)

        // Yeni gramer quiz kaydı benzersiz clientId üretir
        repo.saveGrammarQuizResult("Inversion", 5, 5, 1700000009000L)
        val allGQuizzes = db.grammarQuizResults().all()
        assertEquals(2, allGQuizzes.size)
        assertTrue(allGQuizzes.all { it.clientId.isNotBlank() })
        assertEquals(2, allGQuizzes.map { it.clientId }.toSet().size)
    }
}
