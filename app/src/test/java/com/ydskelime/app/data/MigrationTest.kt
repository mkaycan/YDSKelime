package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.Answer
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Gerçek v1 şemasıyla (app/schemas/.../1.json) kurulan ve ilerleme içeren bir veritabanı, uygulamanın
 * kendi [AppDatabase.create] yolu ile açılır. Room açılışta şemayı doğrular; uyuşmazlıkta test düşer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var day = "2026-12-14"
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before fun setUp() {
        createV1()
        db = AppDatabase.create(context)
        repo = Repository(context, db) { day }
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    /** 1124 kelime, 113 grup; ilk 2 grup çalışılmış, 5 kelime tekrar listesinde. */
    private fun createV1() {
        context.deleteDatabase(AppDatabase.NAME)
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v1 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v1.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length())
                    v1.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v1.execSQL(setup.getString(i))
            v1.beginTransaction()
            WordImporter.parse(WordImporter.readAsset(context)).take(1124).forEachIndexed { i, r ->
                v1.execSQL(
                    "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, " +
                        "emoji, needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf(r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm, null,
                        r.emoji, 0, i / 10, i % 10, if (i < 20) 1 else 0, if (i < 5) 1 else 0, if (i < 20) 3 else 0, 0),
                )
            }
            v1.execSQL("INSERT INTO app_state VALUES (1, 2, 2, '0,1', 2, 60, 55, 113)")
            v1.execSQL("INSERT INTO quiz_results VALUES (1, 'STUDY', 123, 28, 2, '1,2')")
            v1.setTransactionSuccessful()
            v1.endTransaction()
            v1.version = 1
        }
    }

    @Test fun `gecis ilerlemeyi korur, yeni kelimeler calisilmamis havuza eklenir`() = runBlocking {
        val before = (1..20).associateWith { (it - 1) / 10 to (it - 1) % 10 }
        repo.ensureInitialized()
        val all = db.words().all()
        assertEquals(3109, all.size)
        assertEquals((1..20).toSet(), all.filter { it.studied }.map { it.id }.toSet())
        assertEquals((1..5).toSet(), repo.reviewListIds())
        all.filter { it.id <= 20 }.forEach {
            assertEquals(before[it.id], it.groupIndex to it.position)
            assertEquals(3, it.timesCorrect)
        }
        val st = db.state().get()!!
        assertEquals(listOf(2, 2, 2, 60, 55), listOf(st.nextGroup, st.studiesSinceReview, st.completedStudies, st.totalAnswered, st.totalCorrect))
        assertEquals("0,1", st.pendingGroups)
        assertEquals(311, st.groupCount)
        assertEquals(1, db.results().countFlow().first())
        val open = all.filter { !it.studied }.groupBy { it.groupIndex }
        assertEquals((2..310).toSet(), open.keys)
        assertTrue(open.toSortedMap().values.toList().dropLast(1).all { it.size == 10 } && open.getValue(310).size == 9)
        // v1 → v3: çalışılmamışlar tahmini sıklık sırasında, hiçbiri kaybolmadı
        val order = open.toSortedMap().values.flatMap { g -> g.sortedBy { it.position } }.map { it.frequencyRank }
        assertEquals(order.sorted(), order)
        assertEquals((1..3109).toList(), all.map { it.frequencyRank }.sorted())
        assertTrue(all.all { it.pronunciation.isNotBlank() })
        assertTrue(all.all { it.exampleGlosses.isNotBlank() && it.grammarNote.isNotBlank() })
        assertTrue(all.none { it.isFavorite || it.isStuck || it.isUser })
    }

    @Test fun `yeniden acilista gruplar yeniden karistirilmaz`() = runBlocking {
        repo.ensureInitialized()
        val a = db.words().all().associate { it.id to (it.groupIndex to it.position) }
        Repository(context, db) { day }.ensureInitialized()
        assertEquals(a, db.words().all().associate { it.id to (it.groupIndex to it.position) })
    }

    private fun answers(ids: List<Int>, wrong: Set<Int> = emptySet()) =
        ids.map { Answer(it, QuestionType.EN_TO_TR, it !in wrong) }

    @Test fun `gunluk kilit, 3 calisma kilidi ve yanlis cevap listesi birlikte`() = runBlocking {
        repo.ensureInitialized()
        // Eski kurulumda çalışılmış kelime var: önce günlük hızlı tekrar
        assertEquals(StudyGate.DAILY_REVIEW, repo.status().gate)
        assertNull(repo.nextStudyWords())
        repo.finishQuiz(QuizKind.DAILY_REVIEW, null, answers((1..10).toList(), wrong = setOf(1, 10)), listOf(1, 10))
        assertEquals(setOf(1, 10), repo.reviewListIds())
        assertEquals(StudyGate.OPEN, repo.status().gate)
        // 3. çalışma → zorunlu tekrar
        val (group, words) = repo.nextStudyWords()!!
        assertEquals(2, group)
        repo.finishQuiz(QuizKind.STUDY, group, answers(words.map { it.id }, setOf(words[0].id)), listOf(words[0].id))
        assertTrue(words[0].id in repo.reviewListIds())
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        assertEquals(30, repo.mandatoryReviewWords().size)
        // Ertesi gün ikisi birden: önce günlük
        day = "2026-12-15"
        repo.onAppOpened()
        assertEquals(StudyGate.DAILY_REVIEW, repo.status().gate)
        repo.finishQuiz(QuizKind.DAILY_REVIEW, null, answers(listOf(1)), emptyList())
        assertFalse(1 in repo.reviewListIds())
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        repo.finishQuiz(QuizKind.MANDATORY_REVIEW, null, answers(repo.mandatoryReviewWords().map { it.id }), emptyList())
        assertEquals(StudyGate.OPEN, repo.status().gate)
    }

    @Test fun `kullanici kelimesi ekleme, uyari, calisma, duzenleme, silme`() = runBlocking {
        repo.ensureInitialized()
        repo.finishQuiz(QuizKind.DAILY_REVIEW, null, answers(listOf(20)), emptyList())
        assertTrue(repo.saveUserWord(null, " Abolish ", "x", "", null) is SaveResult.Duplicate)
        assertEquals(SaveResult.MissingFields, repo.saveUserWord(null, "serendipity", " ", "", null))
        val ids = (1..12).map { (repo.saveUserWord(null, "zzword$it", "anlam$it", "", null) as SaveResult.Saved).id }
        assertTrue(repo.saveUserWord(null, "ZZWORD1", "x", "", null) is SaveResult.Duplicate)
        assertTrue(ids.all { it >= WordEntity.FIRST_USER_ID })

        val study = repo.createUserStudy("Benim Çalışmam", ids)!!
        val batch = repo.nextUserStudyWords(study)!!
        assertEquals(10, batch.size)
        val batchIds = batch.map { it.id }
        repo.finishQuiz(QuizKind.USER_STUDY, null, answers(batchIds), emptyList(), study, batchIds)
        // v5.5: Benim Çalışmam listesi Ayarlar studySize (10) ile sınırlandırılır
        assertEquals(10 to 10, repo.userStudiesFlow().first().single().let { it.done to it.total })
        // 2 eski çalışma + bu = 3 → kilit kullanıcı çalışmasını da durdurur
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().userGate)
        assertNull(repo.nextUserStudyWords(study))
        assertEquals(30, repo.mandatoryReviewWords().size)

        val edited = repo.saveUserWord(ids[0], "zznew", "yeni", "A zznew thing.", null)
        assertEquals(SaveResult.Saved(ids[0]), edited)
        assertEquals("zznew", repo.byIds(listOf(ids[0])).single().answerForm)
        repo.setFavorite(ids[0], true)
        repo.setStuck(ids[0], true)
        assertEquals(ids[0], repo.reviewListsFlow().first().favorite.single().id)
        repo.deleteUserWord(ids[0])
        assertTrue(repo.reviewListsFlow().first().let { it.favorite.isEmpty() && it.stuck.isEmpty() })
        assertEquals(9, repo.userStudiesFlow().first().single().total)
        repo.deleteUserWord(1) // hazır kelime silinemez
        assertEquals(1, repo.byIds(listOf(1)).size)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FreshInstallTest {
    @Test fun `temiz kurulumda kilit yok, ilk calismadan sonra ayni gun hizli tekrar istenmez`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AppDatabase.create(context)
        var day = "2026-12-14"
        val repo = Repository(context, db) { day }
        repo.ensureInitialized()
        assertEquals(StudyGate.OPEN, repo.status().gate)
        assertEquals(311, repo.status().progress.groupCount)
        val (g, words) = repo.nextStudyWords()!!
        repo.finishQuiz(QuizKind.STUDY, g, words.map { Answer(it.id, QuestionType.EN_TO_TR, true) }, emptyList())
        repo.onAppOpened()
        assertEquals(StudyGate.OPEN, repo.status().gate)
        day = "2026-12-15"
        repo.onAppOpened()
        assertEquals(StudyGate.DAILY_REVIEW, repo.status().gate)
        db.close()
    }
}
