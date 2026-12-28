package com.ydskelime.app.domain

import kotlin.random.Random

/** YDS formatındaki 5 şıklı deneme sınavı soru bölümleri (6 bölüm). */
enum class YdsSection(val label: String, val shortLabel: String) {
    CLOZE("Cümlede Boşluk Doldurma", "Boşluk Doldurma"),
    PREP_CONJ("Edat ve Bağlaç", "Edat / Bağlaç"),
    CLOZE_TEST("Cloze Test (Paragraf Boşluk)", "Cloze Test"),
    TRANSLATION("Çeviri", "Çeviri"),
    RESTATEMENT("En Yakın Anlamlı Cümle", "Yakın Anlam"),
    PASSAGE("Paragraf Anlama", "Paragraf");

    companion object {
        fun fromName(name: String?): YdsSection =
            entries.firstOrNull { it.name == name } ?: CLOZE
    }
}

/**
 * Deneme sınavı boyutları:
 * - Mini: 20 soru (her 7 çalışmada zorunlu)
 * - Orta: 40 soru (her 14 çalışmada zorunlu)
 * - Tam:  80 soru — Gerçek YDS formatı (her 28 çalışmada zorunlu)
 */
enum class YdsExamSize(
    val label: String,
    val subtitle: String,
    val clozeCount: Int,
    val prepConjCount: Int,
    val clozePassageCount: Int,
    val clozeBlanksPerPassage: Int,
    val translationCount: Int,
    val restatementCount: Int,
    val passageCount: Int,
    val rank: Int,
) {
    MINI(
        label = "Mini Deneme",
        subtitle = "20 soru • 6 bölüm",
        clozeCount = 4,
        prepConjCount = 3,
        clozePassageCount = 1,
        clozeBlanksPerPassage = 3,
        translationCount = 4,
        restatementCount = 3,
        passageCount = 1,
        rank = 1,
    ),
    MEDIUM(
        label = "Orta Deneme",
        subtitle = "40 soru • 6 bölüm",
        clozeCount = 9,
        prepConjCount = 7,
        clozePassageCount = 1,
        clozeBlanksPerPassage = 4,
        translationCount = 8,
        restatementCount = 6,
        passageCount = 2,
        rank = 2,
    ),
    FULL(
        label = "Tam Deneme",
        subtitle = "80 soru • Gerçek sınav",
        clozeCount = 18,
        prepConjCount = 14,
        clozePassageCount = 2,
        clozeBlanksPerPassage = 5,
        translationCount = 14,
        restatementCount = 12,
        passageCount = 4,
        rank = 3,
    );

    val approxTotal: Int
        get() = clozeCount + prepConjCount + (clozePassageCount * clozeBlanksPerPassage) +
            translationCount + restatementCount + (passageCount * 3)

    companion object {
        fun fromName(name: String?): YdsExamSize =
            entries.firstOrNull { it.name == name } ?: MINI
    }
}

/** assets/yds_exam.json dosyasındaki tek bir bağımsız 5 şıklı soru kaydı. */
data class YdsBankItem(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val wordIds: List<Int> = emptyList(),
    val sentenceTr: String = "",
    val tips: String = "",
    val grammarTopicIds: List<String> = emptyList(),
)

/** Cloze Test paragrafı içindeki tek bir numaralı boşluk sorusu. */
data class YdsClozeBlank(
    val blankNumber: Int,
    val answer: String,
    val item: YdsBankItem,
)

/** Cloze Test (paragraf içinde çoklu boşluk doldurma) paragrafı. */
data class YdsClozePassage(
    val id: String,
    val title: String,
    val text: String,
    val textTr: String,
    val wordIds: List<Int>,
    val blanks: List<YdsClozeBlank>,
) {
    /**
     * İlk [activeBlanks] boşluğu `(1) _____` .. `(N) _____` biçiminde numaralı boşluk olarak bırakır;
     * sorulmayan boşluk yer tutucularını özgün yanıt kelimesiyle doldurarak akıcı paragraf üretir.
     */
    fun renderForBlanks(activeBlanks: Int): String {
        val count = activeBlanks.coerceIn(1, blanks.size)
        var rendered = text
        for (b in blanks) {
            val token = "{{${b.blankNumber}}}"
            val replacement = if (b.blankNumber <= count) "(${b.blankNumber}) _____" else b.answer
            rendered = rendered.replace(token, replacement)
        }
        return rendered
    }
}

