package com.ydskelime.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ydskelime.app.data.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF2F5BB7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5FF),
    onPrimaryContainer = Color(0xFF0B1F4B),
    secondary = Color(0xFF00696B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EFEC),
    onSecondaryContainer = Color(0xFF00302F),
    tertiary = Color(0xFF8A5100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3C2),
    onTertiaryContainer = Color(0xFF2D1800),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFBDCD9),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF4F6FC),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFF4F6FC),
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFE3E7F2),
    onSurfaceVariant = Color(0xFF474C5A),
    outline = Color(0xFF747A8A),
    outlineVariant = Color(0xFFCBD0DD),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFECEFF8),
    surfaceContainerHigh = Color(0xFFE8EBF5),
    surfaceContainerHighest = Color(0xFFE3E7F2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF0A2A66),
    primaryContainer = Color(0xFF26437F),
    onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = Color(0xFF7FD4D0),
    onSecondary = Color(0xFF003736),
    secondaryContainer = Color(0xFF1B4947),
    onSecondaryContainer = Color(0xFFD0F3F0),
    tertiary = Color(0xFFFFBA6E),
    onTertiary = Color(0xFF492900),
    tertiaryContainer = Color(0xFF5F3C0B),
    onTertiaryContainer = Color(0xFFFFE3C2),
    error = Color(0xFFF2B0AA),
    onError = Color(0xFF5A1410),
    errorContainer = Color(0xFF6E2621),
    onErrorContainer = Color(0xFFFBDCD9),
    background = Color(0xFF11131A),
    onBackground = Color(0xFFE4E6EF),
    surface = Color(0xFF11131A),
    onSurface = Color(0xFFE4E6EF),
    surfaceVariant = Color(0xFF2C303C),
    onSurfaceVariant = Color(0xFFC2C7D6),
    outline = Color(0xFF8D93A3),
    outlineVariant = Color(0xFF414655),
    surfaceContainerLowest = Color(0xFF0C0E14),
    surfaceContainerLow = Color(0xFF1C1F29),
    surfaceContainer = Color(0xFF20232E),
    surfaceContainerHigh = Color(0xFF272B37),
    surfaceContainerHighest = Color(0xFF2F3340),
)

private val base = Typography()
private val AppTypography = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = base.labelMedium.copy(fontSize = 13.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
)

/** Uygulamada seçili temanın koyu olup olmadığı (sistem ayarından farklı olabilir). */
val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun YdsTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    CompositionLocalProvider(LocalDarkTheme provides dark, LocalAnimationsOn provides rememberAnimationsOn()) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light, typography = AppTypography, shapes = AppShapes, content = content,
        )
    }
}