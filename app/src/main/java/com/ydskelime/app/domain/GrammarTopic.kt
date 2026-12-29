package com.ydskelime.app.domain

import java.util.Locale

/** Gramer kartındaki hızlı kalıp/formül satırı. */
data class GrammarPattern(
    val pattern: String,
    val meaning: String,
)

/** Orta düzey örnek cümledeki yapılandırılmış cümle ögesi rolü. */
enum class SentenceRole(val code: String) {
    SUBJECT("subject"),
    VERB("verb"),
    CONNECTOR("connector"),
    OBJECT("object"),
    COMPLEMENT("complement"),
    PLAIN("plain");

    companion object {
        fun fromCode(code: String): SentenceRole =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: PLAIN
    }
}

/** Orta düzey örnek cümlede altı çizili gösterilen tek bir öge parçası. */
data class SentenceSegment(
    val text: String,
    val role: SentenceRole,
    val label: String,
)

/** Kademeli örnek cümle (Orta Seviye veya YDS Formatı) ve Türkçe karşılığı. */
data class GrammarExample(
    val en: String,
    val tr: String,
    val focus: String = "",
    val segments: List<SentenceSegment> = emptyList(),
)

/** Bağlaç veya edat kartında tek tek tanımlanan öğe. */
data class GrammarEntry(
    val term: String,
    val function: String,
    val structure: String,
    val exampleEn: String,
    val exampleTr: String,
)

/**
 * Çevrimdışı YDS Gramer kartı:
 *  1. Hafızada Kalıcı Özet
 *  2. Hızlı Formüller ve Kalıplar
 *  3. Detaylı Konu Anlatımı ve Önemli Vurgular (+ Bağlaç/Edat kartlarında tekil tanımlar)
 *  4. Orta Seviye Örnek Cümleler
 *  5. YDS Formatında Örnek Cümleler
 *  6. Taktikler ve ÖSYM Tuzakları
 */
data class GrammarTopic(
    val id: String,
    val order: Int,
    val title: String,
    val subtitle: String,
    val category: String,
    val summary: String,
    val keyPatterns: List<GrammarPattern>,
    val explanation: String,
    val keyHighlights: List<String>,
    val entries: List<GrammarEntry>,
    val intermediateExamples: List<GrammarExample>,
    val ydsExamples: List<GrammarExample>,
    val tactics: List<String>,
    val commonTraps: List<String>,
) {
    val totalExamples: Int get() = intermediateExamples.size + ydsExamples.size
}

/**
 * Kelime kartındaki Gramer notunu (ve varsa sözcük türü / kullanım bilgisini)
 * ilgili çevrimdışı [GrammarTopic.id] kartına güvenli biçimde eşler.
 * Eşleşme yoksa `null` döner; uygulama çökmeden genel Gramer listesine yönlenebilir.
 */
object GrammarMatcher {
    private val trLocale = Locale("tr", "TR")
    private val movementPreps = setOf(
        "across", "through", "via", "beyond", "against", "towards", "toward", "along", "beneath", "under", "into", "without",
    )

    fun matchTopicId(word: Word): String? =
        matchByNote(word.grammarNote) ?: matchByWordType(word)

    fun matchByNote(grammarNote: String): String? {
        val raw = grammarNote.trim()
        if (raw.isEmpty()) return null
        val n = raw.lowercase(trLocale)
        // Birincil (ilk) notu önceliklendir; "Not1. Not2." yapısında ilk yapı cümlenin ana dilbilgisi odağıdır.
        val primary = n.substringBefore(". ").trim()
        return matchText(primary) ?: matchText(n)
    }