/** assets/yds_exam.json dosyasındaki bağımsız okuma paragrafı ve buna bağlı 3+ soru. */
data class YdsPassage(
    val id: String,
    val title: String,
    val text: String,
    val textTr: String = "",
    val wordIds: List<Int>,
    val questions: List<YdsBankItem>,
)

/**
 * Çevrimdışı bağımsız YDS soru bankası (6 bölüm, 175 bağımsız soru).
 * Tüm cümleler çalışma kartlarındaki / quizlerdeki örnek cümlelerden tamamen bağımsızdır.
 */
data class YdsBank(
    val cloze: List<YdsBankItem> = emptyList(),
    val prepConj: List<YdsBankItem> = emptyList(),
    val clozePassages: List<YdsClozePassage> = emptyList(),
    val translation: List<YdsBankItem> = emptyList(),
    val restatement: List<YdsBankItem> = emptyList(),
    val passages: List<YdsPassage> = emptyList(),
) {
    val totalQuestionCount: Int
        get() = cloze.size + prepConj.size + clozePassages.sumOf { it.blanks.size } +
            translation.size + restatement.size + passages.sumOf { it.questions.size }

    fun allBankIds(): Set<String> = buildSet {
        cloze.forEach { add(it.id) }
        prepConj.forEach { add(it.id) }
        clozePassages.forEach { add(it.id) }
        translation.forEach { add(it.id) }
        restatement.forEach { add(it.id) }
        passages.forEach { add(it.id) }
    }
}

/** Bir bağımsız banka öğesinin (soru veya paragraf) geçmiş denemelerdeki kullanım istatistiği. */
data class YdsItemUsage(
    val bankGroupId: String,
    val seenCount: Int,
    val lastAskedAt: Long,
)

/** Seçilen deneme boyutu için görülmemiş (yeni) bağımsız soru durumu. */
data class YdsAvailability(
    val totalQuestions: Int,
    val freshQuestions: Int,
    val freshCloze: Int,
    val freshPrepConj: Int,
    val freshClozePassages: Int,
    val freshTranslation: Int,
    val freshRestatement: Int,
    val freshPassages: Int,
    val hasEnoughFresh: Boolean,
    val completelyExhausted: Boolean,
)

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
    /** Bankadaki tekrar takibi anahtarı (paragraf soruları için paragraf kimliği, diğerleri için soru kimliği). */
    val bankGroupId: String = id,
    /** Sorudaki İngilizce cümlenin veya paragrafın tam Türkçe çevirisi. */
    val sentenceTr: String = "",
    /** Çeviri/yakın anlam püf noktaları veya paragraf anahtar ipuçları. */
    val tips: String = "",
    /** Çözümde doğrudan açılabilen ilgili Gramer kartı kimlikleri. */
    val grammarTopicIds: List<String> = emptyList(),
    /** Çözümde doğrudan açılabilen tüm ilgili Kelime kartı kimlikleri. */
    val wordIds: List<Int> = listOfNotNull(wordId),
) {
    init {
        require(options.size == 5) { "YDS sorusu tam 5 şık içermelidir: $id" }
        require(correctIndex in 0..4) { "Geçersiz doğru şık indeksi: $correctIndex" }
    }
}

/** Kullanıcının bir YDS deneme sorusuna verdiği cevap ([BLANK_OPTION] = boş bırakıldı). */
data class YdsAnswer(
    val question: YdsQuestion,
    val selectedIndex: Int,
) {
    val isBlank: Boolean get() = selectedIndex == BLANK_OPTION
    val correct: Boolean get() = !isBlank && selectedIndex == question.correctIndex
    val isWrong: Boolean get() = !isBlank && selectedIndex != question.correctIndex

    companion object {
        const val BLANK_OPTION = -1
    }
}

/** Yeni deneme üretiminin sonucu: sorular ve tekrar döngüsü gerekip gerekmediği. */
data class YdsGeneratedExam(
    val questions: List<YdsQuestion>,
    val usedRecycledItems: Boolean,
    val freshUsedCount: Int,
)

/**
 * Bağımsız 5 şıklı (A-E) çevrimdışı YDS deneme sınavı üreticisi (6 bölüm: 20 / 40 / 80 soru).
 */
