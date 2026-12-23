package com.ydskelime.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Menü renklerinin tek kaynağı. Her işlevin açık ve koyu temada bir zemin + yazı rengi vardır;
 * yazı/zemin karşıtlığı en az 4,5:1 olmalıdır (ActionColorsTest bunu denetler).
 * Renk tek başına anlam taşımaz: düğmelerde her zaman ikon ve metin de bulunur.
 */
enum class ActionColor(
    private val light: Color, private val onLight: Color,
    private val dark: Color, private val onDark: Color,
) {
    /** Yeni Çalışma — yeşil */
    NEW_STUDY(Color(0xFF2E7D32), Color.White, Color(0xFF81C784), Color(0xFF00210A)),
    /** Quiz / Sınav — turuncu */
    EXAM(Color(0xFFBF4400), Color.White, Color(0xFFFFB074), Color(0xFF331200)),
    /** Tekrar bölümleri — mavi */
    REVIEW(Color(0xFF1565C0), Color.White, Color(0xFF90CAF9), Color(0xFF00213D)),
    /** Favori — sarı/altın */
    FAVORITE(Color(0xFFFFC107), Color(0xFF2B2000), Color(0xFFFFD54F), Color(0xFF2B2000)),
    /** Takılan Kelimeler — mor */
    STUCK(Color(0xFF7B1FA2), Color.White, Color(0xFFCE93D8), Color(0xFF2A0038)),
    /** Yanlış Cevap Tekrarları — kırmızı */
    WRONG(Color(0xFFC62828), Color.White, Color(0xFFEF9A9A), Color(0xFF3B0006)),
    /** Genel Tekrar — turkuaz */
    GENERAL_REVIEW(Color(0xFF007A87), Color.White, Color(0xFF4DD0E1), Color(0xFF00252A)),
    /** İstatistik — gri */
    STATS(Color(0xFF5F6368), Color.White, Color(0xFFBDC1C6), Color(0xFF1F2124)),
    /** Kelime Ekle — indigo */
    ADD_WORD(Color(0xFF3949AB), Color.White, Color(0xFF9FA8DA), Color(0xFF0B1240)),
    /** Kelime Bul — kahverengi */
    FIND(Color(0xFF6D4C41), Color.White, Color(0xFFD7B99E), Color(0xFF2B1700)),
    /** Türüne Göre Çalış — koyu çam yeşili */
    BY_TYPE(Color(0xFF00695C), Color.White, Color(0xFF80CBC4), Color(0xFF00251A)),
    /** Gramer — koyu bordo / gül */
    GRAMMAR(Color(0xFF880E4F), Color.White, Color(0xFFF48FB1), Color(0xFF3E001D));

    fun container(darkTheme: Boolean): Color = if (darkTheme) dark else light
    fun content(darkTheme: Boolean): Color = if (darkTheme) onDark else onLight

    val container: Color @Composable get() = container(LocalDarkTheme.current)
    val content: Color @Composable get() = content(LocalDarkTheme.current)
}

/** Doğru cevap yeşili; koyu temada okunur kalması için açılır. */
val correctGreen: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFF81C784) else Color(0xFF2E7D32)
