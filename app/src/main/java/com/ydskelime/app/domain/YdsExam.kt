package com.ydskelime.app.domain

import kotlin.math.abs
import kotlin.random.Random

/** YDS formatındaki 5 şıklı deneme sınavı soru bölümleri. */
enum class YdsSection(val label: String, val shortLabel: String) {
    CLOZE("Cümlede Boşluk Doldurma", "Boşluk Doldurma"),
    PREP_CONJ("Edat ve Bağlaç", "Edat / Bağlaç"),
    TRANSLATION("Çeviri", "Çeviri"),
    RESTATEMENT("En Yakın Anlamlı Cümle", "Yakın Anlam"),
    PASSAGE("Paragraf Anlama", "Paragraf");
}

/** Deneme sınavı uzunluk seçenekleri. */
enum class YdsExamSize(val label: String, val subtitle: String, val perSection: Int, val passageCount: Int) {
    MINI("Mini Deneme", "15 soru • 5 bölüm", perSection = 3, passageCount = 1),
    MEDIUM("Orta Deneme", "26 soru • 5 bölüm", perSection = 5, passageCount = 2),
    FULL("Tam Deneme", "41 soru • 5 bölüm", perSection = 8, passageCount = 3);

    val approxTotal: Int get() = perSection * 4 + passageCount * 3

    companion object {
        fun fromName(name: String?): YdsExamSize =
            entries.firstOrNull { it.name == name } ?: MINI
    }
}

/** assets/yds_exam.json dosyasındaki tek bir 5 şıklı soru kaydı. */
data class YdsBankItem(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val wordIds: List<Int> = emptyList(),
)

/** assets/yds_exam.json dosyasındaki paragraf ve buna bağlı 3+ soru. */
data class YdsPassage(
    val id: String,
    val title: String,
    val text: String,
    val wordIds: List<Int>,
    val questions: List<YdsBankItem>,
)

/** Çevrimdışı YDS soru bankası. */
data class YdsBank(
    val prepConj: List<YdsBankItem> = emptyList(),
    val restatement: List<YdsBankItem> = emptyList(),
    val passages: List<YdsPassage> = emptyList(),
) {
    fun allBankIds(): Set<String> = buildSet {
        prepConj.forEach { add(it.id) }
        restatement.forEach { add(it.id) }
        passages.forEach { add(it.id) }
    }
}

/** Deneme sınavındaki tek bir 5 şıklı (A-E) soru. */
data class YdsQuestion(
    val id: String,
    val section: YdsSection,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val passageTitle: String? = null,
    val passageText: String? = null,
    val wordId: Int? = null,
    /** Bankadan gelen öğenin kimliği (ardışık denemelerde tekrar önleme için). */
    val bankItemId: String? = null,
) {
    init {
        require(options.size == 5) { "YDS sorusu tam 5 şık içermelidir: $id" }
        require(correctIndex in 0..4) { "Geçersiz doğru şık indeksi: $correctIndex" }
    }
}

/** Kullanıcının bir YDS deneme sorusuna verdiği cevap. */
data class YdsAnswer(
    val question: YdsQuestion,
    val selectedIndex: Int,
) {
    val correct: Boolean get() = selectedIndex == question.correctIndex
}

/**
 * Çevrimdışı 5 şıklı (A-E) YDS deneme sınavı üretici.
 *
 * - Yalnızca kullanıcının çalıştığı kelimeleri temel alır; bankadaki soruları da çalışılan
 *   kelimelerle örtüşmesine göre önceliklendirir.
 * - Çeldirici üretiminde mevcut hızlı [QuizGenerator] motorunu yeniden kullanır; tam havuz
 *   sıralaması yapmaz.
 * - Arka arkaya çözülen denemelerde aynı soru/paragrafın hemen tekrar gelmesini önler.
 */
