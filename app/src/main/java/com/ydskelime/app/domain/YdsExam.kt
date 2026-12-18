package com.ydskelime.app.domain

import kotlin.random.Random

/** YDS formatındaki 5 şıklı deneme sınavı soru bölümleri. */
enum class YdsSection(val label: String, val shortLabel: String) {
    CLOZE("Cümlede Boşluk Doldurma", "Boşluk Doldurma"),
    PREP_CONJ("Edat ve Bağlaç", "Edat / Bağlaç"),
    TRANSLATION("Çeviri", "Çeviri"),
    RESTATEMENT("En Yakın Anlamlı Cümle", "Yakın Anlam"),
    PASSAGE("Paragraf Anlama", "Paragraf");

    companion object {
        fun fromName(name: String?): YdsSection =
            entries.firstOrNull { it.name == name } ?: CLOZE
    }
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

/** assets/yds_exam.json dosyasındaki tek bir bağımsız 5 şıklı soru kaydı. */
data class YdsBankItem(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val wordIds: List<Int> = emptyList(),
)

/** assets/yds_exam.json dosyasındaki bağımsız paragraf ve buna bağlı 3+ soru. */
data class YdsPassage(
    val id: String,
    val title: String,
    val text: String,
    val wordIds: List<Int>,
    val questions: List<YdsBankItem>,
)

/**
 * Çevrimdışı bağımsız YDS soru bankası.
 * Tüm 5 bölümdeki cümleler çalışma kartlarındaki / quizlerdeki örnek cümlelerden bağımsızdır.
 */
data class YdsBank(
    val cloze: List<YdsBankItem> = emptyList(),
    val prepConj: List<YdsBankItem> = emptyList(),
    val translation: List<YdsBankItem> = emptyList(),
    val restatement: List<YdsBankItem> = emptyList(),
    val passages: List<YdsPassage> = emptyList(),
) {
    val totalQuestionCount: Int
        get() = cloze.size + prepConj.size + translation.size + restatement.size + passages.sumOf { it.questions.size }

    fun allBankIds(): Set<String> = buildSet {
        cloze.forEach { add(it.id) }
        prepConj.forEach { add(it.id) }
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
 * Bağımsız 5 şıklı (A-E) çevrimdışı YDS deneme sınavı üreticisi.
 *
 * - 5 bölümün tamamını (Boşluk, Edat/Bağlaç, Çeviri, Yakın Anlam, Paragraf) çalışma kartı/quiz
 *   cümlelerinden tamamen bağımsız olan [YdsBank] içinden seçer.
 * - Her yeni denemede önce daha önce hiç sorulmamış (`seenCount == 0`) öğeleri seçer; kendi içinde
 *   kullanıcının çalıştığı kelimelerle (`studiedIds`) örtüşmeye göre öncelik verir.
 * - Görülmemiş bağımsız sorular tükendiğinde veya seçilen boyut için yetersiz kaldığında
 *   [availability] bunu net biçimde bildirir; kullanıcı onaylarsa (`allowRecycle = true`) en az
 *   çözülen ve en eski tarihli sorulardan 5 bölüm dengeli biçimde tamamlanır.
 */
class YdsExamGenerator(
    private val bank: YdsBank,
    private val random: Random = Random.Default,
) {
    fun availability(size: YdsExamSize, usage: Map<String, YdsItemUsage>): YdsAvailability {
        val fCloze = bank.cloze.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPrep = bank.prepConj.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fTrans = bank.translation.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fRest = bank.restatement.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPass = bank.passages.count { (usage[it.id]?.seenCount ?: 0) == 0 }
        val fPassQs = bank.passages.filter { (usage[it.id]?.seenCount ?: 0) == 0 }.sumOf { it.questions.size }
        val totalFresh = fCloze + fPrep + fTrans + fRest + fPassQs
        val enough = fCloze >= size.perSection &&
            fPrep >= size.perSection &&
            fTrans >= size.perSection &&
            fRest >= size.perSection &&
            fPass >= size.passageCount
        return YdsAvailability(
            totalQuestions = bank.totalQuestionCount,
            freshQuestions = totalFresh,
            freshCloze = fCloze,
            freshPrepConj = fPrep,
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
            val picked = selectItems(items, studiedWordIds, usage, count, allowRecycle)
            for ((item, isRecycled) in picked) {
                val q = fromBankItem(item, section, bankGroupId = item.id)
                if (usedQuestionIds.add(q.id)) {
                    out += q
                    if (isRecycled) recycled = true else freshUsed++
                }
            }
        }

        pickFrom(bank.cloze, YdsSection.CLOZE, size.perSection)
        pickFrom(bank.prepConj, YdsSection.PREP_CONJ, size.perSection)
        pickFrom(bank.translation, YdsSection.TRANSLATION, size.perSection)
        pickFrom(bank.restatement, YdsSection.RESTATEMENT, size.perSection)

        val pickedPassages = selectPassages(bank.passages, studiedWordIds, usage, size.passageCount, allowRecycle)
        for ((pg, isRecycled) in pickedPassages) {
            for (item in pg.questions) {
                val q = fromBankItem(
                    item = item,
                    section = YdsSection.PASSAGE,
                    passageTitle = pg.title,
                    passageText = pg.text,
                    bankGroupId = pg.id,
                    fallbackWordId = pg.wordIds.firstOrNull(),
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

    private fun selectItems(
        items: List<YdsBankItem>,
        studiedIds: Set<Int>,
        usage: Map<String, YdsItemUsage>,
        count: Int,
        allowRecycle: Boolean,
    ): List<Pair<YdsBankItem, Boolean>> {
        val fresh = items.filter { (usage[it.id]?.seenCount ?: 0) == 0 }
            .shuffled(random)
            .sortedByDescending { it.wordIds.count { id -> id in studiedIds } }

        val result = ArrayList<Pair<YdsBankItem, Boolean>>(count)
        for (it in fresh) {
            if (result.size >= count) break
            result += it to false
        }
        if (result.size < count && allowRecycle) {
            val recycled = items.filter { (usage[it.id]?.seenCount ?: 0) > 0 }
                .shuffled(random)
                .sortedWith(
                    compareBy<YdsBankItem> { usage[it.id]?.seenCount ?: 0 }
                        .thenBy { usage[it.id]?.lastAskedAt ?: 0L }
                        .thenByDescending { it.wordIds.count { id -> id in studiedIds } },
                )
            for (it in recycled) {
                if (result.size >= count) break
                result += it to true
            }
        }
        return result
    }

    private fun selectPassages(
        passages: List<YdsPassage>,
        studiedIds: Set<Int>,
        usage: Map<String, YdsItemUsage>,
        count: Int,
        allowRecycle: Boolean,
    ): List<Pair<YdsPassage, Boolean>> {
        val fresh = passages.filter { (usage[it.id]?.seenCount ?: 0) == 0 }
            .shuffled(random)
            .sortedByDescending { it.wordIds.count { id -> id in studiedIds } }

        val result = ArrayList<Pair<YdsPassage, Boolean>>(count)
        for (pg in fresh) {
            if (result.size >= count) break
            result += pg to false
        }
        if (result.size < count && allowRecycle) {
            val recycled = passages.filter { (usage[it.id]?.seenCount ?: 0) > 0 }
                .shuffled(random)
                .sortedWith(
                    compareBy<YdsPassage> { usage[it.id]?.seenCount ?: 0 }
                        .thenBy { usage[it.id]?.lastAskedAt ?: 0L }
                        .thenByDescending { it.wordIds.count { id -> id in studiedIds } },
                )
            for (pg in recycled) {
                if (result.size >= count) break
                result += pg to true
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
        fallbackWordId: Int? = null,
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
            wordId = item.wordIds.firstOrNull() ?: fallbackWordId,
            bankGroupId = bankGroupId,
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
