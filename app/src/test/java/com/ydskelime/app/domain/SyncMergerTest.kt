package com.ydskelime.app.domain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.SupabaseSyncClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * İlk giriş yerel veri birleştirme (merge), LWW çakışma çözümü, clientId tekrarsız birleşimi
 * ve çevrimdışı → çevrimiçi bekleme durumu testleri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SyncMergerTest {

    @Test fun `ilk giriste yerel misafir kelime ilerlemesi bos bulutla kaybolmadan korunur`() {
        val local = SyncWordSnapshot(
            wordId = 42,
            groupIndex = 0,
            position = 2,
            studied = true,
            inReviewList = true,
            isFavorite = true,
            isStuck = false,
            timesCorrect = 5,
            timesWrong = 1,
            lastReviewedAt = 1000L,
            updatedAt = 2000L,
        )
        val merged = SyncMerger.mergeWord(local = local, cloud = null)
        assertEquals(local, merged)
    }

    @Test fun `kelime birlestirme studied icin OR, sayaclar icin max, bayraklar icin updatedAt LWW uygular`() {
        val localOlder = SyncWordSnapshot(
            wordId = 7,
            groupIndex = 0,
            position = 6,
            studied = true,
            inReviewList = true,
            isFavorite = true,
            isStuck = false,
            timesCorrect = 8,
            timesWrong = 2,
            lastReviewedAt = 1500L,
            updatedAt = 5000L,
        )
        val cloudNewer = SyncWordSnapshot(
            wordId = 7,
            groupIndex = 0,
            position = 6,
            studied = false,
            inReviewList = false, // bulutta daha yeni düzeltilmiş (çıkarılmış)
            isFavorite = false,   // bulutta daha yeni kaldırılmış
            isStuck = true,       // bulutta daha yeni takılanlara eklenmiş
            timesCorrect = 4,
            timesWrong = 5,
            lastReviewedAt = 3000L,
            updatedAt = 9000L,
        )

        val merged = SyncMerger.mergeWord(localOlder, cloudNewer)
        assertTrue("studied asla geriye gitmemeli (OR)", merged.studied)
        assertEquals(8, merged.timesCorrect)
        assertEquals(5, merged.timesWrong)
        assertFalse("daha yeni updatedAt (cloud) kazanmalı", merged.inReviewList)
        assertFalse("daha yeni updatedAt (cloud) kazanmalı", merged.isFavorite)
        assertTrue("daha yeni updatedAt (cloud) kazanmalı", merged.isStuck)
        assertEquals(3000L, merged.lastReviewedAt)
        assertEquals(9000L, merged.updatedAt)
    }

    @Test fun `gramer karti birlestirme tamamlanmayi korur ve tekrar sayisini maksimuma tasir`() {
        val local = SyncGrammarSnapshot(
            topicId = "tenses_present_simple",
            category = "Tenses",
            completed = true,
            completedAt = 2000L,
            reviewCount = 3,
            updatedAt = 2500L,
        )
        val cloud = SyncGrammarSnapshot(
            topicId = "tenses_present_simple",
            category = "Tenses",
            completed = false,
            completedAt = 0L,
            reviewCount = 5,
            updatedAt = 4000L,
        )
        val merged = SyncMerger.mergeGrammar(local, cloud)
        assertTrue(merged.completed)
        assertEquals(2000L, merged.completedAt)
        assertEquals(5, merged.reviewCount)
        assertEquals(4000L, merged.updatedAt)
    }

    @Test fun `kullanici durumu birlestirme zorunlu sinav sayacini max, tercihleri LWW ile birlestirir`() {
        val local = SyncUserStateSnapshot(
            nextGroup = 4,
            studiesSinceReview = 2,
            pendingGroups = listOf(2, 3),
            pendingUserWords = listOf(1000001),
            completedStudies = 12,
            totalAnswered = 360,
            totalCorrect = 310,
            lastDailyReview = "2026-12-27",
            lastMandatoryExamMilestone = 7,
            recentExamWords = listOf(1, 2, 3),
            recentYdsItems = listOf("cl_001"),
            theme = "DARK",
            translationView = "INTERLINEAR",
            studySize = 15,
            dailyGoal = 20,
            remindersOn = true,
            reminderTimes = listOf("08:30", "20:00"),
            updatedAt = 10_000L,
        )
        val cloud = SyncUserStateSnapshot(
            nextGroup = 6,
            studiesSinceReview = 1,
            pendingGroups = listOf(3, 5),
            pendingUserWords = listOf(1000002),
            completedStudies = 14,
            totalAnswered = 420,
            totalCorrect = 300,
            lastDailyReview = "2026-12-28",
            lastMandatoryExamMilestone = 14,
            recentExamWords = listOf(3, 4),
            recentYdsItems = listOf("cl_001", "cl_002"),
            theme = "LIGHT",
            translationView = "NORMAL",
            studySize = 10,
            dailyGoal = 15,
            remindersOn = false,
            reminderTimes = listOf("09:00"),
            updatedAt = 8_000L,
        )

        val merged = SyncMerger.mergeUserState(local, cloud)
        assertEquals(6, merged.nextGroup)
        assertEquals(14, merged.completedStudies)
        assertEquals(420, merged.totalAnswered)
        assertEquals(310, merged.totalCorrect)
        assertEquals("2026-12-28", merged.lastDailyReview)
        assertEquals(14, merged.lastMandatoryExamMilestone)
        assertEquals(listOf(2, 3, 5), merged.pendingGroups)
        assertEquals(listOf(1000001, 1000002), merged.pendingUserWords)
        assertEquals(listOf(1, 2, 3, 4), merged.recentExamWords)
        assertEquals(listOf("cl_001", "cl_002"), merged.recentYdsItems)
        // Tercihler daha yeni olan local'den alınır
        assertEquals("DARK", merged.theme)
        assertEquals("INTERLINEAR", merged.translationView)
        assertEquals(15, merged.studySize)
        assertEquals(20, merged.dailyGoal)
        assertTrue(merged.remindersOn)
        assertEquals(listOf("08:30", "20:00"), merged.reminderTimes)
    }

    @Test fun `gecmis deneme sinavlari clientId bazli tekrarsiz birlestirilir`() {
        val localExams = listOf("exam-1" to 80, "exam-2" to 90)
        val cloudExams = listOf("exam-2" to 90, "exam-3" to 75)
        val merged = SyncMerger.mergeByClientId(localExams, cloudExams) { it.first }
        assertEquals(listOf("exam-1" to 80, "exam-2" to 90, "exam-3" to 75), merged)
    }

    @Test fun `misafir veya yapilandirilmamis modda yerel degisiklik uygulamayi engellemez`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AppDatabase.create(context)
        val settings = SettingsStore.create(context)
        try {
            val manager = CloudSyncManager(
                context = context,
                db = db,
                settings = settings,
                client = SupabaseSyncClient("", ""),
            )
            assertFalse(manager.uiState.value.configured)
            assertFalse(manager.uiState.value.signedIn)
            // Yerel mutasyon misafir modda güvenle yoksayılır, hata üretmez
            manager.notifyLocalChange()
            assertFalse(manager.uiState.value.syncing)
            assertEquals(null, manager.uiState.value.lastError)
        } finally {
            db.close()
            context.deleteDatabase(AppDatabase.NAME)
        }
    }
}
