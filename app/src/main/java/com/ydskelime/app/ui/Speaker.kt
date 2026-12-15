package com.ydskelime.app.ui

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.widget.Toast
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.ydskelime.app.R
import java.util.Locale

/** Sesin neden gelmediği; ekranda bu metinle gösterilir. */
enum class SpeechProblem(val message: String) {
    MUTED("Medya sesi kapalı. Telefonun medya (müzik) sesini aç."),
    NO_ENGINE("Cihazında metin okuma motoru yok ya da kapalı. Google Metin Okuma uygulamasını kur veya etkinleştir."),
    NO_VOICE(
        "Cihazında İngilizce ses verisi yok. Ayarlar > Metin okuma bölümünden İngilizce (ABD) sesini kurabilirsin.",
    ),
    FAILED("Metin okuma motoru sesi çalamadı. Metin okuma ayarlarından İngilizce sesi yeniden indirmeyi dene."),
}

/**
 * Android TextToSpeech ile çevrimdışı İngilizce telaffuz (önce ABD sesi, yoksa başka bir İngilizce ses).
 * Ağ gerektiren sesler kullanılmaz. Motor isteği kabul edip sonradan hata verebilir ya da hiç yanıt vermeyebilir;
 * bu durumda sıradaki ses denenir, motor bir kez yeniden başlatılır, yine olmazsa [problem] nedeni bildirir.
 */
