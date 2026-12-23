package com.ydskelime.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.Answer
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private fun answers(ids: List<Int>, wrong: Set<Int> = emptySet()) =
    ids.map { Answer(it, QuestionType.EN_TO_TR, it !in wrong) }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ResetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = AppDatabase.create(context)
    private val repo = Repository(context, db) { "2026-12-14" }

    @After fun tearDown() = db.close()

    /** 3 çalışma (kilitli), listeler, kullanıcı kelimesi (görselli) ve yarım bir kullanıcı sayfası. */
    private suspend fun fill(): Pair<Int, File> {
        repo.ensureInitialized()
        repeat(2) {
            val (g, w) = repo.nextStudyWords()!!
            val ids = w.map { it.id }
            repo.finishQuiz(QuizKind.STUDY, g, answers(ids, ids.take(3).toSet()), ids.take(3))
        }
        repo.setFavorite(1, true)
        repo.setStuck(2, true)
        val image = File(context.filesDir, "user_images").apply { mkdirs() }.let { File(it, "a.jpg") }.apply { writeText("x") }
        val mine = (repo.saveUserWord(null, "zzmine", "benim", "", image.path, " zımayn ") as SaveResult.Saved).id
        val study = repo.createUserStudy("Sayfam", listOf(mine))!!
        repo.finishQuiz(QuizKind.USER_STUDY, null, answers(listOf(mine)), emptyList(), study, listOf(mine))
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        return mine to image
    }

    private suspend fun assertClean(words: Int) {
        val all = db.words().all()
        assertEquals(words, all.size)
        assertTrue(all.none { it.studied || it.inReviewList || it.isFavorite || it.isStuck || it.timesCorrect > 0 || it.timesWrong > 0 })
        assertEquals(0, db.results().countFlow().first())
        assertEquals(
            AppStateEntity(groupCount = 289, contentVersion = WordImporter.CONTENT_VERSION, lastDailyReview = "2026-12-14"),
            db.state().get(),
        )
        assertEquals(StudyGate.OPEN, repo.status().gate)
        val stats = repo.statsFlow().first()
        assertEquals(listOf(0, 0, 0, 0, 0), listOf(stats.learned, stats.studied, stats.completedStudies, stats.totalAnswered, stats.reviewListSize))
        // Havuz sıklık sırasıyla baştan gruplandı ve yeni çalışma başlayabiliyor
        val (g, first) = repo.nextStudyWords()!!
        assertEquals(0, g)
        val ranks = all.associate { it.id to it.frequencyRank }
        assertEquals((1..10).toList(), first.map { ranks[it.id] })
        repo.finishQuiz(QuizKind.STUDY, g, answers(first.map { it.id }), emptyList())
        assertEquals(1, repo.status().progress.nextGroup)
    }

    @Test fun `sifirlama ilerlemeyi siler, havuzu ve kullanici kelimelerini birakir`() = runBlocking {
        val (mine, image) = fill()
        repo.resetProgress(deleteUserWords = false)
        val kept = repo.byIds(listOf(mine)).single()
        assertEquals(listOf("zzmine", "benim", "zımayn"), listOf(kept.word, kept.turkish, kept.pronunciation))
        assertTrue(image.exists())
        assertEquals(0 to 1, repo.userStudiesFlow().first().single().let { it.done to it.total })
        assertTrue(repo.pool().any { it.id == mine })
        assertClean(2887)
    }

    @Test fun `istenirse kullanici kelimeleri, gorselleri ve sayfalari da silinir`() = runBlocking {
        val (mine, image) = fill()
        repo.resetProgress(deleteUserWords = true)
        assertTrue(repo.byIds(listOf(mine)).isEmpty())
        assertFalse(image.exists())
        assertTrue(repo.userStudiesFlow().first().isEmpty())
        assertTrue(repo.pool().none { it.isUser })
        assertClean(2886)
    }

    @Test fun `tema secimi kalicidir, varsayilan sistemdir`() = runBlocking {
        val file = File(context.filesDir, "tema.preferences_pb")
        suspend fun <T> open(block: suspend (SettingsStore) -> T): T {
            val job = Job()
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            return block(SettingsStore(store)).also { job.cancelAndJoin() }
        }
        assertEquals(ThemeMode.SYSTEM, open { it.theme.first() })
        open { it.setTheme(ThemeMode.DARK) }
        assertEquals(ThemeMode.DARK, open { it.theme.first() })
    }

    @Test fun `cumle ceviri gorunumu kalicidir ve sifirlamada korunur`() = runBlocking {
        val file = File(context.filesDir, "ceviri_gorunumu.preferences_pb")
        suspend fun <T> open(block: suspend (SettingsStore) -> T): T {
            val job = Job()
            val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            return block(SettingsStore(store)).also { job.cancelAndJoin() }
        }
        assertEquals(TranslationViewMode.INTERLINEAR, open { it.translationView.first() })
        open { it.setTranslationView(TranslationViewMode.NORMAL) }
        assertEquals(TranslationViewMode.NORMAL, open { it.translationView.first() })
        open { it.resetStudySettings() }
        assertEquals(TranslationViewMode.NORMAL, open { it.translationView.first() })
    }
}

