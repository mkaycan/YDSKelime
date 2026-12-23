package com.ydskelime.app.domain

import kotlin.random.Random

/** Yazma sınavı ve çalışma quizi yazdırma sorusu kuralları. */
object TypingRules {
    /**
     * Bir yazdırma sorusunda kullanılabilecek en fazla ipucu hakkı (1. ipucu: ilk harf; 2. ve 3. ipucu:
     * açılmamış rastgele birer harf). 3 hak dolduktan sonra yeni ipucu istenirse soru otomatik yanlış sayılır.
     */
    const val MAX_HINTS = 3

    /** Geriye dönük uyumluluk için sabit takma ad. */
    const val MAX_HINTS_FOR_LEARNED = MAX_HINTS

    data class Outcome(
        val spelledCorrectly: Boolean,
        val learned: Boolean,
        val hintExhausted: Boolean = false,
    )

    data class HintStep(
        val hintsUsed: Int,
        val revealedIndices: Set<Int>,
        val exhausted: Boolean,
    )

    fun evaluate(
        accepted: List<String>,
        typed: String,
        hints: Int,
        hintExhausted: Boolean = false,
    ): Outcome {
        if (hintExhausted || hints > MAX_HINTS) {
            return Outcome(spelledCorrectly = false, learned = false, hintExhausted = true)
        }
        val key = WordKeys.normalize(typed)
        val ok = key.isNotEmpty() && accepted.any { WordKeys.normalize(it) == key }
        return Outcome(ok, ok && hints <= MAX_HINTS, hintExhausted = false)
    }

    /**
     * Bir sonraki ipucu adımını hesaplar:
     *  - 1. ipucu: kelimenin ilk harfini açar.
     *  - 2. ve 3. ipucu: henüz açılmamış harflerden rastgele birer harf açar.
     *  - 3 hak dolduğunda (4. istekte veya açılacak başka harf kalmadığında) [HintStep.exhausted] = true döner.
     */
    fun nextHint(
        answer: String,
        currentHints: Int,
        revealedIndices: Set<Int>,
        random: Random = Random.Default,
    ): HintStep {
        if (currentHints >= MAX_HINTS) {
            return HintStep(currentHints, revealedIndices, exhausted = true)
        }
        val letters = letterIndices(answer)
        val remaining = letters.filter { it !in revealedIndices }
        if (remaining.isEmpty()) {
            return HintStep(currentHints, revealedIndices, exhausted = true)
        }
        val pick = if (currentHints == 0) {
            letters.first()
        } else {
            remaining.random(random)
        }
        return HintStep(
            hintsUsed = currentHints + 1,
            revealedIndices = revealedIndices + pick,
            exhausted = false,
        )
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

    fun letterIndices(answer: String): List<Int> = answer.indices.filter { answer[it].isLetter() }

    fun letterCount(answer: String): Int = answer.count { it.isLetter() }

    /** Yalnızca [revealedIndices] konumundaki harfleri açar; boşluk ve noktalama baştan görünür. */
    fun mask(answer: String, revealedIndices: Set<Int>): String =
        answer.indices.map { i ->
            val c = answer[i]
            when {
                c == ' ' -> "  "
                !c.isLetter() -> c.toString()
                i in revealedIndices -> c.toString()
                else -> "_"
            }
        }.joinToString(" ")

    /** Baştan [hints] adet harfi açan yardımcı maske. */
    fun mask(answer: String, hints: Int): String =
        mask(answer, letterIndices(answer).take(hints).toSet())
}
