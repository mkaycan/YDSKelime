package com.ydskelime.app.ui

import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.domain.Answer
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.ui.theme.YdsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowTextToSpeech
import java.io.File
import java.util.Locale

/** Ekranların uçtan uca denemesi (JVM'de, gerçek veritabanı ve words.json ile). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w400dp-h850dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository
    private lateinit var settings: SettingsStore
    private var day = "2026-12-14"

    @Before fun setUp() {
        db = AppDatabase.create(ApplicationProvider.getApplicationContext())
        settings = SettingsStore.create(ApplicationProvider.getApplicationContext())
        repo = Repository(ApplicationProvider.getApplicationContext(), db, settings.studySize, settings) { day }
        runBlocking {
            repo.ensureInitialized()
            settings.updateReminders { it }   // saat sorusu cevaplanmış; soruyu deneyen testler yeniden açar
        }
        (rule.activity.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager)
            .setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
    }

    // Veritabanı burada kapatılmaz: ekranlar @After sırasında hâlâ açık ve akışları dinliyor. Uygulama da kapatmaz;
    // Robolectric her testte yeni bir dosya sistemi kurar.

    /** [size]: ana ekranda beklenen kelime sayısı; null ise ana ekran beklenmez. */
    private fun launch(size: Int? = 10) {
        rule.setContent {
            val mode by settings.theme.collectAsState(ThemeMode.SYSTEM, Dispatchers.Main.immediate)
            theme = mode
            YdsTheme(mode) { AppNav(repo, settings) }
        }
        if (size != null) waitText("Yeni Kelime Çalışması ($size kelime)")
    }

    private fun waitText(text: String) =
        rule.waitUntil(15_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun click(text: String) {
        val node = rule.onAllNodesWithText(text).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
    }
    private var theme: ThemeMode? = null
    private fun waitTheme(mode: ThemeMode) = rule.waitUntil(5_000) {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        theme == mode
    }
    private fun back() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File("build/screens").apply { mkdirs() }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun study(wrong: Int): List<Int> = runBlocking {
        val (g, words) = repo.nextStudyWords()!!
        val ids = words.map { it.id }
        repo.finishQuiz(QuizKind.STUDY, g, ids.mapIndexed { i, id -> Answer(id, QuestionType.EN_TO_TR, i >= wrong) }, ids.take(wrong))
        ids
    }

    @Test fun `ana ekran ve kilit`() {
        study(wrong = 2)
        day = "2026-12-15"
        launch()
        waitText("Günlük Hızlı Tekrarı Başlat")
        rule.onNodeWithText("Yeni Kelime Çalışması (10 kelime)").assertIsNotEnabled()
        shot("01_ana_kilitli")
        click("Günlük Hızlı Tekrarı Başlat")
        waitText("Soru 1 / 10")
        shot("02_gunluk")
        repeat(10) { i ->
            waitText("Soru ${i + 1} / 10")
            click("A)", substring = true)
            waitText("Devam")
            rule.onNodeWithText("Devam").performClick()
        }
        waitText("Bugünkü hızlı tekrar tamamlandı.")
        shot("03_sonuc")
        back()
        waitText("Yeni Kelime Çalışması (10 kelime)")
        rule.onNodeWithText("Yeni Kelime Çalışması (10 kelime)").assertIsEnabled()
        shot("04_ana_acik")
    }

    private fun click(text: String, substring: Boolean) =
        rule.onAllNodesWithText(text, substring = substring).onFirst().performScrollTo().performClick()

    @Test fun `calisma karti, kelime karsiligi, yazma sorusu ve sonuctan kart acma`() {
        launch()
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
        rule.onNodeWithContentDescription("Kelimeyi dinle").assertIsDisplayed()
        rule.onNodeWithText("Okunuşu: ", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Gramer").assertDoesNotExist()
        shot("05_kart_on")
        rule.onNodeWithContentDescription("Favorilere ekle").performClick()
        rule.waitUntil(5_000) { runBlocking { repo.reviewListsFlow().first().favorite.size == 1 } }
        rule.onNodeWithText("  Takıldım").performScrollTo().performClick()
        rule.waitUntil(5_000) { runBlocking { repo.reviewListsFlow().first().stuck.size == 1 } }
        val fav = runBlocking { repo.reviewListsFlow().first().favorite.single() }
        // Kartı çevir: her İngilizce parçanın karşılığı ekranda, açılır pencere yok
        click("Anlamı görmek için karta dokun")
        waitText("Gramer")
        rule.onNodeWithContentDescription("Örnek cümleyi dinle").assertExists()
        val parts = interlinear(fav)
        assertTrue(parts.size >= 3 && parts.any { it.target })
        assertEquals(fav.exampleEn.replace(" ", ""), parts.joinToString("") { it.english }.replace(" ", ""))
        parts.forEach { p -> assertTrue(p.english, rule.onAllNodes(hasText(p.english) and hasText(p.turkish)).fetchSemanticsNodes().isNotEmpty()) }
        rule.onNodeWithText(fav.exampleTr).assertExists()
        shot("05_kart_arka")
        click("Kelimeye dönmek için karta dokun")
        waitText("Anlamı görmek için karta dokun")
        repeat(9) { click("Sonraki"); rule.waitForIdle() }
        waitText("Quize Başla")
        click("Quize Başla")
        waitText("Soru 1 / 30")
        var typingShot = false
        var optionShot = false
        ShadowTextToSpeech.addLanguageAvailability(Locale.US)
        val tts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        rule.runOnUiThread { tts.onInitListener.onInit(TextToSpeech.SUCCESS) }
        var spokenSoFar = 0
        repeat(30) { i ->
            waitText("Soru ${i + 1} / 30")
            rule.waitForIdle()
            if (rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()) {
                val before = tts.spokenTextList.size
                assertEquals("cevaptan önce kendiliğinden çalmamalı", spokenSoFar, before)
                rule.onNodeWithContentDescription("Kelimeyi dinle").assertIsEnabled().performClick()
                assertEquals(before + 1, tts.spokenTextList.size)
                val count = tts.spokenTextList.size
                if (!typingShot) {
                    // 3 ipucu hakkı + 4. basışta otomatik yanlış ve doğru cevap gösterimi
                    rule.onNodeWithText("  İpucu (0/3)").performScrollTo().performClick()
                    rule.onNodeWithText("  İpucu (1/3)").performScrollTo().performClick()
                    rule.onNodeWithText("  İpucu (2/3)").performScrollTo().performClick()
                    shot("06_yazma")
                    rule.onNodeWithText("  İpucu (3/3)").performScrollTo().performClick()
                    waitText("3 ipucu hakkı doldu, soru yanlış sayıldı.")
                    typingShot = true
                } else rule.onNodeWithText("Bilmiyorum").performScrollTo().performClick()
                waitText("Doğru cevap: ")
                rule.waitForIdle()
                assertEquals(count + 1, tts.spokenTextList.size)   // cevaptan sonra kendiliğinden bir kez
                rule.onNodeWithText("Doğru cevap: ${tts.lastSpokenText}", substring = true).assertExists()
                spokenSoFar = tts.spokenTextList.size
            } else {
                click("A)", substring = true)
                if (!optionShot) { waitText("Devam"); shot("21_quiz"); optionShot = true }
            }
            waitText("Devam")
            rule.onNodeWithText("Devam").performClick()
        }
        waitText("Yazma soruları: 0 / 10 doğru")
        waitText("1 soru 3 ipucu hakkı dolduğu için yanlış sayıldı.")
        shot("07_calisma_sonuc")
        click("Kartı Aç")
        waitText("Kelime Kartı")
        waitText("Gramer")
        back()
        waitText("Yazma soruları: 0 / 10 doğru")
        assertEquals(10, runBlocking { repo.reviewListIds().size })
    }

    @Test fun `tekrar sekmeleri, listeden kart ve geri`() {
        val ids = study(wrong = 3)
        runBlocking { repo.setStuck(ids[5], true); repo.setFavorite(ids[6], true); repo.setFavorite(ids[7], true) }
        launch()
        // Ana ekranda dağınık tekrar düğmeleri yok, tek "Tekrar" düğmesi var
        rule.onAllNodesWithText("Genel Tekrar").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        click("Tekrar")
        waitText("Tekrar Listeleri")
        rule.onNodeWithText("Genel Tekrarı Başlat").assertExists()
        shot("08a_tekrar_merkezi")
        rule.onNodeWithText("Yanlış Cevap (3)").performScrollTo().performClick()
        waitText("Bu listeyi çalış")
        rule.onAllNodesWithText("Takılan (1)").onFirst().assertExists()
        rule.onAllNodesWithText("Favori (2)").onFirst().assertExists()
        shot("08_tekrar")
        for ((tab, pick) in listOf("Yanlış Cevap (3)" to ids.take(3), "Takılan (1)" to listOf(ids[5]), "Favori (2)" to listOf(ids[6]))) {
            click(tab)
            val w = runBlocking { repo.byIds(pick).first() }
            waitText(w.word)
            rule.onAllNodes(hasText(w.word)).onFirst().performClick()
            waitText("Kelime Kartı")
            waitText("Gramer")
            shot("09_kart_listeden")
            back()
            waitText("Bu listeyi çalış")
        }
    }

    @Test fun `kelime ekleme, uyari, bos alanli kart ve calisma sayfasi`() {
        launch()
        // Ana ekranda Kelime Ekle / Kelime Bul yok; Ayarlar içinde
        rule.onAllNodesWithText("Kelime Ekle").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onAllNodesWithText("Kelime Bul").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText("Kelime Yönetimi")
        rule.onNodeWithText("Kelime Ekle").performScrollTo().performClick()
        waitText("İngilizce kelime *")
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("abolish")
        fields[1].performTextInput("deneme")
        click("Ekle")
        waitText("zaten listede")
        shot("10_kelime_uyari")
        fields[0].performTextInput("zz")
        rule.waitUntil(5_000) { rule.onAllNodesWithText("zaten listede", substring = true).fetchSemanticsNodes().isEmpty() }
        click("Ekle")
        waitText("eklendi.")
        waitText("Eklediğim kelimeler (1)")
        shot("11_kelime_eklendi")
        val mine = runBlocking { repo.userWordsFlow().first().single() }
        rule.onNodeWithText(mine.word).performClick()
        waitText("Kelime Kartı")
        rule.onAllNodesWithText("Gramer").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        shot("12_bos_alanli_kart")
        back(); waitText("İngilizce kelime *")
        back(); waitText("Kelime Yönetimi")
        back(); waitText("Yeni Kelime Çalışması (10 kelime)")
        click("Benim Çalışmam")
        waitText("Yeni çalışma sayfası aç")
        click("Yeni çalışma sayfası aç")
        waitText("Sayfayı oluştur")
        waitText(mine.word)
        click("Tümünü seç")
        click("Sayfayı oluştur")
        waitText("Çalış (1 kelime)")
        shot("13_calismalarim")
        click("Çalış (1 kelime)")
        waitText("Kart 1 / 1")
        click("Quize Başla")
        waitText("Soru 1 / 30")
    }

    @Test @Config(qualifiers = "+night") fun `koyu tema ve secim ekranlari`() {
        study(wrong = 1)
        launch()
        shot("14_ana_koyu")
        click("Sınavlar")
        waitText("YDS Deneme Sınavı")
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Yazma Sınavı"))
        click("Yazma Sınavı")
        waitText("Tümü (10 soru)")
        shot("15_yazma_secim_koyu")
        click("Tümü (10 soru)")
        waitText("Soru 1 / 10")
        waitText("harf")
        shot("16_yazma_koyu")
        back(); waitText("Çıkmak istiyor musun?"); click("Çık")
        waitText("Yeni Kelime Çalışması (10 kelime)")
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
        shot("17_kart_on_koyu")
        click("Anlamı görmek için karta dokun")
        waitText("Satır Altı Bire Bir Dizilim (İnterlineer)")
        waitText("Gramer")
        shot("18_kart_arka_koyu")
        repeat(9) { click("Sonraki"); rule.waitForIdle() }
        click("Quize Başla")
        waitText("Soru 1 / 30")
        var i = 1
        while (rule.onAllNodesWithText("A)", substring = true).fetchSemanticsNodes().isEmpty()) {
            rule.onNodeWithText("Bilmiyorum").performScrollTo().performClick()
            waitText("Devam"); rule.onNodeWithText("Devam").performClick(); waitText("Soru ${++i} / 30")
        }
        click("A)", substring = true)
        waitText("Devam")
        shot("19_quiz_koyu")
    }

    @Test fun `ayarlar - tema aninda degisir, cift onayli sifirlama ana ekrana doner`() {
        val ids = study(wrong = 2)
        runBlocking { repo.setFavorite(ids[4], true); repo.saveUserWord(null, "zzmine", "benim", "", null) }
        launch()
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText("Baştan başla")
        click("Karanlık")
        waitTheme(ThemeMode.DARK)
        shot("22_ayarlar_koyu")
        click("Aydınlık")
        waitTheme(ThemeMode.LIGHT)
        shot("23_ayarlar")
        rule.onNodeWithText("Çalışmaları sıfırla").performScrollTo()
        shot("23b_ayarlar_alt")
        click("Çalışmaları sıfırla")
        waitText("Şunlar silinecek")
        rule.onNodeWithText("Kendi eklediğim kelimeleri de sil").assertIsOff()
        shot("24_sifirla_onay")
        click("Devam et")
        waitText("Son onay")
        shot("25_sifirla_yaz")
        rule.onNodeWithText("Sıfırla").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("SIFIR")
        rule.onNodeWithText("Sıfırla").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("LA")
        rule.waitForIdle()
        assertEquals(10, runBlocking { repo.statsFlow().first().studied })   // son dokunuşa kadar hiçbir şey silinmez
        rule.onNodeWithText("Sıfırla").performScrollTo().assertIsEnabled().performClick()
        // Sıfırlamadan sonra saat sorusu yeniden gelir
        waitText("Günün hangi saatinde çalışmak istersin?")
        click("Daha sonra")
        waitText("Çalışma 0 / 311")
        rule.onNodeWithText("Yeni Kelime Çalışması (10 kelime)").assertIsEnabled()
        assertEquals(0, runBlocking { repo.reviewListsFlow().first().favorite.size })
        assertEquals(1, runBlocking { repo.userWordsFlow().first().size })
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
    }

    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    @Test fun `kelime bul - ara, suz, sec ve secilenlerle calis`() {
        val ids = study(wrong = 2)
        runBlocking { settings.setStudySize(15); repo.applyStudySize(); repo.setFavorite(ids[4], true) }
        launch(size = 15)
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText("Kelime Yönetimi")
        shot("27_ayarlar_kelime_yonetimi")
        rule.onNodeWithText("Kelime Bul").performScrollTo().performClick()
        waitText("3109 kelime bulundu")
        rule.onNodeWithText("Seçilenlerle çalışma başlat").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("  ABOLISH ")
        waitText("1 kelime bulundu")
        rule.onNodeWithContentDescription("abolish kelimesini seç").performClick()
        waitText("Seçilen: 1 / 15 kelime")
        // Satıra dokununca kart açılır; dönünce arama ve seçim yerinde
        click("abolish")
        waitText("Kelime Kartı")
        back()
        waitText("Seçilen: 1 / 15 kelime")
        waitText("1 kelime bulundu")
        rule.onNodeWithContentDescription("Aramayı temizle").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("qqqq")
        waitText("Aramana uyan kelime bulunamadı")
        shot("28_bul_bos")
        rule.onNodeWithContentDescription("Aramayı temizle").performClick()
        click("Favori")
        waitText("1 kelime bulundu")
        click("Favori")
        click("Çalışıldı")
        waitText("10 kelime bulundu")
        val studied = runBlocking { repo.byIds(ids) }.sortedBy { it.word.lowercase() }
        studied.take(4).forEach { rule.onNodeWithContentDescription("${it.word} kelimesini seç").performClick() }
        waitText("Seçilen: 5 / 15 kelime")
        shot("29_bul_secim")
        // 5 kelime tek çalışma; 16 kelime iki çalışma
        click("Çalışılmadı")
        waitText("3099 kelime bulundu")
        rule.onNode(hasSetTextAction()).performTextInput("ab")
        rule.waitForIdle()
        val more = runBlocking { com.ydskelime.app.domain.WordSearch(repo.allWordsFlow().first()) }
            .find("ab", com.ydskelime.app.domain.WordFilter(studied = false)).filter { it.word != "abolish" }.take(5)
        more.forEach { rule.onNodeWithContentDescription("${it.word} kelimesini seç").performClick() }
        waitText("Seçilen: 10 / 15 kelime")
        runBlocking { settings.setStudySize(10); settings.setStudySize(15) }
        click("Seçilenlerle çalışma başlat")
        waitText("Kart 1 / 10")
        repeat(9) { click("Sonraki"); rule.waitForIdle() }
        click("Quize Başla")
        waitText("Soru 1 / 30")
        val page = runBlocking { repo.userStudiesFlow().first().single() }
        assertEquals("Seçtiğim 10 kelime" to 10, page.name to page.total)
    }

    @Test fun `cok gruplu secimde siradaki gruba gecilir`() {
        study(wrong = 0)
        val pick = runBlocking { repo.allWordsFlow().first() }.filter { it.studied }.take(1).map { it.id }
        val mine = runBlocking { (repo.saveUserWord(null, "zzmine", "benim", "", null) as com.ydskelime.app.data.SaveResult.Saved).id }
        val study = runBlocking { repo.createUserStudy("Deneme", pick + mine)!! }
        val vm = SessionViewModel(repo, QuizKind.USER_STUDY, null, study)
        var continued = 0
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { SessionScreen(repo, vm, {}, {}, { continued++ }, {}) }
        }
        waitText("Kart 1 / 2")
        // Sonuç ekranı açılmadan sayfaya kelime eklenmiş gibi: kalan kelime sayısı ekranda yazar
        runBlocking { db.userStudies().insertWords(listOf(com.ydskelime.app.data.UserStudyWordEntity(study, 2000, 9))) }
        click("Sonraki"); rule.waitForIdle()
        click("Quize Başla")
        waitText("Soru 1 / ")
        while (count("Sonuç") == 0) {
            if (count("A)") > 0) click("A)", substring = true)
            else rule.onNodeWithText("Bilmiyorum").performScrollTo().performClick()
            waitText("Devam")
            rule.onNodeWithText("Devam").performClick()
            rule.waitForIdle()
            rule.waitUntil(5_000) { count("Soru ") > 0 || count("Sonuç") > 0 }
        }
        waitText("Sıradaki gruba geç (1 kelime kaldı)")
        shot("30_siradaki_grup")
        click("Sıradaki gruba geç (1 kelime kaldı)")
        assertEquals(1, continued)
    }

    @Test fun `ilk acilista saat sorulur, saat secilir, izin yoksa nedeni yazar`() {
        runBlocking { settings.resetStudySettings() }
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        launch(size = null)
        waitText("Günün hangi saatinde çalışmak istersin?")
        shot("31_saat_sorusu")
        click("  Saat seç")
        waitText("Çalışma saati")
        rule.waitForIdle()
        click("Tamam")
        waitText("20:00")
        rule.onNodeWithContentDescription("20:00 saatini düzenle").assertExists()
        shot("32_saat_secildi")
        click("Hatırlatmaları kur")
        rule.waitUntil(5_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            shadowOf(rule.activity).lastRequestedPermission != null   // izin saat seçildikten sonra istenir
        }
        assertEquals(
            listOf(android.Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(rule.activity).lastRequestedPermission.requestedPermissions.toList(),
        )
        assertEquals(0, count("Bildirim izni kapalı"))
        // Kullanıcı izin penceresinde reddetti
        rule.runOnUiThread {
            rule.activity.onRequestPermissionsResult(
                shadowOf(rule.activity).lastRequestedPermission.requestCode,
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED),
            )
        }
        waitText("Bildirim izni kapalı")
        rule.onNodeWithText("Kesin alarm izni kapalı", substring = true).assertExists()
        shot("33_izin_yok")
        click("Tamam")
        waitText("Yeni Kelime Çalışması (10 kelime)")
        assertEquals("20:00", runBlocking { settings.reminders.first().encodeTimes() })
    }

    @Test @Config(qualifiers = "+night") fun `ayarlarda kelime sayisi ve hatirlatma saatleri`() {
        launch()
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText("Tavsiye edilen")
        rule.onNodeWithText("20 kelime").performScrollTo().performClick()
        rule.waitUntil(5_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking { repo.status().progress.groupCount == 156 }
        }
        shot("34_ayar_kelime_sayisi_koyu")
        runBlocking { settings.updateReminders { it.add(com.ydskelime.app.domain.ReminderTime(8, 30)) } }
        waitText("08:30")
        rule.onNodeWithText("Pil tasarrufu", substring = true).performScrollTo()
        shot("35_ayar_hatirlatma_koyu")
        rule.onNodeWithContentDescription("08:30 saatini sil").performScrollTo().performClick()
        waitText("Saat seçilmedi")
        back()
        waitText("Yeni Kelime Çalışması (20 kelime)")
        click("Yeni Kelime Çalışması (20 kelime)")
        waitText("Kart 1 / 20")
    }

    @Test fun `dinle yaz ses gelmezse nedenini ekranda yazar`() {
        val q = com.ydskelime.app.domain.Question(1, QuestionType.LISTENING, "Azalmak", null, emptyList(), -1, accepted = listOf("decline"))
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) {
                androidx.compose.runtime.CompositionLocalProvider(LocalSpeaker provides rememberSpeaker()) { PromptCard(q) }
            }
        }
        rule.runOnUiThread { shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS) }
        rule.onNodeWithContentDescription("Kelimeyi tekrar dinle").performClick()
        waitText("İngilizce ses verisi yok")
        rule.onNodeWithText("Ses ayarlarını aç").assertIsEnabled()
        shot("26_ses_yok")
    }

    @Test fun `animasyonlar kapaliyken kart aninda doner`() {
        android.provider.Settings.Global.putFloat(
            rule.activity.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f,
        )
        launch()
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
        rule.mainClock.autoAdvance = false
        click("Anlamı görmek için karta dokun")
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithText("Gramer").assertExists()
        rule.mainClock.autoAdvance = true
    }

    @Test fun `turune gore calis - filtrele, kart ac ve calisma baslat`() {
        launch()
        click("Türüne Göre Çalış")
        waitText("Sözcük türü seç")
        for (label in listOf("İsim", "Fiil", "Sıfat", "Zarf", "Edat", "Bağlaç", "Deyim / Kalıp")) {
            rule.onNodeWithText("$label (", substring = true).assertExists()
        }
        rule.onNodeWithText("Edat (", substring = true).performClick()
        waitText("Edat — 0 /")
        shot("36_turune_gore")
        click("Edat çalış (10 kelime)")
        waitText("Kart 1 / 10")
        // Hem üst başlıkta hem kelime kartı rozetinde tür etiketi görünür
        assertEquals(2, rule.onAllNodesWithText("Edat").fetchSemanticsNodes().size)
        repeat(9) { click("Sonraki"); rule.waitForIdle() }
        click("Quize Başla")
        waitText("Soru 1 / 30")
    }

    @Test @Config(qualifiers = "w375dp-h812dp-xhdpi") fun `ana ekran 375dp dar ekranda tasmasiz gorunur`() {
        launch()
        rule.onAllNodesWithText("Yazma Sınavı").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        for (label in listOf("Yeni Kelime Çalışması (10 kelime)", "Yeni Gramer Çalışması", "Kelimelerim", "Tekrar", "Türüne Göre Çalış", "Benim Çalışmam", "Sınavlar", "Gramer", "İstatistik")) {
            rule.onAllNodesWithText(label).onFirst().performScrollTo().assertIsDisplayed()
        }
        shot("37_ana_375dp")
        // Yeni Gramer Çalışması butonu doğrudan sıradaki gramer kartını açar
        click("Yeni Gramer Çalışması")
        waitText("Hafızada Kalıcı Özet")
        back()
        waitText("Yeni Kelime Çalışması (10 kelime)")
    }

    @Test @Config(qualifiers = "w720dp-h1280dp-xhdpi") fun `ana ekran 1440px genis ekranda tasmasiz gorunur`() {
        launch()
        rule.onAllNodesWithText("Yazma Sınavı").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        for (label in listOf("Yeni Kelime Çalışması (10 kelime)", "Yeni Gramer Çalışması", "Kelimelerim", "Tekrar", "Türüne Göre Çalış", "Benim Çalışmam", "Sınavlar", "Gramer", "İstatistik")) {
            rule.onAllNodesWithText(label).onFirst().performScrollTo().assertIsDisplayed()
        }
        shot("38_ana_1440px")
    }

    @Test fun `edat ve baglac kartlarinda mevcut dilbilgisinin altinda kullanim ve gerekce gorunur`() {
        // Edat kartı (301: despite)
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { WordCardScreen(repo, 301, onBack = {}) }
        }
        waitText("Edat Kullanımı")
        rule.onNodeWithText("Gramer").assertExists()
        rule.onNodeWithText("Kullanım durumu").assertExists()
        rule.onNodeWithText("Tercih edilme gerekçesi").assertExists()
        shot("39_edat_karti")
    }

    @Test fun `baglac kartinda baglac kullanimi gorunur, normal kelimede gorunmez`() {
        var id by androidx.compose.runtime.mutableStateOf(1960) // although (conj)
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) { WordCardScreen(repo, id, onBack = {}) }
        }
        waitText("Bağlaç Kullanımı")
        rule.onNodeWithText("Gramer").assertExists()
        rule.onNodeWithText("Kullanım durumu").assertExists()
        rule.onNodeWithText("Tercih edilme gerekçesi").assertExists()
        shot("40_baglac_karti")
        // Normal fiil (1: abolish) — mevcut Gramer kalır, edat/bağlaç kullanım kutusu çıkmaz
        id = 1
        waitText("abolish")
        rule.onNodeWithText("Gramer").assertExists()
        assertEquals(0, count("Edat Kullanımı"))
        assertEquals(0, count("Bağlaç Kullanımı"))
        assertEquals(0, count("Tercih edilme gerekçesi"))
    }

    @Test fun `sinavlar ekrani - pasif yds aciklamasi, yazma sinavi, 5 sikli yds deneme ve calisma tekrari`() {
        launch()
        click("Sınavlar")
        waitText("YDS Deneme Sınavı (5 Şıklı)")
        // Hiç kelime çalışılmadıysa YDS deneme düğmesi pasif ve nedeni açıkça yazar
        rule.onNodeWithText("YDS Denemesini Başlat").assertIsNotEnabled()
        rule.onNodeWithText("en az 5 kelime çalışmış olmalısın", substring = true).assertExists()

        // 10 kelime çalışıldıktan sonra YDS deneme açılır ve tamamlanan çalışma tekrar çözülebilir
        study(wrong = 1)
        waitText("Çalışılmış kelime: 10")
        rule.onNodeWithText("YDS Denemesini Başlat").assertIsEnabled()
        shot("41_sinavlar")

        // YDS 5 şıklı denemeye gir: önce Konu ve Soru Dağılımı önizleme ekranı açılır
        click("YDS Denemesini Başlat")
        waitText("Sınav Önizleme")
        waitText("Konu ve Soru Dağılımı")
        waitText("Cümlede Boşluk Doldurma")
        waitText("Cloze Test (Paragraf Boşluk)")
        shot("56_yds_onizleme")
        click("Sınavı Başlat")
        waitText("Soru 1 / 20")
        for (letter in listOf("A)", "B)", "C)", "D)", "E)")) {
            rule.onNodeWithText(letter, substring = true).assertExists()
        }
        shot("42_yds_deneme")
        // Gerçek sınav deneyimi: şık seçildiğinde doğru/yanlış veya çözüm AÇILMAZ
        click("A)", substring = true)
        rule.waitForIdle()
        assertEquals(0, count("Tam Türkçe Çeviri"))
        assertEquals(0, count("Doğru cevap!"))
        assertEquals(0, count("Yanlış cevap"))
        waitText("Sonraki Soru")
        back(); waitText("Sınavdan çıkılsın mı?"); click("Çık")
        waitText("YDS Deneme Sınavı (5 Şıklı)")

        // Cümle Tamamlama Sınavı, Yazma Sınavı ve Tamamlanan Çalışma 1 sınavı listede görünür
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Cümle Tamamlama Sınavı"))
        click("Cümle Tamamlama Sınavı")
        waitText("Tümü (10 soru)")
        click("Tümü (10 soru)")
        waitText("Cümle Tamamlama Sınavı")
        waitText("Boşluğa uygun kelimeyi seçin.")
        waitText("Soru 1 / 10")
        back(); waitText("Çıkmak istiyor musun?"); click("Çık")
        waitText("Yeni Kelime Çalışması (10 kelime)")
        click("Sınavlar")
        waitText("YDS Deneme Sınavı (5 Şıklı)")

        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Yazma Sınavı"))
        rule.onNodeWithText("Yazma Sınavı").assertExists()
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Tekrar Çöz"))
        click("Tekrar Çöz")
        waitText("Çalışma Sınavı Tekrarı")
        waitText("Soru 1 / 30")
    }

    @Test fun `yds denemesi bitince gecmise kaydedilir, zengin inceleme ve yeniden cozme calisir`() {
        study(wrong = 0)
        launch()
        click("Sınavlar")
        waitText("Geçmiş Deneme Sınavları (0)")
        click("YDS Denemesini Başlat")
        waitText("Sınav Önizleme")
        click("Sınavı Başlat")
        waitText("Soru 1 / 20")
        repeat(20) { i ->
            waitText("Soru ${i + 1} / 20")
            if (i == 19) {
                rule.onNodeWithText("Boş Bırak").performScrollTo().performClick()
            } else {
                click("A)", substring = true)
            }
            val nextLabel = if (i < 19) "Sonraki Soru" else "Sınavı Bitir"
            waitText(nextLabel)
            rule.onNodeWithText(nextLabel).performScrollTo().performClick()
        }
        waitText("Sınav geçmişe kaydedildi.")
        waitText("1 boş")
        // Sınav bitince toplu çözüm incelemesi doğrudan açılır
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Toplu Çözüm İncelemesi (20 soru)"))
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Tüm Soruları İncele"))
        click("Tüm Soruları İncele")
        waitText("Deneme İncelemesi")
        waitText("Bu Sınavı Yeniden Çöz")
        // Zengin çözüm alanları: Tam Türkçe Çeviri + Püf noktaları + tıklanabilir Gramer bağlantısı
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Tam Türkçe Çeviri"))
        rule.onNodeWithText("Tam Türkçe Çeviri").assertExists()
        shot("45_yds_inceleme")
        back()
        waitText("Geçmiş Deneme Sınavları (1)")
        shot("46_sinavlar_gecmis")
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Yeniden Çöz"))
        click("Yeniden Çöz")
        waitText("Sınav Önizleme")
        click("Sınavı Başlat")
        waitText("Soru 1 / 20")
    }

    @Test fun `kutucuklu interlineer gorunumu aydinlik ve karanlik temada baslikla gorunur`() {
        var dark by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            YdsTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                WordCardScreen(repo, 3, onBack = {})
            }
        }
        waitText("Satır Altı Bire Bir Dizilim (İnterlineer)")
        rule.onNodeWithText("Eş Anlamlılar").assertExists()
        shot("43_interlineer_acik")
        dark = true
        rule.waitForIdle()
        waitText("Satır Altı Bire Bir Dizilim (İnterlineer)")
        rule.onNodeWithText("Eş Anlamlılar").assertExists()
        shot("44_interlineer_koyu")
    }

    @Test fun `gramer bolumu akici sayfa duzeni, alti cizili ogeler, tekil baglac tanimlari ve 10 soruluk karma sinavla calisir`() {
        launch()
        click("Gramer")
        waitText("Sınav Odaklı Gramer Konuları")
        waitText("Simple Present Tense (Geniş Zaman)")
        shot("47_gramer_liste")

        // Passive konusu: Akıcı sayfa düzeni (flip kart YOK) ve zorunlu 5 bölüm sırası:
        // 1. Özet -> 2. Formüller -> 3. Örnek Cümleler (Orta [altı çizili ögeler] + YDS) -> 4. Anlatım -> 5. Taktikler
        rule.onNode(hasSetTextAction()).performTextInput("passive")
        waitText("Passive Voice Temelleri (be + V3)")
        click("Passive Voice Temelleri (be + V3)", substring = true)
        waitText("Hafızada Kalıcı Özet")
        assertEquals(0, count("Ön Yüz: Konu & Taktikler"))
        assertEquals(0, count("Arka Yüz: Örnekler"))

        val summaryTop = rule.onNodeWithText("Hafızada Kalıcı Özet").fetchSemanticsNode().boundsInRoot.top
        val patternsTop = rule.onNodeWithText("Hızlı Formüller ve Kalıplar").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Hızlı Formüller ve Kalıplar özetin hemen altında olmalı", patternsTop > summaryTop)
        shot("48_gramer_detay_acik")

        val list = rule.onNode(androidx.compose.ui.test.hasScrollAction())
        // 3. Örnek Cümleler formüllerin hemen altında + orta düzey örneklerde altı çizili öge etiketleri
        list.performScrollToNode(hasText("Orta Seviye Örnek Cümleler"))
        rule.onNodeWithText("Orta Seviye Örnek Cümleler").assertExists()
        list.performScrollToNode(hasText("Edilgen Özne"))
        rule.onAllNodesWithText("Edilgen Özne").onFirst().assertExists()
        rule.onAllNodesWithText("Edilgen Yüklem").onFirst().assertExists()
        shot("53_gramer_ornek_ogeler")

        list.performScrollToNode(hasText("YDS Formatında Örnek Cümleler"))
        rule.onNodeWithText("YDS Formatında Örnek Cümleler").assertExists()

        // 4. Detaylı Konu Anlatımı ve 5. Taktikler ve ÖSYM Tuzakları
        list.performScrollToNode(hasText("Detaylı Konu Anlatımı ve Önemli Vurgular"))
        rule.onNodeWithText("Önemli Vurgular").assertExists()
        list.performScrollToNode(hasText("Taktikler ve ÖSYM Tuzakları"))
        rule.onNodeWithText("Taktikler ve ÖSYM Tuzakları").assertExists()

        runBlocking { settings.setTheme(ThemeMode.DARK) }
        waitTheme(ThemeMode.DARK)
        shot("49_gramer_detay_koyu")

        // Geri dön, Zıtlık Bağlaçları konusunda tekil bağlaç tanımlarını doğrula
        runBlocking { settings.setTheme(ThemeMode.LIGHT) }
        waitTheme(ThemeMode.LIGHT)
        back()
        waitText("Sınav Odaklı Gramer Konuları")
        rule.onNodeWithContentDescription("Temizle").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("although")
        waitText("Zıtlık Bağlaçları (Contrast & Concession)")
        click("Zıtlık Bağlaçları (Contrast & Concession)", substring = true)
        waitText("Hafızada Kalıcı Özet")
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Tekil Bağlaç Tanımları (12)"))
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("1. although"))
        rule.onNodeWithText("1. although").assertExists()
        shot("51_gramer_baglac_tekil")

        // Konu tamamlama -> 10 soruluk 3-türlü karma bölüm sınavı geçişi
        back()
        waitText("Sınav Odaklı Gramer Konuları")
        rule.onNodeWithContentDescription("Temizle").performClick()
        rule.onAllNodes(androidx.compose.ui.test.hasScrollAction())[1]
            .performScrollToNode(hasText("Inversion", substring = true))
        rule.onNodeWithText("Inversion", substring = true).performClick()
        waitText("Bölüm Sınavına Başla (10 Soru)")
        rule.onNodeWithText("Bölüm Sınavına Başla (10 Soru)").assertIsNotEnabled()

        rule.onNodeWithText("Olumsuz Zarf", substring = true).performClick()
        waitText("Hafızada Kalıcı Özet")
        rule.onNodeWithText("Tamamladım ✓").performClick()
        waitText("Konu Tamamlandı — Konu Sınavı")
        rule.onNodeWithText("Bölüm Sınavına Başla").performClick()
        waitText("Soru 1 / ")
        waitText("Paragraf Boşluk Doldurma")
        for (letter in listOf("A)", "B)", "C)", "D)", "E)")) {
            rule.onNodeWithText(letter, substring = true).assertExists()
        }
        shot("54_gramer_quiz")
        click("A)", substring = true)
        waitText("Tam Türkçe Çeviri")
        waitText("Sonraki Soru")
        back()
        waitText("Gramer quizinden çıkılsın mı?")
        rule.onNodeWithText("Çık").performClick()
        // Tamamlanan konuya serbestçe geri dönülebilir (kilit yok)
        waitText("Tekrar Ettim ✓")
    }

    @Test fun `istatistik ekrani veri yokken uyari ve veri varken ilerleme grafigini gosterir`() {
        launch()
        click("İstatistik")
        waitText("İlerleme Grafiği")
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Grafik için henüz yeterli çalışma verisi yok"))
        rule.onNodeWithText("Grafik için henüz yeterli çalışma verisi yok").assertExists()
        back()

        // Çalışma ve gramer kaydı ekle -> grafik çizilmeli
        study(wrong = 2)
        runBlocking { repo.markGrammarTopicCompleted("tenses_simple_present", "Tenses") }
        click("İstatistik")
        waitText("İlerleme Grafiği")
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Çalışılan Kelime & Gramer"))
        rule.onNodeWithText("Günlük (7 Gün)").assertExists()
        rule.onNodeWithText("Haftalık (6 Hafta)").assertExists()
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Quiz & Deneme Başarı Eğilimi (%)"))
        shot("57_istatistik_grafik")
    }

    @Test fun `kelime kartindaki gramer kutusu tiklaninca ilgili gramer kartina gider ve guvenli geri doner`() {
        launch()
        // Çalışma kartı (FlipWordCard) üzerinden Gramer tıklaması
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
        click("Anlamı görmek için karta dokun")
        waitText("Gramer")
        waitText("Konu kartını aç →")
        shot("52_kelime_karti_gramer")
        rule.onNodeWithText("Konu kartını aç →").performScrollTo().performClick()
        waitText("Hafızada Kalıcı Özet")
        waitText("Hızlı Formüller ve Kalıplar")
        // Geri basınca çalışma kartı oturumu bozulmadan geri gelir
        back()
        waitText("Kart 1 / 10")
    }

    @Test fun `tam kelime kartinda gramer tiklamasi dogru konu kimligini acar`() {
        var openedTopic: String? = "UNSET"
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) {
                WordCardScreen(
                    repo = repo,
                    wordId = 1960, // although (conj) -> conj_contrast
                    onBack = {},
                    onOpenGrammar = { openedTopic = it },
                )
            }
        }
        waitText("Gramer")
        waitText("Konu kartını aç →")
        rule.onNodeWithText("Konu kartını aç →").performScrollTo().performClick()
        assertEquals("conj_contrast", openedTopic)
    }

    @Test fun `gramer baglantisi yoksa kartta pasif nedeni acikca yazar`() {
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) {
                WordCardScreen(repo = repo, wordId = 1, onBack = {}, onOpenGrammar = null)
            }
        }
        waitText("Gramer")
        waitText("Gramer bağlantısı bu ekranda kapalı")
    }

    @Test fun `ayarlarda cumle ceviri gorunumu interlineer ve normal arasinda aninda degisir`() {
        launch()
        rule.onNodeWithContentDescription("Ayarlar").performClick()
        waitText("Cümle Çeviri Görünümü")
        rule.onNodeWithText("Normal Cümle Çevirisi").performScrollTo().performClick()
        rule.waitUntil(5_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking { settings.translationView.first() == com.ydskelime.app.data.TranslationViewMode.NORMAL }
        }
        back()
        waitText("Yeni Kelime Çalışması (10 kelime)")
        click("Yeni Kelime Çalışması (10 kelime)")
        waitText("Kart 1 / 10")
        click("Anlamı görmek için karta dokun")
        waitText("Örnek Cümle")
        assertEquals(0, count("Satır Altı Bire Bir Dizilim (İnterlineer)"))
        shot("50_normal_ceviri_karti")
    }

    @Test fun `kelime kartinda veritabaninda olan es anlamli tiklaninca o kelimenin kartini acar`() {
        var openedWordId: Int? = null
        val eliminateId = runBlocking { repo.wordIdIndex()["eliminate"] }
        assertTrue("eliminate veritabanında bulunmalı", eliminateId != null)
        rule.setContent {
            YdsTheme(ThemeMode.LIGHT) {
                WordCardScreen(
                    repo = repo,
                    wordId = 1, // abolish: synonyms = "eliminate, do away with, Put an end, eradicate"
                    onBack = {},
                    onOpenWord = { openedWordId = it },
                )
            }
        }
        waitText("Eş Anlamlılar")
        waitText("eliminate →")
        shot("55_es_anlamli_tikla")
        rule.onNodeWithText("eliminate →").performScrollTo().performClick()
        assertEquals(eliminateId, openedWordId)
    }

    @Test fun `v6 bes sekmeli alt gezinme, kelimelerim ve profil zaman filtreleri calisir`() {
        launch()
        waitText("Bugünkü Görevler")
        shot("58_ana_v6")
        click("Günün Kelimesi")
        waitText("Kelime Kartını Aç")
        // 5 sekmeli alt çubuktan Kelimeler ve Ayarlar sekmelerini doğrula
        rule.onAllNodesWithText("Kelimeler").onFirst().performClick()
        waitText("Kelimelerim")
        waitText("Türüne Göre Çalış")
        shot("59_kelimeler_hub")
        rule.onAllNodesWithText("Ayarlar").onFirst().performClick()
        waitText("Görünüm")
        // Üst sol köşedeki Profil butonundan Profil & İstatistik ekranını aç
        rule.onNodeWithContentDescription("Profil").performClick()
        waitText("Performans Özeti")
        rule.onNodeWithText("Bugün").assertExists()
        rule.onNodeWithText("Son 7 Gün").assertExists()
        rule.onNodeWithText("Son 30 Gün").assertExists()
        rule.onNodeWithText("Tüm Zamanlar").assertExists()
        shot("60_profil_hub")
    }
}
