package com.ydskelime.app.domain

import kotlin.random.Random

/** Gramer bölüm sınavı soru türleri (kolay paragraf boşluk doldurma + tekil sorular). */
enum class GrammarQuizType(val code: String, val label: String) {
    PARAGRAPH_CLOZE("PARAGRAPH_CLOZE", "Paragraf Boşluk Doldurma"),
    FILL_BLANK("FILL_BLANK", "Boşluk Doldurma"),
    SENTENCE_COMPLETION("SENTENCE_COMPLETION", "Cümle Tamamlama"),
    TRANSLATION("TRANSLATION", "Çeviri");

    companion object {
        fun fromCode(code: String?): GrammarQuizType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: FILL_BLANK
    }
}

/** Çevrimdışı 5 şıklı (A-E) YDS Gramer konu/bölüm sınavı sorusu. */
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
    val passageTitle: String = "",
    val passageText: String = "",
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
    /** Ana başlık karma sınavı soru sayısı. */
    const val SECTION_QUIZ_SIZE = 10

    private val categorySingleQuota = mapOf(
        GrammarQuizType.FILL_BLANK to 2,
        GrammarQuizType.SENTENCE_COMPLETION to 2,
        GrammarQuizType.TRANSLATION to 2,
    )

    private fun shuffleOptions(q: GrammarQuizQuestion, random: Random): GrammarQuizQuestion {
        val indexed = q.options.mapIndexed { idx, txt -> idx to txt }.shuffled(random)
        val newCorrect = indexed.indexOfFirst { it.first == q.correctIndex }
        return q.copy(options = indexed.map { it.second }, correctIndex = newCorrect)
    }

    /**
     * Belirli bir gramer konusu ([topicId]) bitiminde YALNIZCA o konuya ait soruları üretir:
     * 1) O konunun kolay paragraf boşluk doldurma soruları sırayla (1)→(4),
     * 2) O konunun kendi tekil soruları (başka konular karıştırılmaz).
     */
    fun generateForTopic(
        allQuestions: List<GrammarQuizQuestion>,
        topicId: String,
        random: Random = Random.Default,
    ): List<GrammarQuizQuestion> {
        val topicPool = allQuestions.filter { it.grammarTopicId == topicId }
        if (topicPool.isEmpty()) return emptyList()

        val paragraphBlanks = topicPool
            .filter { it.questionType == GrammarQuizType.PARAGRAPH_CLOZE }
            .sortedBy { it.id }
        val singles = topicPool
            .filter { it.questionType != GrammarQuizType.PARAGRAPH_CLOZE }
            .shuffled(random)
            .take((SECTION_QUIZ_SIZE - paragraphBlanks.size).coerceAtLeast(0))

        return (paragraphBlanks + singles).map { shuffleOptions(it, random) }
    }

    /**
     * [preferredTopicId] verilirse YALNIZCA o konuya ait sınavı ([generateForTopic]) döndürür.
     * Ana başlık genel sınavında ise o başlıktan 1 kolay paragraf bloğu (4 boşluk) +
     * 3 tekil türden dengeli 6 soru = 10 soru üretir.
     */
    fun generateForCategory(
        allQuestions: List<GrammarQuizQuestion>,
        category: String,
        random: Random = Random.Default,
        preferredTopicId: String? = null,
    ): List<GrammarQuizQuestion> {
        if (!preferredTopicId.isNullOrBlank()) {
            val topicQs = generateForTopic(allQuestions, preferredTopicId, random)
            if (topicQs.isNotEmpty()) return topicQs
        }

        val catPool = allQuestions.filter { it.category == category }
        if (catPool.isEmpty()) return emptyList()

        val chosen = ArrayList<GrammarQuizQuestion>(SECTION_QUIZ_SIZE)
        val chosenIds = HashSet<String>()

        // 1) Kategori içinden 1 konunun kolay paragraf bloğunu (4 boşluk) sırayla ekle
        val paraByTopic = catPool
            .filter { it.questionType == GrammarQuizType.PARAGRAPH_CLOZE }
            .groupBy { it.grammarTopicId }
        if (paraByTopic.isNotEmpty()) {
            val pickedTopic = paraByTopic.keys.toList().random(random)
            val blanks = paraByTopic.getValue(pickedTopic).sortedBy { it.id }
            for (q in blanks) {
                chosen.add(q)
                chosenIds.add(q.id)
            }
        }

        // 2) Kalan kontenjanı 3 tekil soru türünden dengeli tamamla
        val singlePool = catPool.filter { it.questionType != GrammarQuizType.PARAGRAPH_CLOZE }
        val singlesChosen = ArrayList<GrammarQuizQuestion>()
        if (chosen.isEmpty()) {
            // Eski (paragrafsız) test havuzları için geriye dönük 4+3+3 dengesi
            val legacyQuotas = mapOf(
                GrammarQuizType.FILL_BLANK to 4,
                GrammarQuizType.SENTENCE_COMPLETION to 3,
                GrammarQuizType.TRANSLATION to 3,
            )
            for ((type, quota) in legacyQuotas) {
                val matching = singlePool.filter { it.questionType == type && it.id !in chosenIds }.shuffled(random)
                for (q in matching.take(quota)) {
                    singlesChosen.add(q)
                    chosenIds.add(q.id)
                }
            }
        } else {
            for ((type, quota) in categorySingleQuota) {
                val matching = singlePool.filter { it.questionType == type && it.id !in chosenIds }.shuffled(random)
                for (q in matching.take(quota)) {
                    singlesChosen.add(q)
                    chosenIds.add(q.id)
                }
            }
        }

        val combined = ArrayList<GrammarQuizQuestion>(SECTION_QUIZ_SIZE)
        combined.addAll(chosen)
        combined.addAll(singlesChosen.shuffled(random))

        if (combined.size < SECTION_QUIZ_SIZE) {
            val remaining = singlePool.filter { it.id !in chosenIds }.shuffled(random)
            for (q in remaining.take(SECTION_QUIZ_SIZE - combined.size)) {
                combined.add(q)
                chosenIds.add(q.id)
            }
        }

        return combined.map { shuffleOptions(it, random) }
    }
}
