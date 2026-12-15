package com.ydskelime.app.domain

/** Yazma sınavı kuralları. */
object TypingRules {
    /**
     * Kelimenin "öğrenildi" sayılması için kullanılabilecek en fazla ipucu.
     * Bundan fazla ipucu kullanılırsa doğru yazılsa bile kelime "öğrenilmedi" sayılır.
     */
    const val MAX_HINTS_FOR_LEARNED = 1

    data class Outcome(val spelledCorrectly: Boolean, val learned: Boolean)

    fun evaluate(accepted: List<String>, typed: String, hints: Int): Outcome {
        val key = WordKeys.normalize(typed)
        val ok = key.isNotEmpty() && accepted.any { WordKeys.normalize(it) == key }
        return Outcome(ok, ok && hints <= MAX_HINTS_FOR_LEARNED)
    }

    /**
     * Sözlük biçimindeki girdiden yazılması beklenen yazımlar:
     * "turn out (to be)" → turn out / turn out to be, "compete with/against" → compete with / compete against,
     * "set off, out" → set off. İlk öğe ipuçlarında gösterilir.
     */
    fun acceptedAnswers(word: String): List<String> {
        val base = word.replace('\u2019', '\'').replace('\u02BC', '\'').trim()
        val noParen = base.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
        val primary = noParen.substringBefore(',').substringBefore('…').trim()
        val out = LinkedHashSet<String>()
        val slash = Regex("(\\S+)/(\\S+)").find(primary)
        if (slash != null) {
            out += primary.replaceRange(slash.range, slash.groupValues[1])
            out += primary.replaceRange(slash.range, slash.groupValues[2])
        } else {
            out += primary
        }
        if ('(' in base && '/' !in base) out += base.replace("(", "").replace(")", "")
        if ('…' in base) out += base.replace("…", " ")
        out.toList().forEach {
            if ("sth." in it) out += it.replace("sth.", "something")
            else if ('.' in it) out += it.replace(".", "")
        }
        return out.map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { listOf(word) }
    }

    fun letterCount(answer: String): Int = answer.count { it.isLetter() }

    /** Açılmamış harfler "_"; boşluk, tire ve noktalama baştan görünür. Harfler arası boşlukludur. */
    fun mask(answer: String, hints: Int): String {
        var opened = 0
        return answer.map { c ->
            when {
                c == ' ' -> "  "
                !c.isLetter() -> c.toString()
                opened < hints -> { opened++; c.toString() }
                else -> "_"
            }
        }.joinToString(" ")
    }
}
