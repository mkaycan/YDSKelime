package com.ydskelime.app.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

const val MOTION_MS = 300

/** Cihazda animasyonlar kapalıysa ("Animasyonları kaldır") false; o zaman hiçbir geçiş oynatılmaz. */
val LocalAnimationsOn = staticCompositionLocalOf { true }

fun animationsOn(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

/** Ayar, uygulama arka plandayken değişebilir; her öne gelişte yeniden okunur. */
@Composable
internal fun rememberAnimationsOn(): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(animationsOn(context)) }
    LifecycleResumeEffect(Unit) {
        on = animationsOn(context)
        onPauseOrDispose { }
    }
    return on
}

@Composable
fun <T> motion(ms: Int = MOTION_MS): FiniteAnimationSpec<T> = if (LocalAnimationsOn.current) tween(ms) else snap()

fun enterScreen(on: Boolean): EnterTransition =
    if (on) fadeIn(tween(MOTION_MS)) + slideInHorizontally(tween(MOTION_MS)) { it / 8 } else EnterTransition.None

fun exitScreen(on: Boolean): ExitTransition = if (on) fadeOut(tween(MOTION_MS / 2)) else ExitTransition.None

fun contentChange(on: Boolean): ContentTransform = enterScreen(on) togetherWith exitScreen(on)