class YdsExamGenerator(
    private val pool: List<Word>,
    private val bank: YdsBank,
    private val random: Random = Random.Default,
) {
    private val quizGen = QuizGenerator(pool, random)
    private val prepConjPool: List<Word> by lazy {
        pool.filter { it.partOfSpeech == "prep" || it.partOfSpeech == "conj" }
    }
    private val sentencePool: List<Word> by lazy {
        pool.filter { it.exampleEn.isNotBlank() && it.exampleTr.isNotBlank() }
    }

    fun generate(
        studiedWords: List<Word>,
        size: YdsExamSize,
        recentBankIds: Set<String> = emptySet(),
        recentWordIds: Set<Int> = emptySet(),
    ): List<YdsQuestion> {
        val studied = studiedWords.distinctBy { it.id }
        if (studied.size < MIN_STUDIED_WORDS) return emptyList()
        val studiedIds = studied.mapTo(HashSet(studied.size)) { it.id }
        val usedWordIds = HashSet<Int>()
        val usedQuestionIds = HashSet<String>()

        val out = ArrayList<YdsQuestion>(size.approxTotal)
        out += buildCloze(studied, size.perSection, recentWordIds, usedWordIds, usedQuestionIds)
        out += buildPrepConj(studied, studiedIds, size.perSection, recentBankIds, recentWordIds, usedWordIds, usedQuestionIds)
        out += buildTranslation(studied, size.perSection, recentWordIds, usedWordIds, usedQuestionIds)
        out += buildRestatement(studiedIds, size.perSection, recentBankIds, usedQuestionIds)
        out += buildPassages(studiedIds, size.passageCount, recentBankIds, usedQuestionIds)
        return out
    }

    private fun buildCloze(
        studied: List<Word>,
        count: Int,
        recentWordIds: Set<Int>,
        usedWordIds: MutableSet<Int>,
        usedQuestionIds: MutableSet<String>,
    ): List<YdsQuestion> {
        val eligible = studied.filter { WordKeys.rangeOf(it.exampleEn, it.answerForm) != null }
        if (eligible.isEmpty()) return emptyList()
        val nonFunc = eligible.filter { it.partOfSpeech != "prep" && it.partOfSpeech != "conj" }
        val ordered = orderWordsPreferringFresh(nonFunc, recentWordIds) +
            orderWordsPreferringFresh(eligible.filter { it.partOfSpeech == "prep" || it.partOfSpeech == "conj" }, recentWordIds)

        val out = ArrayList<YdsQuestion>(count)
        for (w in ordered) {
            if (out.size >= count) break
            if (!usedWordIds.add(w.id)) continue
            val q = clozeQuestion(w, YdsSection.CLOZE, pool, "cloze_${w.id}") ?: continue
            if (usedQuestionIds.add(q.id)) out += q
        }
        return out
    }

    private fun buildPrepConj(
        studied: List<Word>,
        studiedIds: Set<Int>,
        count: Int,
        recentBankIds: Set<String>,
        recentWordIds: Set<Int>,
        usedWordIds: MutableSet<Int>,
        usedQuestionIds: MutableSet<String>,
    ): List<YdsQuestion> {
        val out = ArrayList<YdsQuestion>(count)
        val studiedPrepConj = studied.filter {
            (it.partOfSpeech == "prep" || it.partOfSpeech == "conj") &&
                WordKeys.rangeOf(it.exampleEn, it.answerForm) != null
        }
        val candidates = if (prepConjPool.size >= 8) prepConjPool else pool
        for (w in orderWordsPreferringFresh(studiedPrepConj, recentWordIds)) {
            if (out.size >= count) break
            if (!usedWordIds.add(w.id)) continue
            val q = clozeQuestion(w, YdsSection.PREP_CONJ, candidates, "pcw_${w.id}") ?: continue
            if (usedQuestionIds.add(q.id)) out += q
        }
        if (out.size < count) {
            val ranked = rankBankItems(bank.prepConj, studiedIds, recentBankIds)
            for (item in ranked) {
                if (out.size >= count) break
                val q = fromBankItem(item, YdsSection.PREP_CONJ, bankItemId = item.id)
                if (usedQuestionIds.add(q.id)) out += q
            }
        }
        return out
    }

    private fun buildTranslation(
        studied: List<Word>,
        count: Int,
        recentWordIds: Set<Int>,
        usedWordIds: MutableSet<Int>,
        usedQuestionIds: MutableSet<String>,
    ): List<YdsQuestion> {
        val eligible = studied.filter { it.exampleEn.isNotBlank() && it.exampleTr.isNotBlank() }
        if (eligible.isEmpty() || sentencePool.size < 5) return emptyList()
        val unused = orderWordsPreferringFresh(eligible.filter { it.id !in usedWordIds }, recentWordIds)
        val reused = orderWordsPreferringFresh(eligible.filter { it.id in usedWordIds }, recentWordIds)
        val ordered = unused + reused

        val out = ArrayList<YdsQuestion>(count)
        for ((idx, w) in ordered.withIndex()) {
            if (out.size >= count) break
            val enToTr = idx % 2 == 0
            val q = translationQuestion(w, enToTr) ?: continue
            if (usedQuestionIds.add(q.id)) {
                usedWordIds += w.id
                out += q
            }
        }
        return out
    }

    private fun buildRestatement(
        studiedIds: Set<Int>,
        count: Int,
        recentBankIds: Set<String>,
        usedQuestionIds: MutableSet<String>,
    ): List<YdsQuestion> {
        val ranked = rankBankItems(bank.restatement, studiedIds, recentBankIds)
        val out = ArrayList<YdsQuestion>(count)
        for (item in ranked) {
            if (out.size >= count) break
            val q = fromBankItem(item, YdsSection.RESTATEMENT, bankItemId = item.id)
            if (usedQuestionIds.add(q.id)) out += q
        }
        return out
    }

    private fun buildPassages(
        studiedIds: Set<Int>,
        passageCount: Int,
        recentBankIds: Set<String>,
        usedQuestionIds: MutableSet<String>,
    ): List<YdsQuestion> {
        val ranked = rankPassages(bank.passages, studiedIds, recentBankIds)
        val out = ArrayList<YdsQuestion>(passageCount * 3)
        var taken = 0
        for (pg in ranked) {
            if (taken >= passageCount) break
            taken++
            for (item in pg.questions) {
                val q = fromBankItem(
                    item = item,
                    section = YdsSection.PASSAGE,
                    passageTitle = pg.title,
                    passageText = pg.text,
                    bankItemId = pg.id,
                )
                if (usedQuestionIds.add(q.id)) out += q
            }
        }
        return out
    }

    private fun clozeQuestion(
        word: Word,
        section: YdsSection,
        distractorCandidates: List<Word>,
        id: String,
    ): YdsQuestion? {
        val answer = word.answerForm
        val distractors = quizGen.pickDistractors(word, QuestionType.FILL_BLANK, count = 4, candidates = distractorCandidates)
        val wrong = distractors.map { QuizGenerator.matchCase(answer, it.word) }
        val distinct = buildFiveOptions(answer, wrong) ?: return null
        val (options, correctIdx) = shuffleOptions(distinct, 0)
        val explanation = buildString {
            append("${word.word}: ${QuizGenerator.shortTurkish(word)}.")
            if (word.usageFunction.isNotBlank() && word.usageReason.isNotBlank()) {
                append(" (${word.usageFunction}) ${word.usageReason}")
            } else if (word.exampleTr.isNotBlank()) {
                append(" Çeviri: ${word.exampleTr}")
            }
        }
        return YdsQuestion(
            id = id,
            section = section,
            prompt = QuizGenerator.blankSentence(word),
            options = options,
            correctIndex = correctIdx,
            explanation = explanation,
            wordId = word.id,
        )
    }

    private fun translationQuestion(word: Word, enToTr: Boolean): YdsQuestion? {
        val prompt = if (enToTr) {
            "Aşağıdaki İngilizce cümleye anlamca en yakın Türkçe çeviri hangisidir?\n\n\"${word.exampleEn}\""
        } else {
            "Aşağıdaki Türkçe cümleye anlamca en yakın İngilizce çeviri hangisidir?\n\n\"${word.exampleTr}\""
        }
        val correct = if (enToTr) word.exampleTr.trim() else word.exampleEn.trim()
        val distractors = pickSentenceDistractors(word, enToTr, count = 4)
        val distinct = buildFiveOptions(correct, distractors) ?: return null
        val (options, correctIdx) = shuffleOptions(distinct, 0)
        val explanation = "Hedef kelime: ${word.word} (${QuizGenerator.shortTurkish(word)}). " +
            "Doğru eşleşme: \"${word.exampleEn}\" ↔ \"${word.exampleTr}\""
        return YdsQuestion(
            id = if (enToTr) "tr_en2tr_${word.id}" else "tr_tr2en_${word.id}",
            section = YdsSection.TRANSLATION,
            prompt = prompt,
            options = options,
            correctIndex = correctIdx,
            explanation = explanation,
            wordId = word.id,
        )
    }

    /**
     * Çeviri sorusu için uzunluk açısından benzer 4 farklı cümle çeldiricisi seçer.
     * Tüm havuzu sıralamak yerine sabit boyutlu (16) en yakın uzunluk taraması yapar.
     */
    private fun pickSentenceDistractors(target: Word, enToTr: Boolean, count: Int): List<String> {
        val targetText = if (enToTr) target.exampleTr.trim() else target.exampleEn.trim()
        val targetLen = targetText.length
        val seen = HashSet<String>(count * 2 + 2).apply { add(targetText.lowercase()) }
        val topK = 16
        val topTexts = arrayOfNulls<String>(topK)
        val topScores = DoubleArray(topK) { Double.NEGATIVE_INFINITY }
        var topSize = 0
        var minIdx = 0
        var minScore = Double.NEGATIVE_INFINITY

        for (i in sentencePool.indices) {
            val c = sentencePool[i]
            if (c.id == target.id) continue
            val text = (if (enToTr) c.exampleTr else c.exampleEn).trim()
            if (text.isBlank()) continue
            val sc = -abs(text.length - targetLen) * 0.5 + random.nextDouble() * 6.0
            if (topSize < topK) {
                topTexts[topSize] = text
                topScores[topSize] = sc
                topSize++
                if (topSize == topK) {
                    minIdx = 0; minScore = topScores[0]
                    for (j in 1 until topK) if (topScores[j] < minScore) { minScore = topScores[j]; minIdx = j }
                }
            } else if (sc > minScore) {
                topTexts[minIdx] = text
                topScores[minIdx] = sc
                minIdx = 0; minScore = topScores[0]
                for (j in 1 until topK) if (topScores[j] < minScore) { minScore = topScores[j]; minIdx = j }
            }
        }
        for (i in topSize - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = topTexts[i]; topTexts[i] = topTexts[j]; topTexts[j] = tmp
        }
        val out = ArrayList<String>(count)
        for (i in 0 until topSize) {
            val t = topTexts[i] ?: continue
            if (seen.add(t.lowercase())) {
                out += t
                if (out.size == count) return out
            }
        }
        for (i in sentencePool.indices) {
            val c = sentencePool[i]
            if (c.id == target.id) continue
            val t = (if (enToTr) c.exampleTr else c.exampleEn).trim()
            if (t.isNotBlank() && seen.add(t.lowercase())) {
                out += t
                if (out.size == count) break
            }
        }
        return out
    }

    private fun fromBankItem(
        item: YdsBankItem,
        section: YdsSection,
        passageTitle: String? = null,
        passageText: String? = null,
        bankItemId: String? = null,
    ): YdsQuestion {
        val (shuffled, newCorrect) = shuffleOptions(item.options, item.correctIndex)
        return YdsQuestion(
            id = item.id,
            section = section,
            prompt = item.prompt,
            options = shuffled,
            correctIndex = newCorrect,
            explanation = item.explanation,
            passageTitle = passageTitle,
            passageText = passageText,
            wordId = item.wordIds.firstOrNull(),
            bankItemId = bankItemId,
        )
    }

    private fun buildFiveOptions(correct: String, distractors: List<String>): List<String>? {
        val out = ArrayList<String>(5)
        val seen = HashSet<String>(6)
        val c = correct.trim()
        if (c.isEmpty()) return null
        seen += c.lowercase()
        out += c
        for (d in distractors) {
            val clean = d.trim()
            if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                out += clean
                if (out.size == 5) break
            }
        }
        return out.takeIf { it.size == 5 }
    }

    private fun shuffleOptions(options: List<String>, correctIndex: Int): Pair<List<String>, Int> {
        val indexed = options.mapIndexed { idx, text -> idx to text }.shuffled(random)
        val newCorrect = indexed.indexOfFirst { it.first == correctIndex }
        return indexed.map { it.second } to newCorrect
    }

    private fun orderWordsPreferringFresh(words: List<Word>, recentWordIds: Set<Int>): List<Word> {
        val (fresh, seen) = words.partition { it.id !in recentWordIds }
        return fresh.shuffled(random) + seen.shuffled(random)
    }

    private fun rankBankItems(
        items: List<YdsBankItem>,
        studiedIds: Set<Int>,
        recentBankIds: Set<String>,
    ): List<YdsBankItem> {
        val (fresh, seen) = items.partition { it.id !in recentBankIds }
        fun List<YdsBankItem>.byOverlap(): List<YdsBankItem> =
            this.shuffled(random).sortedByDescending { it.wordIds.count { id -> id in studiedIds } }
        return fresh.byOverlap() + seen.byOverlap()
    }

    private fun rankPassages(
        passages: List<YdsPassage>,
        studiedIds: Set<Int>,
        recentBankIds: Set<String>,
    ): List<YdsPassage> {
        val (fresh, seen) = passages.partition { it.id !in recentBankIds }
        fun List<YdsPassage>.byOverlap(): List<YdsPassage> =
            this.shuffled(random).sortedByDescending { it.wordIds.count { id -> id in studiedIds } }
        return fresh.byOverlap() + seen.byOverlap()
    }

    companion object {
        /** YDS Deneme Sınavı açılması için gereken en az çalışılmış kelime sayısı. */
        const val MIN_STUDIED_WORDS = 5
        val OPTION_LETTERS = listOf("A", "B", "C", "D", "E")

        /**
         * Ardışık YDS denemelerinde aynı banka sorularının/paragraflarının tekrarını önler.
         * Tüm banka kimlikleri tüketildiğinde yalnızca son denemedekileri tutarak döngüyü sıfırlar.
         */
        fun nextRecentBankIds(
            previous: Set<String>,
            askedIds: Collection<String>,
            allBankIds: Collection<String>,
        ): Set<String> {
            val all = allBankIds.toSet()
            if (all.isEmpty()) return emptySet()
            val asked = askedIds.filterTo(HashSet()) { it in all }
            val merged = (previous intersect all) + asked
            return if (merged.size >= all.size) asked else merged
        }
    }
}