class YdsExamGenerator(
    private val bank: YdsBank,
    private val random: Random = Random.Default,
) {
    fun availability(size: YdsExamSize, usage: Map<String, YdsItemUsage>): YdsAvailability {
        val fCloze = bank.cloze.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPrep = bank.prepConj.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fClozeP = bank.clozePassages.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fClozePQs = bank.clozePassages.filter { (usage[it.id]?.seenCount ?: 0) == 0 }.sumOf { it.blanks.size }
        val fTrans = bank.translation.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fRest = bank.restatement.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPass = bank.passages.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPassQs = bank.passages.filter { (usage[it.id]?.seenCount ?: 0) == 0 }.sumOf { it.questions.size }
        val totalFresh = fCloze + fPrep + fClozePQs + fTrans + fRest + fPassQs
        val enough = fCloze >= size.clozeCount &&
            fPrep >= size.prepConjCount &&
            fClozeP >= size.clozePassageCount &&
            fTrans >= size.translationCount &&
            fRest >= size.restatementCount &&
            fPass >= size.passageCount
        return YdsAvailability(
            totalQuestions = bank.totalQuestionCount,
            freshQuestions = totalFresh,
            freshCloze = fCloze,
            freshPrepConj = fPrep,
            freshClozePassages = fClozeP,
            freshTranslation = fTrans,
            freshRestatement = fRest,
            freshPassages = fPass,
            hasEnoughFresh = enough,
            completelyExhausted = totalFresh == 0,
        )
    }

    fun generate(
        studiedWordIds: Set<Int>,
        size: YdsExamSize,
        usage: Map<String, YdsItemUsage> = emptyMap(),
        allowRecycle: Boolean = false,
    ): YdsGeneratedExam {
        if (studiedWordIds.size < MIN_STUDIED_WORDS) {
            return YdsGeneratedExam(emptyList(), usedRecycledItems = false, freshUsedCount = 0)
        }
        val usedQuestionIds = HashSet<String>()
        val out = ArrayList<YdsQuestion>(size.approxTotal)
        var recycled = false
        var freshUsed = 0

        fun pickFrom(items: List<YdsBankItem>, section: YdsSection, count: Int) {
            val picked = selectByUsage(items, studiedWordIds, usage, count, allowRecycle, { it.id }, { it.wordIds })
            for ((item, isRecycled) in picked) {
                val q = fromBankItem(item, section, bankGroupId = item.id)
                if (usedQuestionIds.add(q.id)) {
                    out += q
                    if (isRecycled) recycled = true else freshUsed++
                }
            }
        }

        // 1. Kelime (Cümlede Boşluk Doldurma)
        pickFrom(bank.cloze, YdsSection.CLOZE, size.clozeCount)
        // 2. Edat ve Bağlaç
        pickFrom(bank.prepConj, YdsSection.PREP_CONJ, size.prepConjCount)
        // 3. Cloze Test (Paragraf Boşluk Doldurma — boyuta göre 3 / 4 / 5 boşluk)
        val pickedClozePassages = selectByUsage(
            bank.clozePassages,
            studiedWordIds,
            usage,
            size.clozePassageCount,
            allowRecycle,
            { it.id },
            { it.wordIds },
        )
        for ((cp, isRecycled) in pickedClozePassages) {
            val activeBlanks = size.clozeBlanksPerPassage.coerceIn(1, cp.blanks.size)
            val renderedText = cp.renderForBlanks(activeBlanks)
            for (blank in cp.blanks.take(activeBlanks)) {
                val q = fromBankItem(
                    item = blank.item,
                    section = YdsSection.CLOZE_TEST,
                    passageTitle = cp.title,
                    passageText = renderedText,
                    bankGroupId = cp.id,
                    fallbackWordIds = cp.wordIds,
                    fallbackSentenceTr = cp.textTr,
                )
                if (usedQuestionIds.add(q.id)) {
                    out += q
                    if (isRecycled) recycled = true else freshUsed++
                }
            }
        }
        // 4. Çeviri
        pickFrom(bank.translation, YdsSection.TRANSLATION, size.translationCount)
        // 5. En Yakın Anlamlı Cümle
        pickFrom(bank.restatement, YdsSection.RESTATEMENT, size.restatementCount)
        // 6. Paragraf Anlama
        val pickedPassages = selectByUsage(
            bank.passages,
            studiedWordIds,
            usage,
            size.passageCount,
            allowRecycle,
            { it.id },
            { it.wordIds },
        )
        for ((pg, isRecycled) in pickedPassages) {
            for (item in pg.questions) {
                val q = fromBankItem(
                    item = item,
                    section = YdsSection.PASSAGE,
                    passageTitle = pg.title,
                    passageText = pg.text,
                    bankGroupId = pg.id,
                    fallbackWordIds = pg.wordIds,
                    fallbackSentenceTr = pg.textTr,
                )
                if (usedQuestionIds.add(q.id)) {
                    out += q
                    if (isRecycled) recycled = true else freshUsed++
                }
            }
        }
        return YdsGeneratedExam(out, usedRecycledItems = recycled, freshUsedCount = freshUsed)
    }

    /** Kayıtlı bir sınavın sorularını şık sıralarını tazeleyerek yeniden çözüme hazırlar. */
    fun prepareReplay(savedQuestions: List<YdsQuestion>): List<YdsQuestion> =
        savedQuestions.map { q ->
            val (shuffled, newCorrect) = shuffleOptions(q.options, q.correctIndex)
            q.copy(options = shuffled, correctIndex = newCorrect)
        }

    private fun <T> selectByUsage(
        items: List<T>,
        studiedIds: Set<Int>,
        usage: Map<String, YdsItemUsage>,
        count: Int,
        allowRecycle: Boolean,
        idOf: (T) -> String,
        wordIdsOf: (T) -> List<Int>,
    ): List<Pair<T, Boolean>> {
        val fresh = items.filter { (usage[idOf(it)]?.seenCount ?: 0) == 0 }
            .shuffled(random)
            .sortedByDescending { wordIdsOf(it).count { id -> id in studiedIds } }

        val result = ArrayList<Pair<T, Boolean>>(count)
        for (it in fresh) {
            if (result.size >= count) break
            result += it to false
        }
        if (result.size < count && allowRecycle) {
            val recycled = items.filter { (usage[idOf(it)]?.seenCount ?: 0) > 0 }
                .shuffled(random)
                .sortedWith(
                    compareBy<T> { usage[idOf(it)]?.seenCount ?: 0 }
                        .thenBy { usage[idOf(it)]?.lastAskedAt ?: 0L }
                        .thenByDescending { wordIdsOf(it).count { id -> id in studiedIds } },
                )
            for (it in recycled) {
                if (result.size >= count) break
                result += it to true
            }
        }
        return result
    }

    private fun fromBankItem(
        item: YdsBankItem,
        section: YdsSection,
        passageTitle: String? = null,
        passageText: String? = null,
        bankGroupId: String = item.id,
        fallbackWordIds: List<Int> = emptyList(),
        fallbackSentenceTr: String = "",
    ): YdsQuestion {
        val (shuffled, newCorrect) = shuffleOptions(item.options, item.correctIndex)
        val allWordIds = (item.wordIds + fallbackWordIds).distinct().take(5)
        return YdsQuestion(
            id = item.id,
            section = section,
            prompt = item.prompt,
            options = shuffled,
            correctIndex = newCorrect,
            explanation = item.explanation,
            passageTitle = passageTitle,
            passageText = passageText,
            wordId = item.wordIds.firstOrNull() ?: fallbackWordIds.firstOrNull(),
            bankGroupId = bankGroupId,
            sentenceTr = item.sentenceTr.ifBlank { fallbackSentenceTr },
            tips = item.tips,
            grammarTopicIds = item.grammarTopicIds,
            wordIds = allWordIds,
        )
    }

    private fun shuffleOptions(options: List<String>, correctIndex: Int): Pair<List<String>, Int> {
        val indexed = options.mapIndexed { idx, text -> idx to text }.shuffled(random)
        val newCorrect = indexed.indexOfFirst { it.first == correctIndex }
        return indexed.map { it.second } to newCorrect
    }

    companion object {
        /** YDS Deneme Sınavı açılması için gereken en az çalışılmış kelime sayısı. */
        const val MIN_STUDIED_WORDS = 5
        val OPTION_LETTERS = listOf("A", "B", "C", "D", "E")

        /** YDS puan/yüzde hesaplaması (doğru / toplam). */
        fun scorePercent(correct: Int, total: Int): Int =
            if (total <= 0) 0 else (correct * 100) / total
    }
}
