package com.ydskelime.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SaveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowTextToSpeech
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.time.Duration
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class SpeakerAndImageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Robolectric'te medya sesi baştan 0'dır; gerçek telefondaki gibi açık başlasın. */
    @Before fun volumeUp() = audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)

    /** Robolectric motoru kendiliğinden "başladı" der; dinleyici kaldırılınca susan bir motor gibi davranır. */
    private fun mute() = ShadowTextToSpeech.getLastTextToSpeechInstance().setOnUtteranceProgressListener(null)

    private fun engineReady(): ShadowTextToSpeech {
        val shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
        return shadow
    }

    @Test fun `ingilizce ses varsa okur, motor hazir olmadan basilirsa bekletir`() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.US)
        val speaker = Speaker(context)
        speaker.speak("take sth. for granted")
        val shadow = engineReady()
        assertEquals("take something for granted", shadow.lastSpokenText)
        speaker.speak("rely")
        assertEquals("rely", shadow.lastSpokenText)
        assertNull(ShadowToast.getLatestToast())
    }

    @Test fun `ingilizce ses yoksa kisa mesaj gosterir`() {
        val speaker = Speaker(context)
        val shadow = engineReady()
        speaker.speak("rely")
        assertNull(shadow.lastSpokenText)
        assertEquals(SpeechProblem.NO_VOICE.message, ShadowToast.getTextOfLatestToast())
    }

    @Test fun `ses yokken otomatik calma yalniz bir kez uyarir, dugme her seferinde`() {
        val speaker = Speaker(context)
        engineReady()
        repeat(3) { speaker.speak("rely", auto = true) }
        assertEquals(1, ShadowToast.shownToastCount())
        speaker.speak("rely")
        assertEquals(2, ShadowToast.shownToastCount())
    }

    private fun voice(name: String, locale: Locale, online: Boolean = false) =
        Voice(name, locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, online, emptySet())

    private fun ShadowTextToSpeech.fail() {
        val n = spokenTextList.size
        utteranceProgressListener.onError("yds$n", TextToSpeech.ERROR_SYNTHESIS)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ShadowTextToSpeech.begin(n: Int = spokenTextList.size) {
        utteranceProgressListener.onStart("yds$n")
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun `bozuk seste siradaki ses denenir`() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.US)
        listOf("bozuk", "saglam").forEach { ShadowTextToSpeech.addVoice(voice(it, Locale.US)) }
        val speaker = Speaker(context)
        val shadow = engineReady()
        speaker.speak("rely")
        val first = shadow.currentVoice.name
        shadow.fail()
        assertEquals(listOf("rely", "rely"), shadow.spokenTextList.toList())
        assertNotEquals(first, shadow.currentVoice.name)
        shadow.begin()
        assertNull(speaker.problem)
        assertNull(ShadowToast.getLatestToast())
    }

    @Test fun `motor kabul edip susarsa yeniden baslatilir, yine olmazsa nedeni bildirilir`() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.US)
        val speaker = Speaker(context)
        val old = engineReady()
        mute()
        speaker.speak("rely", auto = true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        assertTrue(old.isShutdown)
        mute()
        val fresh = engineReady()
        assertEquals("rely", fresh.lastSpokenText)
        assertNull(speaker.problem)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        assertEquals(SpeechProblem.FAILED, speaker.problem)
    }

    @Test fun `motor hic yanit vermezse bildirilir`() {
        val speaker = Speaker(context)
        speaker.speak("rely", auto = true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        assertEquals(SpeechProblem.NO_ENGINE, speaker.problem)
    }

    @Test fun `medya sesi sifirsa soylenir`() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.US)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        val speaker = Speaker(context)
        val shadow = engineReady()
        speaker.speak("rely", auto = true)
        shadow.begin()
        assertEquals(SpeechProblem.MUTED, speaker.problem)
    }

    @Test fun `abd sesi yoksa baska ingilizce ses, yalniz internetli ses varsa uyari`() {
        ShadowTextToSpeech.addVoice(voice("net", Locale.US, online = true))
        val speaker = Speaker(context)
        val shadow = engineReady()
        speaker.speak("rely")
        assertEquals(SpeechProblem.NO_VOICE, speaker.problem)
        assertNull(shadow.lastSpokenText)
        ShadowTextToSpeech.addVoice(voice("uk", Locale.UK))      // kullanıcı bu arada ses kurdu
        speaker.speak("rely")
        assertEquals("rely", shadow.lastSpokenText)
        assertEquals("uk", shadow.currentVoice.name)
    }

    @Test fun `okunus kucuk harfle gosterilir`() {
        assertEquals("Okunuşu: eboliş", readingLabel("Eboliş"))
        assertEquals("Okunuşu: ilebıreyt", readingLabel("İlebıreyt"))
    }

    @Test fun `sozluk kisaltmalari temizlenir`() {
        assertEquals("turn out", Speaker.clean("turn out (to be)"))
        assertEquals("with or against", Speaker.clean("with/against"))
    }

    @Test fun `secilen gorsel uygulamaya kopyalanir, kelime silinince o da silinir`() = runBlocking {
        val db = AppDatabase.create(context)
        val repo = Repository(context, db) { "2026-12-14" }
        repo.ensureInitialized()
        val source = File(context.cacheDir, "galeri.png")
        source.outputStream().use {
            Bitmap.createBitmap(2000, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val path = repo.importImage(Uri.fromFile(source))!!
        assertTrue(source.delete()) // galerideki asıl silinse de kopya kalır
        assertNotNull(BitmapFactory.decodeFile(path))
        val id = (repo.saveUserWord(null, "zzpicture", "resim", "", path) as SaveResult.Saved).id
        assertEquals(path, repo.byIds(listOf(id)).single().imageFile)
        repo.deleteUserWord(id)
        assertFalse(File(path).exists())

        val broken = File(context.cacheDir, "bozuk.png").apply { writeText("resim degil") }
        assertNull(repo.importImage(Uri.fromFile(broken)))
        db.close()
    }
}