/** Gerçek v2 şemasıyla (2.json) kurulan veritabanının v3'e geçişi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration2To3Test {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `v2 ilerlemesi, kullanici kelimesi ve sayfasi korunur`() = runBlocking {
        val raw = WordImporter.parse(WordImporter.readAsset(context))
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/2.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v2 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v2.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length())
                    v2.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v2.execSQL(setup.getString(i))
            v2.beginTransaction()
            val insert = "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, " +
                "needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong, exampleGlosses, grammarNote, " +
                "isFavorite, isStuck, isUser) VALUES (?,?,?,?,?,?,?,NULL,?,0,?,?,?,?,?,0,?,?,?,?,?)"
            // v2'de yalnızca PDF'deki okunuşlar (ilk 1124 kelime) vardı.
            raw.forEachIndexed { i, r ->
                v2.execSQL(
                    insert, arrayOf(
                        r.id, if (r.id == 2631) "turn back on" else r.word, if (i % 2 == 0) "eski karşılık" else r.turkish, if (i < 1124) r.pronunciation else "", r.exampleEn, r.exampleTr, r.answerForm, r.emoji,
                        i / 10, i % 10, if (i < 40) 1 else 0, if (i < 4) 1 else 0, if (i < 40) 2 else 0, "many=çok", "eski not",
                        if (i == 50) 1 else 0, if (i == 60) 1 else 0, 0,
                    ),
                )
            }
            v2.execSQL(insert, arrayOf(1_000_000, "zzmine", "benim", "", "", "", "", null, -1, 0, 0, 0, 0, "", "", 1, 0, 1))
            v2.execSQL("INSERT INTO app_state VALUES (1, 4, 1, '3', 4, 160, 150, 276, 2, '2026-12-14', '')")
            v2.execSQL("INSERT INTO user_studies VALUES (1, 'Sayfam', 5)")
            v2.execSQL("INSERT INTO user_study_words VALUES (1, 1000000, 0, 0)")
            v2.setTransactionSuccessful()
            v2.endTransaction()
            v2.version = 2
        }

        val db = AppDatabase.create(context)
        val repo = Repository(context, db) { "2026-12-14" }
        repo.ensureInitialized()
        val all = db.words().all()
        assertEquals(2887, all.size)
        val byId = all.associateBy { it.id }
        raw.take(40).forEachIndexed { i, r ->
            val w = byId.getValue(r.id)
            assertEquals(listOf(i / 10, i % 10, 2), listOf(w.groupIndex, w.position, w.timesCorrect))
            assertTrue(w.studied)
        }
        assertEquals(40, all.count { it.studied })
        assertEquals(4, repo.reviewListIds().size)
        assertTrue(byId.getValue(raw[50].id).isFavorite && byId.getValue(raw[60].id).isStuck)
        raw.forEach { r -> assertEquals(r.pronunciation, byId.getValue(r.id).pronunciation) }
        assertEquals(raw[0].glosses, byId.getValue(raw[0].id).exampleGlosses)
        val mine = byId.getValue(1_000_000)
        assertTrue(mine.isUser && mine.isFavorite)
        assertEquals(0, mine.frequencyRank)
        assertEquals(1, repo.userStudiesFlow().first().single().total)
        val open = all.filter { !it.studied && !it.isUser }.sortedBy { it.groupIndex * 10 + it.position }
        assertEquals(2846, open.size)
        assertEquals(open.map { it.frequencyRank }.sorted(), open.map { it.frequencyRank })
        assertEquals(4, open.first().groupIndex)
        val st = db.state().get()!!
        assertEquals(listOf(4, 1, 4, 160, 150, 289, WordImporter.CONTENT_VERSION), listOf(st.nextGroup, st.studiesSinceReview, st.completedStudies, st.totalAnswered, st.totalCorrect, st.groupCount, st.contentVersion))
        // Eski sürümdeki yanlış karşılık ve yazım düzeldi, ilerleme durdu
        raw.forEach { r -> assertEquals(r.turkish, byId.getValue(r.id).turkish) }
        assertEquals("turn one's back on", byId.getValue(2631).word)
        assertEquals("3", st.pendingGroups)
        assertNull(all.firstOrNull { it.groupIndex >= st.groupCount })
        assertTrue(all.filter { !it.isUser }.all { it.partOfSpeech.isNotBlank() })
        assertEquals("", mine.partOfSpeech)
        db.close()
    }
}

/** Gerçek v3 şemasıyla (3.json) kurulan veritabanının v4'e geçişi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration3To4Test {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `v3 ilerlemesi korunur ve tum havuz kelimelerinin sozcuk turu dolar`() = runBlocking {
        val raw = WordImporter.parse(WordImporter.readAsset(context))
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/3.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v3 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v3.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length())
                    v3.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v3.execSQL(setup.getString(i))
            v3.beginTransaction()
            val insert = "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, " +
                "needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong, exampleGlosses, grammarNote, " +
                "isFavorite, isStuck, isUser, frequencyRank) VALUES (?,?,?,?,?,?,?,NULL,?,0,?,?,?,?,?,0,?,?,?,?,?,?)"
            raw.forEachIndexed { i, r ->
                v3.execSQL(
                    insert, arrayOf(
                        r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm, r.emoji,
                        i / 10, i % 10, if (i < 20) 1 else 0, if (i < 3) 1 else 0, if (i < 20) 4 else 0,
                        r.glosses, r.grammarNote, if (i == 10) 1 else 0, if (i == 11) 1 else 0, 0, r.frequencyRank,
                    ),
                )
            }
            v3.execSQL(insert, arrayOf(1_000_000, "zzmine", "benim", "", "", "", "", null, -1, 0, 0, 0, 0, "", "", 1, 0, 1, 0))
            v3.execSQL("INSERT INTO app_state VALUES (1, 2, 2, '0,1', 2, 80, 75, 276, 4, '2026-12-14', '')")
            v3.execSQL("INSERT INTO user_studies VALUES (1, 'Sayfam', 5)")
            v3.execSQL("INSERT INTO user_study_words VALUES (1, 1000000, 0, 0)")
            v3.setTransactionSuccessful()
            v3.endTransaction()
            v3.version = 3
        }

        val db = AppDatabase.create(context)
        val repo = Repository(context, db) { "2026-12-14" }
        repo.ensureInitialized()
        val all = db.words().all()
        assertEquals(2887, all.size)
        val byId = all.associateBy { it.id }
        assertEquals(20, all.count { it.studied })
        assertEquals(3, repo.reviewListIds().size)
        assertTrue(byId.getValue(raw[10].id).isFavorite && byId.getValue(raw[11].id).isStuck)
        raw.forEach { r ->
            assertEquals(r.partOfSpeech, byId.getValue(r.id).partOfSpeech)
            assertTrue(byId.getValue(r.id).partOfSpeech.isNotBlank())
        }
        val mine = byId.getValue(1_000_000)
        assertTrue(mine.isUser && mine.isFavorite)
        assertEquals("", mine.partOfSpeech)
        assertEquals(WordImporter.CONTENT_VERSION, db.state().get()!!.contentVersion)
        db.close()
    }
}

/** Gerçek v4 şemasıyla (4.json) kurulan veritabanının v5'e geçişi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration4To5Test {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `v4 ilerlemesi ve mevcut dilbilgisi korunur, edat ve baglac kullanim notlari dolar`() = runBlocking {
        val raw = WordImporter.parse(WordImporter.readAsset(context))
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.ydskelime.app.data.AppDatabase/4.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v4 ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                val name = t.getString("tableName")
                v4.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                val idx = t.getJSONArray("indices")
                for (j in 0 until idx.length())
                    v4.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) v4.execSQL(setup.getString(i))
            v4.beginTransaction()
            val insert = "INSERT INTO words (id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, " +
                "needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong, exampleGlosses, grammarNote, " +
                "isFavorite, isStuck, isUser, frequencyRank, partOfSpeech) VALUES (?,?,?,?,?,?,?,NULL,?,0,?,?,?,?,?,0,?,?,?,?,?,?,?)"
            raw.forEachIndexed { i, r ->
                v4.execSQL(
                    insert, arrayOf(
                        r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm, r.emoji,
                        i / 10, i % 10, if (i < 15) 1 else 0, if (i < 2) 1 else 0, if (i < 15) 3 else 0,
                        r.glosses, r.grammarNote, if (i == 5) 1 else 0, if (i == 6) 1 else 0, 0, r.frequencyRank, r.partOfSpeech,
                    ),
                )
            }
            v4.execSQL(insert, arrayOf(1_000_000, "zzmine", "benim", "", "", "", "", null, -1, 0, 0, 0, 0, "", "", 1, 0, 1, 0, ""))
            v4.execSQL("INSERT INTO app_state VALUES (1, 1, 1, '0', 1, 40, 38, 276, 5, '2026-12-16', '')")
            v4.setTransactionSuccessful()
            v4.endTransaction()
            v4.version = 4
        }

        val db = AppDatabase.create(context)
        val repo = Repository(context, db) { "2026-12-16" }
        repo.ensureInitialized()
        val all = db.words().all()
        assertEquals(2887, all.size)
        val byId = all.associateBy { it.id }
        assertEquals(15, all.count { it.studied })
        assertEquals(2, repo.reviewListIds().size)
        assertTrue(byId.getValue(raw[5].id).isFavorite && byId.getValue(raw[6].id).isStuck)
        // Edat (301 despite), bağlaç (1960 although) ve bağlamsal geçiş (1903 accordingly) dolar; diğerleri boş kalır
        val despite = byId.getValue(301)
        assertTrue(despite.grammarNote.isNotBlank() && despite.usageFunction.isNotBlank() && despite.usageReason.isNotBlank())
        val although = byId.getValue(1960)
        assertTrue(although.grammarNote.isNotBlank() && although.usageFunction.isNotBlank() && although.usageReason.isNotBlank())
        val accordingly = byId.getValue(1903)
        assertTrue(accordingly.grammarNote.isNotBlank() && accordingly.usageFunction.isNotBlank() && accordingly.usageReason.isNotBlank())
        val abolish = byId.getValue(1)
        assertTrue(abolish.grammarNote.isNotBlank() && abolish.usageFunction.isEmpty() && abolish.usageReason.isEmpty())
        assertEquals("", byId.getValue(1_000_000).usageFunction)
        assertEquals(WordImporter.CONTENT_VERSION, db.state().get()!!.contentVersion)
        db.close()
    }
}