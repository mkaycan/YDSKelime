package com.ydskelime.app.domain

/** "Kelime Bul" süzgeci. Seçilen koşulların hepsi birden aranır; [studied] null ise fark etmez. */
data class WordFilter(
    val studied: Boolean? = null,
    val favorite: Boolean = false,
    val stuck: Boolean = false,
    /** Yanlış Cevap Tekrarları listesinde olanlar. */
    val wrong: Boolean = false,
) {
    fun accepts(w: Word): Boolean =
        (studied == null || w.studied == studied) && (!favorite || w.isFavorite) &&
            (!stuck || w.isStuck) && (!wrong || w.inReviewList)
}

/** Kelime havuzunda arama. Yazımlar bir kez hazırlanır; her harfte yalnızca karşılaştırma yapılır. */
class WordSearch(words: List<Word>) {
    private class Entry(val word: Word, val english: String, val turkish: String)

    private val entries = words.map { Entry(it, key(it.word), key(it.turkish)) }
        .sortedWith(compareBy({ it.english }, { it.word.id }))

    /** Boş sorgu bütün havuzu alfabetik verir. Aranan metinle başlayan kelimeler önce gelir. */
    fun find(query: String, filter: WordFilter = WordFilter()): List<Word> {
        val q = key(query)
        return entries.filter { (q in it.english || q in it.turkish) && filter.accepts(it.word) }
            .sortedBy {
                when {
                    it.english.startsWith(q) -> 0
                    it.turkish.startsWith(q) -> 1
                    else -> 2
                }
            }
            .map { it.word }
    }

    companion object {
        /**
         * Büyük/küçük harf ve baştaki/sondaki boşluk önemsizdir. İ, I ve ı aynı sayılır: klavye dili ne olursa
         * olsun "IMPROVE" de "KIZGIN" da bulunur.
         */
        fun key(text: String): String =
            WordKeys.normalize(text.replace('İ', 'i').replace('I', 'i').replace('ı', 'i'))
    }
}