class Speaker(context: Context) {
    private enum class State { STARTING, READY, NO_VOICE, NO_ENGINE }
    private class Request(val text: String, val auto: Boolean) {
        var id = ""
        var attempts = 0
        var restarted = false
    }

    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())
    private var state = State.STARTING
    private var request: Request? = null
    private var counter = 0
    /** Otomatik çalmalarda uyarı her soruda değil, yalnızca bir kez gösterilir. */
    private var warned = false
    private var tts: TextToSpeech? = null
    /** Çalışmadığı görülen sesler (bu oturumda yeniden denenmez). */
    private val broken = HashSet<String>()
    private var closed = false

    var problem by mutableStateOf<SpeechProblem?>(null)
        private set

    init { start() }

    private fun start() {
        main.removeCallbacksAndMessages(null)
        tts?.shutdown()
        state = State.STARTING
        var mine: TextToSpeech? = null
        mine = TextToSpeech(app) { status ->
            // Yeniden başlatılan eski motorun geç gelen yanıtı sayılmaz.
            if (!closed && (mine == null || mine === tts)) onEngine(status == TextToSpeech.SUCCESS)
        }
        tts = mine
        mine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) { main.post { started(id) } }
            override fun onDone(id: String) { main.post { if (request?.id == id) request = null } }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String) { main.post { failed(id) } }
            override fun onError(id: String, errorCode: Int) { main.post { failed(id) } }
        })
        if (state == State.STARTING) main.postDelayed({ if (state == State.STARTING) onEngine(false) }, TIMEOUT_MS)
    }

    private fun onEngine(ok: Boolean) {
        main.removeCallbacksAndMessages(null)
        state = if (ok) selectVoice() else State.NO_ENGINE
        request?.let(::play)
    }

    private fun selectVoice(): State {
        val engine = tts ?: return State.NO_ENGINE
        val lang = runCatching { engine.setLanguage(Locale.US) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        val us = lang != TextToSpeech.LANG_MISSING_DATA && lang != TextToSpeech.LANG_NOT_SUPPORTED
        val voices = runCatching { engine.voices }.getOrNull()?.filter { it.locale.language in ENGLISH }.orEmpty()
        // Bazı motorlar ses listesini vermez; o durumda setLanguage sonucu yeterlidir.
        if (voices.isEmpty()) return if (us) State.READY else State.NO_VOICE
        val usable = voices.filter { isOffline(it) && it.name !in broken }
        if (usable.isEmpty()) return State.NO_VOICE
        val current = runCatching { engine.voice }.getOrNull()
        if (!us || current == null || current !in usable) {
            engine.voice = usable.firstOrNull { it.locale.country in US } ?: usable.first()
        }
        return State.READY
    }

    private fun isOffline(v: Voice) =
        !v.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()

    /** [auto]: kullanıcı düğmeye basmadan, uygulamanın kendiliğinden çaldığı ses. */
    fun speak(text: String, auto: Boolean = false) {
        if (closed) return
        val r = Request(clean(text), auto)
        request = r
        when (state) {
            State.STARTING -> Unit                                   // motor hazır olunca çalınır
            State.READY -> play(r)
            // Kullanıcı bu arada ses verisini kurmuş olabilir: yeniden dene.
            State.NO_VOICE -> { broken.clear(); state = selectVoice(); play(r) }
            State.NO_ENGINE -> { r.restarted = true; start() }
        }
    }

    private fun play(r: Request) {
        when (state) {
            State.STARTING -> return
            State.NO_ENGINE -> return report(r, SpeechProblem.NO_ENGINE)
            State.NO_VOICE -> return report(r, if (broken.isEmpty()) SpeechProblem.NO_VOICE else SpeechProblem.FAILED)
            State.READY -> Unit
        }
        val id = "yds${++counter}"
        r.id = id
        r.attempts++
        val ok = runCatching {
            tts?.speak(r.text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
        }.getOrDefault(false)
        main.removeCallbacksAndMessages(null)
        // Motor isteği kabul edip hiç başlamayabilir.
        if (ok) main.postDelayed({ failed(id) }, TIMEOUT_MS) else restart(r)
    }

    private fun started(id: String) {
        if (request?.id != id) return
        val r = request ?: return
        main.removeCallbacksAndMessages(null)   // ses başladı; sonradan gelen hata yine failed() ile yakalanır
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) report(r, SpeechProblem.MUTED) else problem = null
    }

    private fun failed(id: String) {
        val r = request?.takeIf { it.id == id } ?: return
        runCatching { tts?.voice?.name }.getOrNull()?.let { broken += it }
        if (r.attempts < MAX_ATTEMPTS && selectVoice() == State.READY && runCatching { tts?.voice?.name }.getOrNull() !in broken) {
            play(r)
        } else restart(r)
    }

    private fun restart(r: Request) {
        if (r.restarted) return report(r, SpeechProblem.FAILED)
        r.restarted = true
        r.attempts = 0
        broken.clear()
        start()
    }

    private fun report(r: Request, p: SpeechProblem) {
        if (request === r) request = null
        main.removeCallbacksAndMessages(null)
        problem = p
        if (r.auto && warned) return
        warned = true
        Toast.makeText(app, p.message, Toast.LENGTH_LONG).show()
    }

    /** Sorunun giderileceği yeri açar: ses düzeyi çubuğu ya da telefonun metin okuma ayarları. */
    fun openSettings(context: Context) {
        if (problem == SpeechProblem.MUTED) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            return
        }
        for (action in listOf("com.android.settings.TTS_SETTINGS", Settings.ACTION_SETTINGS)) {
            if (runCatching { context.startActivity(Intent(action)) }.isSuccess) return
        }
    }

    fun shutdown() {
        closed = true
        main.removeCallbacksAndMessages(null)
        tts?.shutdown()
        tts = null
        request = null
    }

    companion object {
        private const val TIMEOUT_MS = 6_000L
        private const val MAX_ATTEMPTS = 3
        // Bazı motorlar (ör. Samsung) üç harfli kod kullanır.
        private val ENGLISH = setOf("en", "eng")
        private val US = setOf("US", "USA")
        /** Sözlük kısaltmalarını okunur hâle getirir. */
        fun clean(text: String): String = text
            .replace("sth.", "something")
            .replace(Regex("\\s*\\([^)]*\\)"), "")
            .replace("/", " or ")
            .replace("…", " ")
            .trim()
    }
}

val LocalSpeaker = staticCompositionLocalOf<Speaker?> { null }

@Composable
fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}

@Composable
fun SpeakButton(text: String, description: String, modifier: Modifier = Modifier) {
    val speaker = LocalSpeaker.current
    IconButton(onClick = { speaker?.speak(text) }, modifier = modifier) {
        Icon(
            painterResource(R.drawable.ic_volume), contentDescription = description,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
