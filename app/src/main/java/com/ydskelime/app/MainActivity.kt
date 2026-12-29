package com.ydskelime.app

import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.ui.AppNav
import com.ydskelime.app.ui.theme.YdsTheme
import com.ydskelime.app.ui.theme.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Uygulama durdurulunca ya da kesin alarm izni kaldırılınca Android alarmları siler; her açılışta yeniden kurulur. */
    override fun onStart() {
        super.onStart()
        val app = application as YdsApp
        lifecycleScope.launch { app.reminders.sync() }
        app.cloudSync.triggerBackgroundSync()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC   // ses tuşları zil değil, kelime sesini ayarlasın
        val app = application as YdsApp
        setContent {
            // Kayıtlı tema okunana kadar (birkaç ms) bir şey çizilmez; böylece yanlış tema yanıp sönmez.
            val mode: ThemeMode? by app.settings.theme.collectAsState(null, Dispatchers.Main.immediate)
            mode?.let { m ->
                val dark = isDark(m)
                // Durum çubuğu simgeleri sistemin değil uygulamanın temasına uysun.
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                YdsTheme(m) { AppNav(app.repository, app.settings, app.cloudSync) }
            }
        }
    }
}