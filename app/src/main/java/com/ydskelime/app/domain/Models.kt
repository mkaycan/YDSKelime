package com.ydskelime.app.domain

/**
 * Çoklu Türkçe anlam gösterimi: '1) Erişim, Giriş 2) Yol' veya '1- xxx 2- yyy'
 * biçimindeki numaralandırmaları temiz virgüllü ('Erişim, Giriş, Yol') biçime dönüştürür.
 */
object TurkishMeaning {
    private val numberPrefix = Regex("""(?:^|\s+)\d+\s*[-.)]\s*""")

    fun format(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !numberPrefix.containsMatchIn(trimmed)) return trimmed
        return numberPrefix.split(trimmed)
            .map { it.trim(' ', ',', ';') }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
    }
}

/** Sözcük türü; veri hattındaki part_of_speech kodlarına karşılık gelir. */
enum class WordType(val code: String, val label: String) {
    NOUN("noun", "İsim"),
    VERB("verb", "Fiil"),
    ADJECTIVE("adj", "Sıfat"),
    ADVERB("adv", "Zarf"),
    PREPOSITION("prep", "Edat"),
    CONJUNCTION("conj", "Bağlaç"),
    PHRASAL("phrasal", "Deyim / Kalıp");

    companion object {
        fun fromCode(code: String): WordType? = entries.firstOrNull { it.code == code }
    }
}

/** Uygulama içinde kullanılan, Room'dan bağımsız kelime modeli. */
data class Word(
    val id: Int,
    val word: String,
    val turkish: String,
    val pronunciation: String = "",
    val exampleEn: String = "",
    val exampleTr: String = "",
    val answerForm: String = word,
    val imageFile: String? = null,
    val emoji: String? = null,
    val needsReview: Boolean = false,
    val grammarNote: String = "",
    /** Satır altı çeviri; bkz. [Glosses]. */
    val glosses: String = "",
    val isFavorite: Boolean = false,
    val isStuck: Boolean = false,
    /** Kullanıcının eklediği kelime mi? */
    val isUser: Boolean = false,
    val studied: Boolean = false,
    /** Yanlış Cevap Tekrarları listesinde mi? */
    val inReviewList: Boolean = false,
    /** Sözcük türü kodu (noun, verb, adj, adv, prep, conj, phrasal); kullanıcı kelimelerinde boş olabilir. */
    val partOfSpeech: String = "",
    /** Edat/bağlaç cümle içi kullanım durumu (işlev); yalnızca ilgili kelimelerde doludur. */
    val usageFunction: String = "",
    /** Edat/bağlaç tercih edilme gerekçesi; yalnızca ilgili kelimelerde doludur. */
    val usageReason: String = "",
    /** Virgülle ayrılmış İngilizce eş anlamlılar (boş olabilir). */
    val synonyms: String = "",
) {
    val wordType: WordType? get() = WordType.fromCode(partOfSpeech)
    val synonymList: List<String>
        get() = if (synonyms.isBlank()) emptyList() else synonyms.split(',').mapNotNull { it.trim().takeIf(String::isNotEmpty) }
}

enum class QuestionType {
    /** İngilizce kelime verilir, Türkçe karşılık seçilir. */
    EN_TO_TR,
    /** Türkçe karşılık verilir, İngilizce kelime seçilir. */
    TR_TO_EN,
    /** YDS tarzı boşluk doldurma: cümledeki doğru yazım seçilir. */
    FILL_BLANK,
    /** Türkçe karşılık verilir, İngilizce kelime klavyeyle yazılır. */
    TYPING,
    /** "Dinle ve yaz": kelime seslendirilir, duyulan kelime yazılır; Türkçesi ipucu olarak görünür. */
    LISTENING;

    /** Cevabı klavyeyle yazılan türler; ipucu kuralları ikisinde de aynıdır. */
    val isTyped: Boolean get() = this == TYPING || this == LISTENING

