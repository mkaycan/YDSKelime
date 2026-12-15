package com.ydskelime.app.domain

import java.util.Locale

/** Kelime eşleşmesi ve cümle içinde kelime arama. */
object WordKeys {
    private val spaces = Regex("\\s+")

    /** Aynı kelime = küçük harfe çevrilmiş, boşlukları kırpılmış yazım eşleşmesi. */
    fun normalize(word: String): String =
        word.replace('\u2019', '\'').replace('\u02BC', '\'')
            .trim().replace(spaces, " ").lowercase(Locale.ROOT)

    fun same(a: String, b: String): Boolean = normalize(a) == normalize(b)

    /** [word] listede varsa o kaydı döner; düzenlenen kaydın kendisi [exceptId] ile dışarıda bırakılır. */
    fun findDuplicate(word: String, all: List<Word>, exceptId: Int? = null): Word? {
        val key = normalize(word)
        return all.firstOrNull { it.id != exceptId && normalize(it.word) == key }
    }

    /** [form]'un cümledeki yeri; başka bir kelimenin parçası olan eşleşmeler atlanır. */
    fun rangeOf(sentence: String, form: String, ignoreCase: Boolean = false): IntRange? {
        if (form.isBlank()) return null
        var i = sentence.indexOf(form, 0, ignoreCase)
        while (i >= 0) {
            val end = i + form.length
            val okLeft = i == 0 || !sentence[i - 1].isLetter()
            val okRight = end == sentence.length || !sentence[end].isLetter()
            if (okLeft && okRight) return i until end
            i = sentence.indexOf(form, i + 1, ignoreCase)
        }
        return null
    }

    /** Kullanıcı kelimesinin cümledeki yazımı; cümlede geçmiyorsa boş (boşluk doldurma sorulmaz). */
    fun answerFormIn(sentence: String, word: String): String =
        rangeOf(sentence, word.trim(), ignoreCase = true)?.let { sentence.substring(it) } ?: ""
}