    private fun matchText(s: String): String? {
        if (s.isEmpty()) return null
        // 1. Devrik Yapı (Inversion)
        if ("devrik yapı" in s || "inversion" in s) {
            return if ("only " in s || "not until" in s) "inv_only_so_neither" else "inv_negative_adverbs"
        }
        // 2. Koşul Cümleleri & Bağlaçları (Conditionals)
        if ("koşul bağlacı" in s || "koşul geçiş" in s || "'unless'" in s || "'provided that'" in s || "'as long as'" in s) {
            return "cond_alternatives"
        }
        if ("koşul cümle" in s) {
            return when {
                "type 3" in s || "type 2" in s -> "cond_type23"
                "mixed" in s -> "cond_mixed_wish"
                else -> "cond_type01"
            }
        }
        // 3. Bağlaçlar (Conjunctions)
        if ("ikili bağlaç" in s || "paralel karşılaştırma" in s || "'not only" in s || "'both" in s || "'neither" in s || "'either" in s) {
            return "conj_paired"
        }
        if ("zıtlık" in s || "karşıtlık" in s || "'although'" in s || "'even though'" in s || "'despite'" in s ||
            "'in spite of'" in s || "'whereas'" in s || "'however'" in s || "'nevertheless'" in s || "'nonetheless'" in s ||
            "'even if'" in s || "'contrary to'" in s || "'in contrast to'" in s || "'as opposed to'" in s || "'notwithstanding'" in s
        ) {
            return "conj_contrast"
        }
        if ("neden bağlacı" in s || "neden edatı" in s || "neden-sonuç" in s || "sonuç geçiş" in s ||
            "'because of'" in s || "'due to'" in s || "'owing to'" in s || "'thanks to'" in s ||
            "'now that'" in s || "'given that'" in s || "'therefore'" in s || "'thus'" in s || "'hence'" in s
        ) {
            return "conj_cause_effect"
        }
        if ("ekleme" in s || "amaç" in s || "önlem" in s || "'in case" in s || "'so that'" in s || "'in order to'" in s ||
            "'moreover'" in s || "'furthermore'" in s || "'besides'" in s || "'in addition to'" in s || "'as well as'" in s || "'lest'" in s
        ) {
            return "conj_addition_purpose"
        }
        if ("zaman cümleciği" in s || "'as soon as'" in s || "'by the time'" in s || "'until'" in s || "'whenever'" in s) {
            return "conj_time"
        }
        // 4. Kısaltmalar (Reduction)
        if ("kısaltılmış sıfat" in s || "reduced relative" in s) return "red_relative_active_passive"
        if ("ortaç öbeği" in s || "participle clause" in s || "kısaltılmış zaman" in s || "sonuç bildiren ortaç" in s) {
            return "red_adverbial"
        }
        // 5. Sıfat Cümlecikleri (Relative Clauses)
        if ("edatlı sıfat cümleciği" in s || "'whose" in s || "'whom'" in s) return "rel_whose_where_prep"
        if ("of which" in s || "of whom" in s) return "rel_quantifiers_sentential"
        if ("sıfat cümleciği" in s || "relative clause" in s) return "rel_defining_nondefining"
        // 6. İsim Cümlecikleri (Noun Clauses)
        if ("subjunctive" in s || "istek kipi" in s) return "nc_ever_subjunctive"
        if ("'whether'" in s || "soru değil düz cümle" in s) return "nc_whether_if"
        if ("isim cümleciği" in s || "noun clause" in s || "that ...' yapısı" in s || "'it is + sıfat/isim + that'" in s) {
            return "nc_that_fact"
        }
        // 7. Edilgen Yapı (Passive)
        if ("edilgen yapı" in s || "passive" in s) return "passive_basics"
        // 8. Kipler (Modals & Past Modals)
        if ("geçmişe yönelik kip" in s || "modal + have + v3" in s) return "modals_past_deduction"
        if ("'used to + v1'" in s) return "modals_past_regret_habits"
        if ("zorunluluk" in s || "yasak bildirir" in s || "tavsiye/beklenti" in s || "'must" in s || "'should" in s || "have to" in s) {
            return "modals_obligation"
        }
        if ("kip:" in s) return "modals_ability_permission"
        // 9. Gerund & Infinitive
        if ("gerund" in s || "edattan sonra isim-fiil" in s || "yöntem bildiren yapı" in s || "from + ving" in s) {
            return "gi_gerund"
        }
        if ("mastar" in s || "+ to v'" in s || "it is + sıfat/isim + to v" in s || "find/make + it" in s ||
            "süre kalıbı" in s || "'too + sıfat + to v'" in s || "enough" in s || "to v' kalıbı" in s
        ) {
            return "gi_infinitive_meaning"
        }
        // 10. Edatlar (Prepositions)
        if ("edat kalıbı" in s) return "prep_collocations"
        if ("'instead of'" in s || "'regardless of'" in s || "'prior to'" in s) return "prep_time_place"
        // 11. Miktar Belirleyiciler & Özne-Fiil Uyumu (Quantifiers)
        if ("'one of the" in s || "tekil isim + tekil fiil" in s) return "quant_pronouns_agreement"
        if ("miktar sözcüğü" in s) return "quant_countable_uncountable"
        // 12. Zamanlar (Tenses)
        if ("present perfect" in s) return "tenses_present_perfect"
        if ("past perfect" in s) return "tenses_past_perfect"
        if ("present continuous" in s) return "tenses_present_continuous"
        if ("past continuous" in s) return "tenses_past_continuous"
        if ("simple future" in s || "'will + v1'" in s) return "tenses_future"
        if ("simple past" in s) return "tenses_simple_past"
        if ("simple present" in s || "emir cümlesi" in s || "soru cümlesi" in s || "'there " in s) {
            return "tenses_simple_present"
        }
        // 13. Karşılaştırma / üstünlük gibi ek yapılarda cümlede yaygın genel gramer
        if ("karşılaştırma" in s || "en üstünlük" in s) return "quant_countable_uncountable"
        if ("geçiş ifadesi" in s || "'in that'" in s || "'insofar as'" in s || "'rather than'" in s) return "conj_contrast"
        return null
    }

    private fun matchByWordType(word: Word): String? = when (word.wordType) {
        WordType.PREPOSITION -> {
            val w = word.word.trim().lowercase(Locale.US)
            if (w in movementPreps) "prep_movement_relation" else "prep_time_place"
        }
        WordType.CONJUNCTION -> {
            val fn = word.usageFunction.lowercase(trLocale)
            when {
                "zıt" in fn || "karşıt" in fn -> "conj_contrast"
                "sebep" in fn || "neden" in fn || "sonuç" in fn -> "conj_cause_effect"
                "zaman" in fn -> "conj_time"
                "koşul" in fn -> "cond_alternatives"
                "ekleme" in fn || "amaç" in fn || "örnek" in fn -> "conj_addition_purpose"
                else -> "conj_contrast"
            }
        }
        else -> null
    }
}
