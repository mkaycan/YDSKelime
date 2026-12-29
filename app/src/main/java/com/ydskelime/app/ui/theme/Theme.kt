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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ydskelime.app.data.ThemeMode

/**
 * Bilimsel ezberleme ve bilişsel ergonomi ilkelerine dayalı ek semantik yüzey renkleri.
 * Tüm ekranlar özel taktik, tuzak ve hedef kelime vurgularını sabit renk yerine bu tek merkezden okur.
 */
@Immutable
data class YdsExtendedColors(
    val tacticBg: Color,
    val tacticBorder: Color,
    val tacticHeader: Color,
    val tacticText: Color,
    val tacticBadgeBg: Color,
    val trapBg: Color,
    val trapBorder: Color,
    val targetWordBg: Color,
    val targetWordBorder: Color,
    val targetWordText: Color,
    val roleSubject: Color,
    val roleVerb: Color,
    val roleConnector: Color,
    val roleObject: Color,
    val roleComplement: Color,
)

private val LightExtended = YdsExtendedColors(
    tacticBg = Color(0xFFFFF6DE),
    tacticBorder = Color(0xFFD98A00),
    tacticHeader = Color(0xFF7A4100),
    tacticText = Color(0xFF3A2200),
    tacticBadgeBg = Color(0xFFFFDF8E),
    trapBg = Color(0xFFFDECEB),
    trapBorder = Color(0xFFD96B62),
    targetWordBg = Color(0xFFDDE6FF),
    targetWordBorder = Color(0xFF2E47A6),
    targetWordText = Color(0xFF102266),
    roleSubject = Color(0xFF2443A8),
    roleVerb = Color(0xFF0E6E63),
    roleConnector = Color(0xFF9C5400),
    roleObject = Color(0xFF6B359C),
    roleComplement = Color(0xFFA63A32),
)

private val DarkExtended = YdsExtendedColors(
    tacticBg = Color(0xFF2A210B),
    tacticBorder = Color(0xFFE8B949),
    tacticHeader = Color(0xFFFFD875),
    tacticText = Color(0xFFFFF3D1),
    tacticBadgeBg = Color(0xFF4A380C),
    trapBg = Color(0xFF32171B),
    trapBorder = Color(0xFFE88D86),
    targetWordBg = Color(0xFF1C2E63),
    targetWordBorder = Color(0xFF9FB4FF),
    targetWordText = Color(0xFFE0E8FF),
    roleSubject = Color(0xFF8FABFF),
    roleVerb = Color(0xFF6DD6C9),
    roleConnector = Color(0xFFF6C262),
    roleObject = Color(0xFFD0A3FF),
    roleComplement = Color(0xFFF59D95),
)

/**
 * Bilimsel ezberleme ve bilişsel ergonomi ilkelerine dayalı renk sistemi:
 * - Aydınlık mod: retinal yorgunluğu azaltan sıcak parşömen/kâğıt zemin (#EFECE2), temiz fildişi kart (#FCFBF7),
 *   belirgin tonlu üst çubuk (#E6E1D3), yumuşak antrasit metin (#1B2028), odak indigosu (#2E47A6),
 *   sakin adaçayı (#11685E) ve sıcak kehribar (#925000).
 * - Karanlık mod: OLED harelenmesini önleyen derin gece arduvazı zemin (#0F141D), katmanlı kart (#1A2230),
 *   tonlu üst çubuk (#151C28), yumuşak fildişi metin (#E6EAF2) ve düşük kaygılı geri bildirim tonları.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF2E47A6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0D1B54),
    secondary = Color(0xFF11685E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2EFEA),
    onSecondaryContainer = Color(0xFF002E29),
    tertiary = Color(0xFF925000),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4BE),
    onTertiaryContainer = Color(0xFF331900),
    error = Color(0xFFB83227),
    onError = Color.White,
    errorContainer = Color(0xFFFCDFD9),
    onErrorContainer = Color(0xFF430D09),
    background = Color(0xFFEFECE2),
    onBackground = Color(0xFF1B2028),
    surface = Color(0xFFEFECE2),
    onSurface = Color(0xFF1B2028),
    surfaceVariant = Color(0xFFE4DFD1),
    onSurfaceVariant = Color(0xFF47505C),
    outline = Color(0xFF747B86),
    outlineVariant = Color(0xFFC9C3B4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFBF7),
    surfaceContainer = Color(0xFFE6E1D3),
    surfaceContainerHigh = Color(0xFFDFD9C9),
    surfaceContainerHighest = Color(0xFFD6CFC0),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9FB4FF),
    onPrimary = Color(0xFF0B1C5C),
    primaryContainer = Color(0xFF1F326E),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFF78D4C9),
    onSecondary = Color(0xFF003530),
    secondaryContainer = Color(0xFF134843),
    onSecondaryContainer = Color(0xFFCFF4EE),
    tertiary = Color(0xFFF6C468),
    onTertiary = Color(0xFF452600),
    tertiaryContainer = Color(0xFF5A3908),
    onTertiaryContainer = Color(0xFFFFE4BE),
    error = Color(0xFFF2A7A0),
    onError = Color(0xFF57120D),
    errorContainer = Color(0xFF6B221D),
    onErrorContainer = Color(0xFFFCDFD9),
    background = Color(0xFF0F141D),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF0F141D),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF252E3D),
    onSurfaceVariant = Color(0xFFB2BCCB),
    outline = Color(0xFF848FA2),
    outlineVariant = Color(0xFF394354),
    surfaceContainerLowest = Color(0xFF0A0E14),
    surfaceContainerLow = Color(0xFF1A2230),
    surfaceContainer = Color(0xFF151C28),
    surfaceContainerHigh = Color(0xFF232D3F),
    surfaceContainerHighest = Color(0xFF2D384D),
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

/** Ek semantik tema renkleri (taktik, tuzak, hedef kelime vurgusu). */
val LocalExtendedColors = staticCompositionLocalOf { LightExtended }

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun YdsTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalExtendedColors provides if (dark) DarkExtended else LightExtended,
        LocalAnimationsOn provides rememberAnimationsOn(),
    ) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
