package com.ydskelime.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.GoogleSignInHelper
import com.ydskelime.app.data.sync.GoogleTokenResult
import com.ydskelime.app.data.sync.SupabaseSyncClient
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.SessionMode
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.YdsTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Zorunlu Giriş Kapısı (Auth Gate), Google ile Devam Et hata güvenliği,
 * 5 kategorilik kalıcı misafir kotası, 40/80 deneme kilidi ve Misafir Ayarlar kısıtlarını doğrular.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w400dp-h850dp-xhdpi")
class AuthGateAndGuestQuotaTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsStore
    private lateinit var sync: CloudSyncManager
    private lateinit var repo: Repository

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("yds_cloud_sync_v1", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("yds_guest_quota_v1", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.create(context)
        settings = SettingsStore.create(context)
        sync = CloudSyncManager(
            context = context,
            db = db,
            settings = settings,
            client = SupabaseSyncClient("https://example.supabase.co", "test_anon_key"),
        )
        repo = Repository(
            context = context,
            db = db,
            studySize = settings.studySize,
            settings = settings,
            onGuestUsage = { sync.recordGuestUsage(it) },
        ) { "2026-12-29" }
        runBlocking {
            repo.ensureInitialized()
            settings.updateReminders { it }
        }
    }

    private fun waitText(text: String) {
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun `oturum yokken ana ekran acilmaz, dogrudan zorunlu giris ekrani acilir`() {
        assertEquals(SessionMode.UNAUTHENTICATED, sync.uiState.value.sessionMode)
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { AppNav(repo, settings, sync) }
        }

        waitText("Google ile Devam Et")
        rule.onNodeWithText("Google ile Devam Et").assertIsDisplayed()
        rule.onNodeWithText("Giriş Yap").assertIsDisplayed()
        rule.onNodeWithText("Kayıt Ol").assertIsDisplayed()
        rule.onNodeWithText("Şifremi Unuttum").assertIsDisplayed()
        rule.onNodeWithText("Misafir Olarak Dene (Sınırlı Erişim) →").assertIsDisplayed()

        // Ana ekran kesinlikle çizilmemiş olmalı
        assertTrue(rule.onAllNodesWithText("Yeni Kelime Çalışması", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun `google girisi eksik yapilandirmada cokmeden Turkce uyari doner`() = runBlocking {
        assertFalse(GoogleSignInHelper.isConfigured(""))
        assertFalse(GoogleSignInHelper.isConfigured("ORNEK_WEB_CLIENT_ID"))
        val res = GoogleSignInHelper.requestIdToken(context, webClientId = "")
        assertTrue(res is GoogleTokenResult.Error)
        assertTrue((res as GoogleTokenResult.Error).message.contains("GOOGLE_WEB_CLIENT_ID"))
    }

    @Test fun `misafir kotalari tum 5 kategoride sinirlanir ve uygulama yeniden baslayinca sifirlanmaz`() {
        sync.enterGuestMode()
        assertEquals(SessionMode.GUEST, sync.uiState.value.sessionMode)

        // 1. Kelime çalışması: en fazla 3
        repeat(3) {
            assertTrue(sync.uiState.value.canUse(GuestQuotaCategory.WORD_STUDY))
            sync.recordGuestUsage(GuestQuotaCategory.WORD_STUDY)
        }
        assertFalse(sync.uiState.value.canUse(GuestQuotaCategory.WORD_STUDY))
        assertEquals(0, sync.uiState.value.guestQuota.remaining(GuestQuotaCategory.WORD_STUDY))

        // 2. Gramer çalışması: en fazla 3
        repeat(3) { sync.recordGuestUsage(GuestQuotaCategory.GRAMMAR_STUDY) }
        assertFalse(sync.uiState.value.canUse(GuestQuotaCategory.GRAMMAR_STUDY))

        // 3. YDS Deneme: yalnızca 1x20 Mini; 40 ve 80 her zaman kilitli
        assertTrue(sync.uiState.value.canTakeYdsExam(YdsExamSize.MINI))
        assertFalse(sync.uiState.value.canTakeYdsExam(YdsExamSize.MEDIUM))
        assertFalse(sync.uiState.value.canTakeYdsExam(YdsExamSize.FULL))
        sync.recordGuestUsage(GuestQuotaCategory.MINI_EXAM)
        assertFalse(sync.uiState.value.canTakeYdsExam(YdsExamSize.MINI))

        // 4. Cümle tamamlama: en fazla 1
        assertTrue(sync.uiState.value.canUse(GuestQuotaCategory.SENTENCE_COMPLETION))
        sync.recordGuestUsage(GuestQuotaCategory.SENTENCE_COMPLETION)
        assertFalse(sync.uiState.value.canUse(GuestQuotaCategory.SENTENCE_COMPLETION))

        // 5. Yazma ve Dinleme: en fazla 1
        assertTrue(sync.uiState.value.canUse(GuestQuotaCategory.WRITING_LISTENING))
        sync.recordGuestUsage(GuestQuotaCategory.WRITING_LISTENING)
        assertFalse(sync.uiState.value.canUse(GuestQuotaCategory.WRITING_LISTENING))

        // Uygulama kapatılıp yeniden açıldığında (yeni CloudSyncManager örneği) kotalar SIFIRLANMAZ
        val restartedSync = CloudSyncManager(
            context = context,
            db = db,
            settings = settings,
            client = SupabaseSyncClient("https://example.supabase.co", "test_anon_key"),
        )
        assertEquals(SessionMode.GUEST, restartedSync.uiState.value.sessionMode)
        assertFalse(restartedSync.uiState.value.canUse(GuestQuotaCategory.WORD_STUDY))
        assertFalse(restartedSync.uiState.value.canUse(GuestQuotaCategory.GRAMMAR_STUDY))
        assertFalse(restartedSync.uiState.value.canTakeYdsExam(YdsExamSize.MINI))
        assertFalse(restartedSync.uiState.value.canUse(GuestQuotaCategory.SENTENCE_COMPLETION))
        assertFalse(restartedSync.uiState.value.canUse(GuestQuotaCategory.WRITING_LISTENING))

        // Çıkış yapıldığında oturum UNAUTHENTICATED olur ama misafir hakları yine sıfırlanmaz
        restartedSync.signOut()
        assertEquals(SessionMode.UNAUTHENTICATED, restartedSync.uiState.value.sessionMode)
        restartedSync.enterGuestMode()
        assertEquals(3, restartedSync.uiState.value.guestQuota.wordStudiesUsed)
        assertEquals(1, restartedSync.uiState.value.guestQuota.miniExamsUsed)
    }

    @Test fun `misafir ayarlar ekraninda yalnizca Kelime Bul aktiftir, diger tum ayarlar pasiftir`() {
        sync.enterGuestMode()
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { AppNav(repo, settings, sync) }
        }

        waitText("Yeni Kelime Çalışması")
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText(GuestQuotaState.GUEST_SETTINGS_BANNER)

        // Bilgi bandı ve Kelime Bul aktif
        rule.onNodeWithText(GuestQuotaState.GUEST_SETTINGS_BANNER).assertIsDisplayed()
        rule.onNodeWithText("Kelime Bul").performScrollTo().assertIsEnabled()

        // Kelime Ekle, Tema, Cümle Çeviri, Kelime Sayısı, JSON Yedek ve Sıfırlama PASİF
        rule.onNodeWithText("Kelime Ekle").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Karanlık").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Normal Cümle Çevirisi").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("20 kelime").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("JSON Yedek Dışa Aktar").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Çalışmaları sıfırla").performScrollTo().assertIsNotEnabled()

        // Neden pasif olduğu ekranda açıkça yazar
        assertTrue(
            rule.onAllNodesWithText(GuestQuotaState.REGISTERED_ONLY_MESSAGE, substring = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun `misafir kotasi dolunca ana ekranda baslatma butonu kilitlenir ve uyari gosterilir`() {
        sync.enterGuestMode()
        repeat(3) { sync.recordGuestUsage(GuestQuotaCategory.WORD_STUDY) }
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { AppNav(repo, settings, sync) }
        }

        waitText("Yeni Kelime Çalışması")
        rule.onAllNodesWithText("Yeni Kelime Çalışması", substring = true).onFirst().assertIsNotEnabled()
        rule.onNodeWithText(GuestQuotaState.LIMIT_REACHED_MESSAGE).assertIsDisplayed()
    }
}
