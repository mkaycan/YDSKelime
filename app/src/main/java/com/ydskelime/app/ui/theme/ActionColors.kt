package com.ydskelime.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Dual Coding ve bilişsel yük ilkelerine göre tasarlanmış menü renk sistemi.
 * Her işlevin açık ve koyu temada yüksek kontrastlı (>= 4,5:1) zemin + yazı çifti vardır;
 * renk tek başına anlam taşımaz, düğmelerde her zaman ikon ve metin de bulunur.
 */
enum class ActionColor(
    private val light: Color, private val onLight: Color,
    private val dark: Color, private val onDark: Color,
) {
    /** Yeni Çalışma — sakin orman yeşili (ilerleme/öğrenme) */
    NEW_STUDY(Color(0xFF1F6E43), Color.White, Color(0xFF7CD49E), Color(0xFF002110)),
    /** Quiz / Sınav — sıcak yanık kehribar (odaklı sınav aksiyonu) */
    EXAM(Color(0xFFB54708), Color.White, Color(0xFFFFB370), Color(0xFF331300)),
    /** Tekrar bölümleri — sakin akademik mavi (bellek pekiştirme) */
    REVIEW(Color(0xFF1D5AA6), Color.White, Color(0xFF93C2FF), Color(0xFF001F3F)),
    /** Favori — sıcak altın sarısı */
    FAVORITE(Color(0xFFF4B924), Color(0xFF291D00), Color(0xFFFFD666), Color(0xFF291D00)),
    /** Takılan Kelimeler — sakin erik moru */
    STUCK(Color(0xFF6E2B8F), Color.White, Color(0xFFD6A4EC), Color(0xFF280036)),
    /** Yanlış Cevap Tekrarları — düşük kaygılı terakota kırmızı */
    WRONG(Color(0xFFB83227), Color.White, Color(0xFFF2A49C), Color(0xFF3B0604)),
    /** Genel Tekrar — derin adaçayı turkuazı */
    GENERAL_REVIEW(Color(0xFF0F6B66), Color.White, Color(0xFF72D6CE), Color(0xFF002624)),
    /** İstatistik — dengeli arduvaz gri */
    STATS(Color(0xFF4F5864), Color.White, Color(0xFFBCC4CE), Color(0xFF1B2027)),
    /** Kelime Ekle — odak indigosu */
    ADD_WORD(Color(0xFF364FC7), Color.White, Color(0xFFA6B5FF), Color(0xFF0C1547)),
    /** Kelime Bul — sıcak ceviz kahvesi */
    FIND(Color(0xFF6B4C3B), Color.White, Color(0xFFD9BCAA), Color(0xFF29170C)),
    /** Türüne Göre Çalış — koyu çam yeşili */
    BY_TYPE(Color(0xFF146152), Color.White, Color(0xFF7CCFC0), Color(0xFF00251E)),
    /** Gramer — akademik bordo */
    GRAMMAR(Color(0xFF871E50), Color.White, Color(0xFFF396BE), Color(0xFF3B001D));

    fun container(darkTheme: Boolean): Color = if (darkTheme) dark else light
    fun content(darkTheme: Boolean): Color = if (darkTheme) onDark else onLight

    val container: Color @Composable get() = container(LocalDarkTheme.current)
    val content: Color @Composable get() = content(LocalDarkTheme.current)
}

/** Doğru cevap yeşili; açık ve koyu temada sakin, yüksek kontrastlı doğa yeşili. */
val correctGreen: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFF7CD49E) else Color(0xFF1F6E43)
