package com.ydskelime.app.domain

/**
 * Örnek cümlenin satır altı çevirisi: cümle sırasıyla (İngilizce parça, kısa Türkçe karşılık) çiftleri.
 * Veritabanında satır başına "parça=karşılık" olarak durur.
 */
object Glosses {
    fun encode(pairs: List<Pair<String, String>>): String =
        pairs.joinToString("\n") { (k, v) -> k.replace('\n', ' ') + "=" + v.replace('\n', ' ') }

    fun decode(text: String): List<Pair<String, String>> =
        text.lineSequence().filter { '=' in it }
            .map { it.substringBefore('=') to it.substringAfter('=') }.toList()
}