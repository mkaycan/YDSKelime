package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Kelime kartı "Gramer" alanının ilgili çevrimdışı gramer kartına eşlenmesini doğrular. */
class GrammarMatcherTest {

    @Test fun `tum ana gramer kategorileri dogru kart kimligine eslenir`() {
        val cases = listOf(
            "Simple Present (geniş zaman)." to "tenses_simple_present",
            "Present Continuous (şimdiki zaman)." to "tenses_present_continuous",
            "Simple Past (geçmiş zaman)." to "tenses_simple_past",
            "Past Continuous (geçmişte süren eylem)." to "tenses_past_continuous",
            "Present Perfect (yakın geçmiş / şimdiye uzanan etki)." to "tenses_present_perfect",
            "Past Perfect (had + V3)." to "tenses_past_perfect",
            "Simple Future ('will + V1')." to "tenses_future",
            "Kip: 'must' zorunluluk bildirir." to "modals_obligation",
            "Geçmişe yönelik kip (modal + have + V3)." to "modals_past_deduction",
            "Edilgen yapı (passive: be + V3)." to "passive_basics",
            "Zıtlık bağlacı ('although' + tam cümle)." to "conj_contrast",
            "Neden edatı ('due to' + isim)." to "conj_cause_effect",
            "Ekleme bağlacı ('moreover')." to "conj_addition_purpose",
            "Zaman cümleciği ('as soon as')." to "conj_time",
            "İkili bağlaç ('not only ... but also')." to "conj_paired",
            "Edat kalıbı (verb + preposition)." to "prep_collocations",
            "Sıfat cümleciği (relative clause)." to "rel_defining_nondefining",
            "Edatlı sıfat cümleciği ('in which')." to "rel_whose_where_prep",
            "İsim cümleciği (noun clause: that ...)." to "nc_that_fact",
            "Subjunctive (istek kipi)." to "nc_ever_subjunctive",
            "Kısaltılmış sıfat cümleciği (reduced relative)." to "red_relative_active_passive",
            "Ortaç öbeği (participle clause)." to "red_adverbial",
            "Koşul cümlesi (Type 3)." to "cond_type23",
            "Koşul bağlacı ('unless')." to "cond_alternatives",
            "Edattan sonra isim-fiil (gerund)." to "gi_gerund",
            "Mastar ('in order to + V1')." to "gi_infinitive_meaning",
            "'one of the + çoğul isim' yapısı." to "quant_pronouns_agreement",
            "Devrik yapı (inversion: Not only ...)." to "inv_only_so_neither",
            "Devrik yapı (inversion: Rarely ...)." to "inv_negative_adverbs",
        )
        for ((note, expectedId) in cases) {
            assertEquals("Not: $note", expectedId, GrammarMatcher.matchByNote(note))
        }
    }

    @Test fun `not bosken edat ve baglac kelimeleri sozcuk turunden eslenir`() {
        val prepMove = Word(1, "across", "karşıdan karşıya", partOfSpeech = "prep")
        assertEquals("prep_movement_relation", GrammarMatcher.matchTopicId(prepMove))

        val prepTime = Word(2, "during", "süresince", partOfSpeech = "prep")
        assertEquals("prep_time_place", GrammarMatcher.matchTopicId(prepTime))

        val conjCause = Word(3, "because", "çünkü", partOfSpeech = "conj", usageFunction = "sebep-sonuç bağlacı")
        assertEquals("conj_cause_effect", GrammarMatcher.matchTopicId(conjCause))
    }

    @Test fun `eslesmeyen veya bos not cokus olmadan null doner`() {
        val emptyWord = Word(99, "custom", "özel", grammarNote = "")
        assertNull(GrammarMatcher.matchTopicId(emptyWord))

        val unknownNote = Word(100, "custom2", "özel2", grammarNote = "Kullanıcının serbest notu")
        assertNull(GrammarMatcher.matchTopicId(unknownNote))
    }
}
