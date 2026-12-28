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

/**
 * Bilimsel ezberleme ve bilişsel ergonomi ilkelerine dayalı renk sistemi:
 * - Aydınlık mod: retinal yorgunluğu azaltan sıcak kâğıt tonu zemin (#F7F5EF), temiz beyaz kart yüzeyi,
 *   yumuşak antrasit metin (#1E232A), odak indigosu (#364FC7) ve adaçayı/kehribar semantik vurgular.
 * - Karanlık mod: OLED harelenmesini önleyen derin antrasit-arduvaz zemin (#12151B), katmanlı kart yüzeyi (#1C212A),
 *   yumuşak fildişi metin (#E6E9F0) ve düşük kaygılı geri bildirim tonları.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF364FC7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE6FF),
    onPrimaryContainer = Color(0xFF0E1B52),
    secondary = Color(0xFF0F6B66),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EFEA),
    onSecondaryContainer = Color(0xFF002F2D),
    tertiary = Color(0xFF8A4B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5C4),
    onTertiaryContainer = Color(0xFF2E1700),
    error = Color(0xFFB83227),
    onError = Color.White,
    errorContainer = Color(0xFFFCE0DD),
    onErrorContainer = Color(0xFF430D09),
    background = Color(0xFFF7F5EF),
    onBackground = Color(0xFF1E232A),
    surface = Color(0xFFF7F5EF),
    onSurface = Color(0xFF1E232A),
    surfaceVariant = Color(0xFFE9E6DC),
    onSurfaceVariant = Color(0xFF4B535E),
    outline = Color(0xFF777E89),
    outlineVariant = Color(0xFFD2CEC3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1EEE6),
    surfaceContainerHigh = Color(0xFFECE8DF),
    surfaceContainerHighest = Color(0xFFE5E0D5),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA8B8FF),
    onPrimary = Color(0xFF0B1C5C),
    primaryContainer = Color(0xFF23367A),
    onPrimaryContainer = Color(0xFFDFE6FF),
    secondary = Color(0xFF7ED4CE),
    onSecondary = Color(0xFF003633),
    secondaryContainer = Color(0xFF164A47),
    onSecondaryContainer = Color(0xFFD1F4F0),
    tertiary = Color(0xFFFFCA6A),
    onTertiary = Color(0xFF452600),
    tertiaryContainer = Color(0xFF5D3A08),
    onTertiaryContainer = Color(0xFFFFE5C4),
    error = Color(0xFFF2A7A0),
    onError = Color(0xFF57120D),
    errorContainer = Color(0xFF6B221D),
    onErrorContainer = Color(0xFFFCE0DD),
    background = Color(0xFF12151B),
    onBackground = Color(0xFFE6E9F0),
    surface = Color(0xFF12151B),
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = Color(0xFF2A303C),
    onSurfaceVariant = Color(0xFFB4BDCB),
    outline = Color(0xFF8892A2),
    outlineVariant = Color(0xFF3E4654),
    surfaceContainerLowest = Color(0xFF0D1015),
    surfaceContainerLow = Color(0xFF1C212A),
    surfaceContainer = Color(0xFF212732),
    surfaceContainerHigh = Color(0xFF282F3C),
    surfaceContainerHighest = Color(0xFF313947),
)

private val base = Typography()
private val AppTypography = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(lineHeight = 21.sp),
    bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontSize = 13.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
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
