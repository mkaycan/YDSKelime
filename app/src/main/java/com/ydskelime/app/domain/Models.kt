package com.ydskelime.app.domain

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
)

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
    USER_STUDY;

    val isStudy: Boolean get() = this == STUDY || this == USER_STUDY
}
