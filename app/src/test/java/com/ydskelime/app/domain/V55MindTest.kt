package com.ydskelime.app.domain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.data.AddToMyStudyResult
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * YDS Mind v5.5 doğrulama testleri:
 * - Görev 2: Konuya özel gramer sınavı (yalnızca o konu + 4 boşluklu kolay paragraf)
 * - Görev 4: QuizKind.displayLabel ile istatistik oturum adlarının birebir eşleşmesi
 * - Görev 5/6/7: Benim Çalışmam yeniden adlandırma ve Ayarlar studySize limit kontrolü
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class V55MindTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsStore
    private lateinit var repo: Repository

    @Before
    fun setUp() {
        context.deleteDatabase(AppDatabase.NAME)
        db = AppDatabase.create(context)
        settings = SettingsStore.create(context)
        repo = Repository(context, db, settings.studySize, settings) { "2026-12-30" }
        runBlocking { repo.ensureInitialized() }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(AppDatabase.NAME)
    }

    @Test
    fun `konu sonu gramer sinavi yalnizca ilgili konuyu ve 4 bosluklu kolay paragrafi icerir`() = runBlocking {
        val allTopics = repo.grammarTopics()
        val allQuestions = repo.grammarQuizQuestions()
        assertEquals(42, allTopics.size)

        for (topic in allTopics) {
            val generated = GrammarQuizGenerator.generateForTopic(allQuestions, topic.id, Random(42))
            assertTrue("${topic.id} için en az 7 soru üretilmeli", generated.size >= 7)
            assertTrue(
                "${topic.id} sınavında başka konu sorusu olmamalı",
                generated.all { it.grammarTopicId == topic.id },
            )
            val firstFour = generated.take(4)
            assertTrue(
                "${topic.id} ilk 4 soru kolay paragraf boşlukları olmalı",
                firstFour.all { it.questionType == GrammarQuizType.PARAGRAPH_CLOZE && it.passageText.isNotBlank() },
            )
            val singlePart = generated.drop(4)
            assertTrue(
                "${topic.id} paragraf sonrası konuya ait tekil sorular olmalı",
                singlePart.size >= 3 && singlePart.none { it.questionType == GrammarQuizType.PARAGRAPH_CLOZE },
            )
        }
    }

    @Test
    fun `istatistik quiz oturum adlari uygulama ici bolum adlariyla birebir eslesir`() {
        assertEquals("Yeni Kelime Çalışması", QuizKind.displayLabel("STUDY"))
        assertEquals("Türüne Göre Çalış", QuizKind.displayLabel("TYPE_STUDY"))
        assertEquals("Benim Çalışmam", QuizKind.displayLabel("USER_STUDY"))
        assertEquals("Çalışma Sınavı Tekrarı", QuizKind.displayLabel("STUDY_RETAKE"))
        assertEquals("Günlük Hızlı Tekrar", QuizKind.displayLabel("DAILY_REVIEW"))
        assertEquals("Zorunlu Tekrar", QuizKind.displayLabel("MANDATORY_REVIEW"))
        assertEquals("Yanlış Cevap Tekrarları", QuizKind.displayLabel("REVIEW_LIST"))
        assertEquals("Genel Tekrar", QuizKind.displayLabel("GENERAL_REVIEW"))
        assertEquals("Takılan Kelimeler", QuizKind.displayLabel("STUCK_LIST"))
        assertEquals("Favoriler", QuizKind.displayLabel("FAVORITE_LIST"))
        assertEquals("Yazma Sınavı", QuizKind.displayLabel("TYPING_EXAM"))
        assertEquals("Cümle Tamamlama Sınavı", QuizKind.displayLabel("SENTENCE_COMPLETION"))
        assertEquals("Deneme Sınavı (20 Soruluk)", QuizKind.displayLabel("YDS_MOCK_EXAM", 20))
        assertEquals("Deneme Sınavı (40 Soruluk)", QuizKind.displayLabel("YDS_MOCK_EXAM_40"))
        assertEquals("Deneme Sınavı (80 Soruluk)", QuizKind.displayLabel("YDS_MOCK_EXAM_80"))
        assertEquals("Deneme Sınavı", QuizKind.displayLabel("YDS_MOCK_EXAM"))
    }

    @Test
    fun `benim calismam yeniden adlandirma ve studySize limitini uygular`() = runBlocking {
        settings.setStudySize(10)
        val pool = repo.pool().take(15)

        // 1. Liste oluştururken studySize üst sınırı (10) aşılırsa kesilir
        val studyId = requireNotNull(repo.createUserStudy("İlk Liste", pool.take(12).map { it.id }))
        val studies = repo.userStudiesFlow().first()
        assertEquals(1, studies.size)
        assertEquals("İlk Liste", studies.single().name)
        assertEquals(10, studies.single().total)

        // 2. Türkçe karakterlerle yeniden adlandırma (ç, ğ, ı, İ, ö, ş, ü)
        val turkishName = "Bağlaçlar & Öğrenilecekler — Şubât İŞĞÜÖÇ"
        val renamed = repo.renameUserStudy(studyId, turkishName)
        assertTrue(renamed)
        assertEquals(turkishName, repo.userStudiesFlow().first().single().name)
        assertFalse(repo.renameUserStudy(studyId, "   "))

        // 3. Tekli kelime ekleme: halihazırda var -> AlreadyInStudy; dolu çalışmaya yeni -> LimitReached
        val dup = repo.addWordToMyStudy(pool[0].id)
        assertTrue(dup is AddToMyStudyResult.AlreadyInStudy)

        val blocked = repo.addWordToMyStudy(pool[12].id)
        assertTrue(blocked is AddToMyStudyResult.LimitReached)
        assertEquals(10, (blocked as AddToMyStudyResult.LimitReached).limit)

        // 4. Ayarlar'dan limit artırılınca (15) yeni kelime eklenebilir
        settings.setStudySize(15)
        val added = repo.addWordToMyStudy(pool[12].id)
        assertTrue(added is AddToMyStudyResult.Added)
        assertEquals(11, repo.userStudiesFlow().first().single().total)
        assertTrue(pool[12].id in repo.myStudyWordIdsFlow().first())
    }
}
