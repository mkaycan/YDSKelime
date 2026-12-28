package com.ydskelime.app.domain

import kotlin.random.Random

/** Çevrimdışı 5 şıklı (A-E) YDS Gramer ana başlık quiz sorusu. */
data class GrammarQuizQuestion(
    val id: String,
    val category: String,
    val grammarTopicId: String,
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
    /** Seçilen ana başlığın sorularını karıştırıp şık sıralarını yeniler. */
    fun generateForCategory(
        allQuestions: List<GrammarQuizQuestion>,
        category: String,
        random: Random = Random.Default,
    ): List<GrammarQuizQuestion> =
        allQuestions
            .filter { it.category == category }
            .shuffled(random)
            .map { q ->
                val indexed = q.options.mapIndexed { idx, txt -> idx to txt }.shuffled(random)
                val newCorrect = indexed.indexOfFirst { it.first == q.correctIndex }
                q.copy(options = indexed.map { it.second }, correctIndex = newCorrect)
            }
}
