package com.ydskelime.app.domain

import kotlin.random.Random

/** Gramer bölüm sınavı soru türleri (10 soruluk karma sınavda dengeli 3 tür). */
enum class GrammarQuizType(val code: String, val label: String) {
    FILL_BLANK("FILL_BLANK", "Boşluk Doldurma"),
    SENTENCE_COMPLETION("SENTENCE_COMPLETION", "Cümle Tamamlama"),
    TRANSLATION("TRANSLATION", "Çeviri");

    companion object {
        fun fromCode(code: String?): GrammarQuizType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: FILL_BLANK
    }
}

/** Çevrimdışı 5 şıklı (A-E) YDS Gramer bölüm sınavı sorusu. */
data class GrammarQuizQuestion(
    val id: String,
    val category: String,
    val grammarTopicId: String,
    val questionType: GrammarQuizType = GrammarQuizType.FILL_BLANK,
    val prompt: String,
    val sentenceTr: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val tips: String,
) {
    init {
        require(options.size == 5) { "Gramer quiz sorusu 5 şıklı olmalıdır: $id" }
        require(correctIndex in 0..4) { "Geçersiz doğru şık indeksi: $correctIndex" }
    }
}

data class GrammarQuizAnswer(
    val question: GrammarQuizQuestion,
    val selectedIndex: Int,
) {
    val correct: Boolean get() = selectedIndex == question.correctIndex
}

object GrammarQuizGenerator {
    /** Her gramer bölüm sınavı 10 sorudan oluşur: 4 Boşluk Doldurma + 3 Cümle Tamamlama + 3 Çeviri. */
    const val SECTION_QUIZ_SIZE = 10

    private val targetQuota = mapOf(
        GrammarQuizType.FILL_BLANK to 4,
        GrammarQuizType.SENTENCE_COMPLETION to 3,
        GrammarQuizType.TRANSLATION to 3,
    )

    /**
     * Seçilen ana başlık (ve varsa öncelikli alt konu) için 3 soru türünden dengeli
     * [SECTION_QUIZ_SIZE] (10) soruluk karma sınav üretir ve şık sıralarını karıştırır.
     */
    fun generateForCategory(
        allQuestions: List<GrammarQuizQuestion>,
        category: String,
        random: Random = Random.Default,
        preferredTopicId: String? = null,
    ): List<GrammarQuizQuestion> {
        val catPool = allQuestions.filter { it.category == category }
        if (catPool.isEmpty()) return emptyList()

        val chosen = ArrayList<GrammarQuizQuestion>(SECTION_QUIZ_SIZE)
        val chosenIds = HashSet<String>()

        fun pickByType(type: GrammarQuizType, count: Int) {
            val matching = catPool.filter { it.questionType == type && it.id !in chosenIds }
            val prioritized = if (preferredTopicId != null) {
                matching.filter { it.grammarTopicId == preferredTopicId }.shuffled(random) +
                    matching.filter { it.grammarTopicId != preferredTopicId }.shuffled(random)
            } else {
                matching.shuffled(random)
            }
            for (q in prioritized.take(count)) {
                chosen.add(q)
                chosenIds.add(q.id)
            }
        }

        for ((type, quota) in targetQuota) {
            pickByType(type, quota)
        }

        // Havuz beklenenden azsa kalan soruları kategoriden tamamla (10 soruya ulaşana dek)
        if (chosen.size < SECTION_QUIZ_SIZE) {
            val remaining = catPool.filter { it.id !in chosenIds }.shuffled(random)
            for (q in remaining.take(SECTION_QUIZ_SIZE - chosen.size)) {
                chosen.add(q)
                chosenIds.add(q.id)
            }
        }

        return chosen.shuffled(random).map { q ->
            val indexed = q.options.mapIndexed { idx, txt -> idx to txt }.shuffled(random)
            val newCorrect = indexed.indexOfFirst { it.first == q.correctIndex }
            q.copy(options = indexed.map { it.second }, correctIndex = newCorrect)
        }
    }
}