    companion object {
        val TYPED = listOf(TYPING, LISTENING)
        val MULTIPLE_CHOICE = listOf(EN_TO_TR, TR_TO_EN, FILL_BLANK)
        /** Çalışma sonrası 30 soruluk quizde kullanılan 3 soru türü (cümle tamamlama hariç). */
        val STUDY_TYPES = listOf(TR_TO_EN, EN_TO_TR, TYPING)
    }
}

data class Question(
    val wordId: Int,
    val type: QuestionType,
    /** Soru metni (kelime, Türkçe karşılık ya da boşluklu cümle). */
    val prompt: String,
    /** Boşluk doldurma için cümlenin Türkçesi (ipucu değil, cevap sonrası gösterilir). */
    val note: String?,
    val options: List<String>,
    val correctIndex: Int,
    /** Yazma sorusunda kabul edilen yazımlar; ilki ipuçlarında ve cevapta gösterilir. */
    val accepted: List<String> = emptyList(),
)

data class Answer(val wordId: Int, val type: QuestionType, val correct: Boolean)

enum class QuizKind {
    STUDY,
    MANDATORY_REVIEW,
    /** Yanlış Cevap Tekrarları listesi. */
    REVIEW_LIST,
    GENERAL_REVIEW,
    DAILY_REVIEW,
    STUCK_LIST,
    FAVORITE_LIST,
    TYPING_EXAM,
    /** Kullanıcının kendi çalışma sayfası ("Benim Çalışmam"). */
    USER_STUDY,
    /** Sözcük türüne göre çalışma ("Türüne Göre Çalış"). */
    TYPE_STUDY,
    /** Tamamlanan bir çalışma sınavının tekrar çözülmesi (ilerleme ve kilit sayaçlarını değiştirmez). */
    STUDY_RETAKE,
    /** Sınavlar bölümündeki bağımsız Cümle Tamamlama (boşluk doldurma) sınavı. */
    SENTENCE_COMPLETION;

    val isStudy: Boolean get() = this == STUDY || this == USER_STUDY || this == TYPE_STUDY

    /** Uygulama genelinde (oturum üst başlığı + İstatistik son oturumları) birebir aynı Türkçe ad. */
    val displayTitle: String
        get() = when (this) {
            STUDY -> "Yeni Kelime Çalışması"
            MANDATORY_REVIEW -> "Zorunlu Tekrar"
            REVIEW_LIST -> "Yanlış Cevap Tekrarları"
            GENERAL_REVIEW -> "Genel Tekrar"
            DAILY_REVIEW -> "Günlük Hızlı Tekrar"
            STUCK_LIST -> "Takılan Kelimeler"
            FAVORITE_LIST -> "Favoriler"
            TYPING_EXAM -> "Yazma Sınavı"
            USER_STUDY -> "Benim Çalışmam"
            TYPE_STUDY -> "Türüne Göre Çalış"
            STUDY_RETAKE -> "Çalışma Sınavı Tekrarı"
            SENTENCE_COMPLETION -> "Cümle Tamamlama Sınavı"
        }

    companion object {
        private val mockExamCountRe = Regex("""(?:YDS_MOCK_EXAM|YDS_EXAM|MOCK_EXAM)(?:_(\d+))?""", RegexOption.IGNORE_CASE)

        fun displayLabel(rawKind: String, totalQuestions: Int? = null): String {
            val cleaned = rawKind.trim()
            entries.firstOrNull { it.name.equals(cleaned, ignoreCase = true) }?.let { return it.displayTitle }
            val mockMatch = mockExamCountRe.matchEntire(cleaned)
            if (mockMatch != null) {
                val count = mockMatch.groupValues[1].toIntOrNull() ?: totalQuestions?.takeIf { it > 0 }
                return if (count != null && count > 0) "Deneme Sınavı ($count Soruluk)" else "Deneme Sınavı"
            }
            return cleaned
        }
    }
}
