package com.ydskelime.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ydskelime.app.domain.StudyProgress
import com.ydskelime.app.domain.TurkishMeaning
import com.ydskelime.app.domain.Word

@Entity(tableName = "words", indices = [Index("groupIndex"), Index("inReviewList")])
data class WordEntity(
    @PrimaryKey val id: Int,
    val word: String,
    val turkish: String,
    val pronunciation: String,
    val exampleEn: String,
    val exampleTr: String,
    val answerForm: String,
    val imageFile: String?,
    val emoji: String?,
    val needsReview: Boolean,
    // --- kullanıcı ilerlemesi ---
    val groupIndex: Int,
    val position: Int,
    val studied: Boolean = false,
    val inReviewList: Boolean = false,
    val timesCorrect: Int = 0,
    val timesWrong: Int = 0,
    // --- v2 ---
    /** Satır başına "kelime=karşılık". */
    @ColumnInfo(defaultValue = "") val exampleGlosses: String = "",
    @ColumnInfo(defaultValue = "") val grammarNote: String = "",
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isStuck: Boolean = false,
    /** Kullanıcının eklediği kelime: id >= [FIRST_USER_ID], groupIndex = [NO_GROUP]. */
    @ColumnInfo(defaultValue = "0") val isUser: Boolean = false,
    // --- v3 ---
    /** Tahmini YDS sıklık sırası (1 = en sık); kullanıcı kelimelerinde 0. */
    @ColumnInfo(defaultValue = "0") val frequencyRank: Int = 0,
    // --- v4 ---
    /** Sözcük türü kodu (noun, verb, adj, adv, prep, conj, phrasal). */
    @ColumnInfo(defaultValue = "") val partOfSpeech: String = "",
    // --- v5 ---
    /** Edat/bağlaç kullanım durumu (işlev). */
    @ColumnInfo(defaultValue = "") val usageFunction: String = "",
    /** Edat/bağlaç tercih edilme gerekçesi. */
    @ColumnInfo(defaultValue = "") val usageReason: String = "",
    // --- v7 ---
    /** Virgülle ayrılmış İngilizce eş anlamlılar. */
    @ColumnInfo(defaultValue = "") val synonyms: String = "",
    // --- v9 (Bulut senkronizasyonu) ---
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
) {
    fun toDomain() = Word(
        id, word, TurkishMeaning.format(turkish), pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, needsReview,
        grammarNote, exampleGlosses, isFavorite, isStuck, isUser, studied, inReviewList, partOfSpeech,
        usageFunction, usageReason, synonyms,
    )

    companion object {
        const val FIRST_USER_ID = 1_000_000
        const val NO_GROUP = -1
    }
}

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val nextGroup: Int = 0,
    val studiesSinceReview: Int = 0,
    /** Virgülle ayrılmış grup numaraları. */
    val pendingGroups: String = "",
    val completedStudies: Int = 0,
    val totalAnswered: Int = 0,
    val totalCorrect: Int = 0,
    val groupCount: Int = 0,
    // --- v2 ---
    /** Veritabanına işlenmiş words.json sürümü. */
    @ColumnInfo(defaultValue = "1") val contentVersion: Int = 1,
    /** Günlük hızlı tekrarın son tamamlandığı (ya da gerekmediği) gün: yyyy-MM-dd. */
    val lastDailyReview: String? = null,
    /** Zorunlu tekrarı bekleyen kullanıcı kelimeleri, virgülle ayrılmış. */
    @ColumnInfo(defaultValue = "") val pendingUserWords: String = "",
    // --- v8 ---
    /** Son tamamlanan zorunlu YDS deneme eşiği (7, 14, 21, 28...). */
    @ColumnInfo(defaultValue = "0") val lastMandatoryExamMilestone: Int = 0,
    // --- v9 (Bulut senkronizasyonu) ---
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
) {
    fun toProgress() = StudyProgress(
        nextGroup = nextGroup,
        studiesSinceReview = studiesSinceReview,
        pendingGroups = ints(pendingGroups),
        completedStudies = completedStudies,
        groupCount = groupCount,
        pendingUserWords = ints(pendingUserWords),
        lastMandatoryExamMilestone = lastMandatoryExamMilestone,
    )

    private fun ints(csv: String) = csv.split(',').mapNotNull { it.trim().toIntOrNull() }

    fun withProgress(p: StudyProgress) = copy(
        nextGroup = p.nextGroup,
        studiesSinceReview = p.studiesSinceReview,
        pendingGroups = p.pendingGroups.joinToString(","),
        completedStudies = p.completedStudies,
        groupCount = p.groupCount,
        pendingUserWords = p.pendingUserWords.joinToString(","),
        lastMandatoryExamMilestone = p.lastMandatoryExamMilestone,
    )
}

