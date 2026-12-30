package com.ydskelime.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.domain.Answer
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizGenerator
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.Word
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Çalışma boyutu ayarı ve "Kelime Bul" seçimiyle çalışma; gerçek veritabanı ve words.json ile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class StudySizeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = AppDatabase.create(context)
    private val size = MutableStateFlow(Grouping.DEFAULT_SIZE)
    private val repo = Repository(context, db, size) { "2026-12-14" }

    @After fun tearDown() = db.close()

    private suspend fun setSize(n: Int) { size.value = n; repo.applyStudySize() }

    private suspend fun finish(group: Int, words: List<Word>, wrong: Int = 0) = repo.finishQuiz(
        QuizKind.STUDY, group, words.mapIndexed { i, w -> Answer(w.id, QuestionType.EN_TO_TR, i >= wrong) },
        words.take(wrong).map { it.id }, studiedIds = words.map { it.id },
    )

    private suspend fun study(wrong: Int = 0): List<Int> {
        val (g, w) = repo.nextStudyWords()!!
        finish(g, w, wrong)
        return w.map { it.id }
    }

    /** Çalışılmamış her havuz kelimesi tam bir kez, sıklık sırasıyla ve doğru boyda gruplanmış mı? */
    private suspend fun assertOpenGroups(expectedSize: Int) {
        val st = repo.status().progress
        val open = db.words().openPool()
        val groups = open.groupBy { it.groupIndex }.toSortedMap()
        assertEquals((st.nextGroup until st.groupCount).toList(), groups.keys.toList())
        assertTrue(groups.values.toList().dropLast(1).all { it.size == expectedSize })
        assertTrue(groups.values.last().size <= expectedSize)
        val ranks = groups.values.flatMap { g -> g.sortedBy { it.position } }.map { it.frequencyRank }
        assertEquals(ranks.sorted(), ranks)
    }

    @Test fun `boyut degisince yalniz siradaki gruplar degisir`() = runBlocking {
        repo.ensureInitialized()
        val first = study(wrong = 2)
        val before = db.words().byIds(first).associate { it.id to (it.groupIndex to it.position) }
        setSize(25)
        assertEquals(before, db.words().byIds(first).associate { it.id to (it.groupIndex to it.position) })
        assertEquals(setOf(first[0], first[1]), repo.reviewListIds())
        assertEquals(1 + 124, repo.status().progress.groupCount)      // 3099 / 25
        assertOpenGroups(25)
        val (g, words) = repo.nextStudyWords()!!
        assertEquals(1 to 25, g to words.size)
        assertTrue(words.none { it.id in first })
        val quiz = QuizGenerator(repo.pool(), Random(1)).questionsForStudy(words)
        assertEquals(words.map { it.id }.toSet(), quiz.map { it.wordId }.toSet())
    }

    @Test fun `calisma surerken boyut degisirse o calisma baslandigi kelimelerle biter`() = runBlocking {
        repo.ensureInitialized()
        for ((from, to) in listOf(10 to 25, 25 to 10, 30 to 15)) {
            setSize(from)
            val studiedBefore = repo.studiedWordIds().toSet()
            val (g, words) = repo.nextStudyWords()!!
            setSize(to)
            finish(g, words)
            assertEquals(from, words.size)
            assertEquals(studiedBefore + words.map { it.id }, repo.studiedWordIds().toSet())
            assertEquals(words.map { it.id }.toSet(), db.words().group(g).map { it.id }.toSet())
            assertOpenGroups(to)
        }
        // 3 farklı boyda çalışma: kilit çalışma sayısına göre, tekrar gerçek kelimelerle
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        assertNull(repo.nextStudyWords())
        assertEquals(10 + 25 + 30, repo.mandatoryReviewWords().size)
    }

    @Test fun `zorunlu tekrar 3 calismanin gercek kelimeleridir, gunluk tekrar 10 kalir`() = runBlocking {
        repo.ensureInitialized()
        setSize(30)
        val ids = study() + study()
        assertEquals(StudyGate.OPEN, repo.status().gate)
        setSize(15)
        val all = ids + study()
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        assertEquals(75, all.size)
        assertEquals(all.toSet(), repo.mandatoryReviewWords().map { it.id }.toSet())
        assertEquals(10, StudyRules.dailyReviewWords(repo.studiedWordIds(), Random(1)).size)
        repo.finishQuiz(QuizKind.MANDATORY_REVIEW, null, all.map { Answer(it, QuestionType.EN_TO_TR, true) }, emptyList())
        assertEquals(StudyGate.OPEN, repo.status().gate)
        assertEquals(15, repo.nextStudyWords()!!.second.size)
    }

    @Test fun `bulunup secilen havuz ve kullanici kelimeleri ayni altyapiyla calisilir`() = runBlocking {
        repo.ensureInitialized()
        val mine = (repo.saveUserWord(null, "zzmine", "benim", "", null) as SaveResult.Saved).id
        val learned = study()[0]                                        // 1. çalışma
        val pool = db.words().openPool().sortedByDescending { it.groupIndex }.take(11).map { it.id }
        val picked = pool + mine + learned                              // 13 kelime
        val groupOfLearned = db.words().byIds(listOf(learned)).single().groupIndex
        // 13 kelimeyi eklemek için önce üst sınır 15 yapılır, ardından 10'a çekilip mevcut liste korunarak 10+3 çalışılır
        setSize(15)
        val study = repo.createUserStudy("Seçtiğim 13 kelime", picked)!!
        setSize(10)

        val one = repo.nextUserStudyWords(study)!!.map { it.id }
        assertEquals(10, one.size)
        repo.finishQuiz(
            QuizKind.USER_STUDY, null, one.map { Answer(it, QuestionType.TYPING, it != one[0]) }, listOf(one[0]), study, one,
        )                                                               // 2. çalışma
        assertTrue("öğrenilmeyen Yanlış Cevap Tekrarları'na düşer", one[0] in repo.reviewListIds())
        assertEquals(3, repo.openInUserStudy(study))
        assertEquals(StudyGate.OPEN, repo.status().userGate)
        val two = repo.nextUserStudyWords(study)!!.map { it.id }
        assertEquals("küçük son grup olduğu gibi", 3, two.size)
        repo.finishQuiz(QuizKind.USER_STUDY, null, two.map { Answer(it, QuestionType.TYPING, true) }, emptyList(), study, two)
        assertEquals(picked.toSet(), (one + two).toSet())

        // 3. çalışma → kilit; tekrar 10 + 13 - 1 ortak kelime
        assertEquals(StudyGate.MANDATORY_REVIEW, repo.status().gate)
        assertEquals(22, repo.mandatoryReviewWords().size)
        // Seçimle çalışılan havuz kelimesi yeni çalışmada ikinci kez gelmez; önceden çalışılan grubunda kalır
        assertOpenGroups(10)
        assertTrue(db.words().openPool().none { it.id in picked })
        assertEquals(groupOfLearned, db.words().byIds(listOf(learned)).single().groupIndex)
        // İçerik güncellemesi de gruplarda boşluk bırakmaz
        val raw = WordImporter.parse(WordImporter.readAsset(context))
        val plan = ContentSync.plan(db.words().all(), raw, repo.status().progress.nextGroup)
        assertEquals(repo.status().progress.groupCount, plan.groupCount)
    }

    @Test fun `arama listesi guncel ilerlemeyi gosterir`() = runBlocking {
        repo.ensureInitialized()
        val ids = study(wrong = 1)
        repo.setFavorite(ids[3], true)
        val all = repo.allWordsFlow().first()
        assertEquals(3109, all.size)
        assertEquals(ids.toSet(), all.filter { it.studied }.map { it.id }.toSet())
        assertEquals(listOf(ids[0]), all.filter { it.inReviewList }.map { it.id })
        assertEquals(listOf(ids[3]), all.filter { it.isFavorite }.map { it.id })
    }

    @Test fun `turune gore calisma yalniz o turden kelimeleri getirir ve gruplarda bosluk birakmaz`() = runBlocking {
        repo.ensureInitialized()
        val preps = repo.nextTypeStudyWords(com.ydskelime.app.domain.WordType.PREPOSITION)!!
        assertEquals(10, preps.size)
        assertTrue(preps.all { it.partOfSpeech == "prep" })
        val openBefore = repo.openInType(com.ydskelime.app.domain.WordType.PREPOSITION)
        val ids = preps.map { it.id }
        repo.finishQuiz(
            QuizKind.TYPE_STUDY, null,
            ids.mapIndexed { i, id -> Answer(id, QuestionType.EN_TO_TR, i > 0) },
            listOf(ids[0]), studiedIds = ids,
        )
        assertEquals(openBefore - 10, repo.openInType(com.ydskelime.app.domain.WordType.PREPOSITION))
        assertTrue(ids[0] in repo.reviewListIds())
        assertTrue(db.words().openPool().none { it.id in ids })
        assertOpenGroups(10)
        assertEquals(1, repo.status().progress.studiesSinceReview)
    }

    @Test fun `tamamlanan calisma sinavi tekrar cozulunce ilerleme ve kilit sayaclari bozulmaz`() = runBlocking {
        repo.ensureInitialized()
        val ids = study(wrong = 2)
        val completed = repo.completedGroupsFlow().first()
        assertEquals(listOf(CompletedGroup(0, 10)), completed)
        val groupWords = repo.studyGroupWords(0)
        assertEquals(ids.toSet(), groupWords.map { it.id }.toSet())

        val beforeProgress = repo.status().progress
        // Tekrar sınavında tüm kelimeleri doğru bil → yanlış listesi temizlenir, kilit/grup sayacı değişmez
        repo.finishQuiz(
            QuizKind.STUDY_RETAKE, null,
            groupWords.map { Answer(it.id, QuestionType.EN_TO_TR, true) },
            emptyList(),
            studiedIds = ids,
        )
        assertEquals(beforeProgress, repo.status().progress)
        assertTrue("Doğru bilinenler Yanlış Cevap Tekrarları'ndan çıkar", repo.reviewListIds().isEmpty())
        assertEquals(listOf(CompletedGroup(0, 10)), repo.completedGroupsFlow().first())
    }
}