/** Kullanıcının çalışma sayfası. */
@Entity(tableName = "user_studies")
data class UserStudyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "user_study_words", primaryKeys = ["studyId", "wordId"], indices = [Index("wordId")])
data class UserStudyWordEntity(
    val studyId: Long,
    val wordId: Int,
    val position: Int,
    val done: Boolean = false,
)

data class UserStudySummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val total: Int,
    val done: Int,
) {
    val finished: Boolean get() = done >= total
}

/** Tamamlanmış hazır çalışma grubunun özeti ("Sınavlar -> Tekrar Çöz" listesi için). */
data class CompletedGroup(
    val groupIndex: Int,
    val wordCount: Int,
)

@Entity(tableName = "quiz_results")
data class QuizResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val finishedAt: Long,
    val correct: Int,
    val wrong: Int,
    /** Virgülle ayrılmış yanlış kelime kimlikleri. */
    val wrongWordIds: String,
    // --- v9 ---
    @ColumnInfo(defaultValue = "") val clientId: String = "",
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
)

/** Kayıtlı bir YDS deneme sınavının özet kaydı (Room v6). */
@Entity(tableName = "yds_exams", indices = [Index("createdAt")])
data class YdsExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val sizeName: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val scorePercent: Int,
    val sourceExamId: Long? = null,
    // --- v9 ---
    @ColumnInfo(defaultValue = "") val clientId: String = "",
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
)

/** Kayıtlı bir YDS deneme sınavındaki tek soru ve kullanıcının cevabı (Room v6). */
@Entity(
    tableName = "yds_exam_questions",
    primaryKeys = ["examId", "position"],
    indices = [Index("examId"), Index("bankGroupId")],
)
data class YdsExamQuestionEntity(
    val examId: Long,
    val position: Int,
    val itemId: String,
    val bankGroupId: String,
    val section: String,
    val prompt: String,
    val optionsJson: String,
    val correctIndex: Int,
    /** -1: boş bırakıldı, 0..4: kullanıcının işaretlediği şık. */
    val selectedIndex: Int,
    val explanation: String,
    val passageTitle: String?,
    val passageText: String?,
    val wordId: Int?,
    val askedAt: Long,
    // --- v8 ---
    @ColumnInfo(defaultValue = "") val sentenceTr: String = "",
    @ColumnInfo(defaultValue = "") val tips: String = "",
    @ColumnInfo(defaultValue = "") val grammarTopicIdsCsv: String = "",
    @ColumnInfo(defaultValue = "") val wordIdsCsv: String = "",
)

/** Bağımsız banka öğesinin geçmiş denemelerde kaç kez ve en son ne zaman sorulduğu. */
data class YdsUsageRow(
    val bankGroupId: String,
    val seenCount: Int,
    val lastAskedAt: Long,
)

/** Gramer kartlarının çalışma ve tekrar ilerleme kaydı (Room v8). */
@Entity(tableName = "grammar_progress", indices = [Index("category")])
data class GrammarProgressEntity(
    @PrimaryKey val topicId: String,
    val category: String,
    val completed: Boolean = false,
    val completedAt: Long = 0L,
    val reviewCount: Int = 0,
    // --- v9 ---
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
)

/** Gramer ana başlığı 5 şıklı quiz sonuç kaydı (Room v8). */
@Entity(tableName = "grammar_quiz_results", indices = [Index("category")])
data class GrammarQuizResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val finishedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val scorePercent: Int,
    // --- v9 ---
    @ColumnInfo(defaultValue = "") val clientId: String = "",
    @ColumnInfo(defaultValue = "0") val syncDirty: Boolean = false,
)
