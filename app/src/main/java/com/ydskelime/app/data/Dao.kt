package com.ydskelime.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {
    @Query("SELECT COUNT(*) FROM words")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM words")
    fun countFlow(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(words: List<WordEntity>)

    @Query("SELECT * FROM words")
    suspend fun all(): List<WordEntity>

    @Query("SELECT * FROM words")
    fun allFlow(): Flow<List<WordEntity>>

    /** Hazır havuzun henüz çalışılmamış kelimeleri. */
    @Query("SELECT * FROM words WHERE studied = 0 AND isUser = 0")
    suspend fun openPool(): List<WordEntity>

    /** Belirli sözcük türündeki henüz çalışılmamış hazır kelimeler. */
    @Query("SELECT * FROM words WHERE studied = 0 AND isUser = 0 AND partOfSpeech = :pos")
    suspend fun openByType(pos: String): List<WordEntity>

    @Query("SELECT COUNT(*) FROM words WHERE studied = 0 AND isUser = 0 AND partOfSpeech = :pos")
    suspend fun openCountByType(pos: String): Int

    @Query("SELECT * FROM words WHERE groupIndex = :group ORDER BY position")
    suspend fun group(group: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE groupIndex IN (:groups) ORDER BY groupIndex, position")
    suspend fun groups(groups: List<Int>): List<WordEntity>

    @Query("SELECT * FROM words WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Int>): List<WordEntity>

    @Query("SELECT * FROM words WHERE id = :id")
    fun byIdFlow(id: Int): Flow<WordEntity?>

    @Query("SELECT id FROM words WHERE studied = 1")
    suspend fun studiedIds(): List<Int>

    @Query("SELECT * FROM words WHERE studied = 1")
    suspend fun studiedWords(): List<WordEntity>

    /** Tamamlanmış hazır çalışma grupları (en yeniden eskiye). */
    @Query(
        "SELECT groupIndex, COUNT(*) AS wordCount FROM words " +
            "WHERE isUser = 0 AND studied = 1 AND groupIndex >= 0 " +
            "GROUP BY groupIndex ORDER BY groupIndex DESC"
    )
    fun completedGroupsFlow(): Flow<List<CompletedGroup>>

    @Query("SELECT * FROM words WHERE inReviewList = 1 ORDER BY word COLLATE NOCASE")
    fun reviewListFlow(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE isStuck = 1 ORDER BY word COLLATE NOCASE")
    fun stuckFlow(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE isFavorite = 1 ORDER BY word COLLATE NOCASE")
    fun favoriteFlow(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE isUser = 1 ORDER BY id DESC")
    fun userWordsFlow(): Flow<List<WordEntity>>

    @Query("UPDATE words SET isFavorite = :on WHERE id = :id")
    suspend fun setFavorite(id: Int, on: Boolean)

    @Query("UPDATE words SET isStuck = :on WHERE id = :id")
    suspend fun setStuck(id: Int, on: Boolean)

    @Query("SELECT MAX(id) FROM words WHERE isUser = 1")
    suspend fun maxUserId(): Int?

    @Insert
    suspend fun insert(word: WordEntity)

    @Update
    suspend fun update(word: WordEntity)

    /** Bütün kelimelerin ilerlemesini ve listelerini temizler; kelimelerin kendisi kalır. */
    @Query(
        "UPDATE words SET studied = 0, inReviewList = 0, isFavorite = 0, isStuck = 0, " +
            "timesCorrect = 0, timesWrong = 0, updatedAt = 0, syncDirty = 0"
    )
    suspend fun clearProgress()

    @Query("DELETE FROM words WHERE isUser = 1")
    suspend fun deleteAllUserWords()

    @Query("DELETE FROM words WHERE id = :id AND isUser = 1")
    suspend fun deleteUserWord(id: Int)

    @Query("UPDATE words SET studied = 1 WHERE id IN (:ids)")
    suspend fun markStudied(ids: List<Int>)

    @Query("SELECT id FROM words WHERE inReviewList = 1")
    suspend fun reviewListIds(): List<Int>

    @Query("SELECT COUNT(*) FROM words WHERE studied = 1")
    fun studiedCountFlow(): Flow<Int>

    /** İstatistik ilerleme grafiği için hafif zaman damgası sorgusu (tüm WordEntity satırlarını kopyalamaz). */
    @Query("SELECT updatedAt FROM words WHERE studied = 1 AND updatedAt > 0")
    fun studiedTimestampsFlow(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM words WHERE studied = 1 AND inReviewList = 0")
    fun learnedCountFlow(): Flow<Int>

    @Query("UPDATE words SET studied = 1, groupIndex = :group WHERE id IN (:ids)")
    suspend fun markStudiedAs(group: Int, ids: List<Int>)

    /** Kullanıcı çalışmasında öğrenilen havuz kelimelerini sıradaki gruplardan çıkarır. */
    @Query("UPDATE words SET groupIndex = -1 WHERE isUser = 0 AND groupIndex >= :nextGroup AND id IN (:ids)")
    suspend fun leaveGroups(nextGroup: Int, ids: List<Int>)

    @Query("UPDATE words SET inReviewList = 0")
    suspend fun clearReviewList()

    @Query("UPDATE words SET inReviewList = 0 WHERE id IN (:ids)")
    suspend fun unmarkInReviewList(ids: List<Int>)

    @Query("UPDATE words SET inReviewList = 1 WHERE id IN (:ids)")
    suspend fun markInReviewList(ids: List<Int>)

    @Query("UPDATE words SET timesCorrect = timesCorrect + :delta WHERE id = :id")
    suspend fun addCorrect(id: Int, delta: Int)

    @Query("UPDATE words SET timesWrong = timesWrong + :delta WHERE id = :id")
    suspend fun addWrong(id: Int, delta: Int)

    @Query("UPDATE words SET timesCorrect = timesCorrect + 1 WHERE id = :id")
    suspend fun incCorrect(id: Int)

    @Query("UPDATE words SET timesWrong = timesWrong + 1 WHERE id = :id")
    suspend fun incWrong(id: Int)

    /** Senkronizasyon: etkileşim görmüş veya dirty işaretli kelimeler. */
    @Query(
        "SELECT * FROM words WHERE studied = 1 OR inReviewList = 1 OR isFavorite = 1 " +
            "OR isStuck = 1 OR timesCorrect > 0 OR timesWrong > 0 OR syncDirty = 1"
    )
    suspend fun syncCandidates(): List<WordEntity>

    @Query("UPDATE words SET updatedAt = :now, syncDirty = 1 WHERE id IN (:ids)")
    suspend fun touchForSync(ids: List<Int>, now: Long)

    @Query("UPDATE words SET syncDirty = 0 WHERE id IN (:ids)")
    suspend fun clearSyncDirty(ids: List<Int>)
}

@Dao
interface StateDao {
    @Query("SELECT * FROM app_state WHERE id = 1")
    suspend fun get(): AppStateEntity?

    @Query("SELECT * FROM app_state WHERE id = 1")
    fun flow(): Flow<AppStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(state: AppStateEntity)

    @Update
    suspend fun update(state: AppStateEntity)
}

@Dao
interface UserStudyDao {
    @Insert
    suspend fun insert(study: UserStudyEntity): Long

    @Insert
    suspend fun insertWords(words: List<UserStudyWordEntity>)

    @Query(
        "SELECT s.id, s.name, s.createdAt, COUNT(w.wordId) AS total, " +
            "COALESCE(SUM(w.done), 0) AS done FROM user_studies s " +
            "LEFT JOIN user_study_words w ON w.studyId = s.id GROUP BY s.id ORDER BY s.id DESC"
    )
    fun summaries(): Flow<List<UserStudySummary>>

    @Query(
        "SELECT words.* FROM words JOIN user_study_words u ON u.wordId = words.id " +
            "WHERE u.studyId = :studyId AND u.done = 0 ORDER BY u.position LIMIT :limit"
    )
    suspend fun nextWords(studyId: Long, limit: Int): List<WordEntity>

    /** Kullanıcı çalışmasındaki tamamlanmış kelimeler (tekrar sınavı için). */
    @Query(
        "SELECT words.* FROM words JOIN user_study_words u ON u.wordId = words.id " +
            "WHERE u.studyId = :studyId AND u.done = 1 ORDER BY u.position"
    )
    suspend fun doneWords(studyId: Long): List<WordEntity>

    @Query("SELECT COUNT(*) FROM user_study_words WHERE studyId = :studyId AND done = 0")
    suspend fun openCount(studyId: Long): Int

    @Query("UPDATE user_study_words SET done = 1 WHERE studyId = :studyId AND wordId IN (:ids)")
    suspend fun markDone(studyId: Long, ids: List<Int>)

    @Query("DELETE FROM user_study_words WHERE wordId = :wordId")
    suspend fun removeWord(wordId: Int)

    @Query("DELETE FROM user_study_words WHERE studyId = :studyId")
    suspend fun removeWordsOf(studyId: Long)

    @Query("UPDATE user_study_words SET done = 0")
    suspend fun clearDone()

    @Query("DELETE FROM user_study_words")
    suspend fun deleteAllWords()

    @Query("DELETE FROM user_studies")
    suspend fun deleteAll()

    @Query("SELECT * FROM user_studies ORDER BY id ASC")
    suspend fun allStudies(): List<UserStudyEntity>

    @Query("SELECT * FROM user_study_words ORDER BY studyId, position")
    suspend fun allStudyWords(): List<UserStudyWordEntity>

    @Query("DELETE FROM user_studies WHERE id = :studyId")
    suspend fun delete(studyId: Long)

    @Query("UPDATE user_studies SET name = :name WHERE id = :studyId")
    suspend fun rename(studyId: Long, name: String)

    @Query("SELECT wordId FROM user_study_words WHERE studyId = :studyId")
    suspend fun wordIdsOf(studyId: Long): List<Int>

    @Query("SELECT DISTINCT wordId FROM user_study_words")
    fun allWordIdsFlow(): Flow<List<Int>>

    @Query("SELECT MAX(position) FROM user_study_words WHERE studyId = :studyId")
    suspend fun maxPosition(studyId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWord(word: UserStudyWordEntity)
}

@Dao
interface ResultDao {
    @Insert
    suspend fun insert(r: QuizResultEntity)

    @Query("DELETE FROM quiz_results")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM quiz_results")
    fun countFlow(): Flow<Int>

    @Query("SELECT * FROM quiz_results ORDER BY finishedAt DESC, id DESC LIMIT 200")
    suspend fun all(): List<QuizResultEntity>

    @Query("SELECT * FROM quiz_results ORDER BY finishedAt DESC, id DESC LIMIT 300")
    fun allFlow(): Flow<List<QuizResultEntity>>

    @Query("SELECT * FROM quiz_results WHERE clientId = :clientId LIMIT 1")
    suspend fun byClientId(clientId: String): QuizResultEntity?

    @Query("UPDATE quiz_results SET syncDirty = 0")
    suspend fun clearAllSyncDirty()
}

@Dao
interface YdsExamDao {
    @Insert
    suspend fun insertExam(exam: YdsExamEntity): Long

    @Insert
    suspend fun insertQuestions(questions: List<YdsExamQuestionEntity>)

    @Query("SELECT * FROM yds_exams ORDER BY createdAt DESC, id DESC")
    fun examsFlow(): Flow<List<YdsExamEntity>>

    @Query("SELECT * FROM yds_exams ORDER BY createdAt DESC, id DESC")
    suspend fun allExams(): List<YdsExamEntity>

    @Query("SELECT * FROM yds_exams WHERE clientId = :clientId LIMIT 1")
    suspend fun examByClientId(clientId: String): YdsExamEntity?

    @Query("UPDATE yds_exams SET syncDirty = 0")
    suspend fun clearAllSyncDirty()

    @Query("SELECT * FROM yds_exams WHERE id = :examId")
    suspend fun examById(examId: Long): YdsExamEntity?

    @Query("SELECT * FROM yds_exam_questions WHERE examId = :examId ORDER BY position")
    suspend fun questionsOf(examId: Long): List<YdsExamQuestionEntity>

    /** Paragraf soruları aynı sınavda 3 satır olduğu için DISTINCT examId ile sınav bazlı görülme sayılır. */
    @Query(
        "SELECT bankGroupId, COUNT(DISTINCT examId) AS seenCount, MAX(askedAt) AS lastAskedAt " +
            "FROM yds_exam_questions GROUP BY bankGroupId"
    )
    suspend fun usageStats(): List<YdsUsageRow>

    @Query(
        "SELECT bankGroupId, COUNT(DISTINCT examId) AS seenCount, MAX(askedAt) AS lastAskedAt " +
            "FROM yds_exam_questions GROUP BY bankGroupId"
    )
    fun usageStatsFlow(): Flow<List<YdsUsageRow>>

    @Query("DELETE FROM yds_exam_questions")
    suspend fun deleteAllQuestions()

    @Query("DELETE FROM yds_exams")
    suspend fun deleteAllExams()
}

@Dao
interface GrammarProgressDao {
    @Query("SELECT * FROM grammar_progress")
    fun allFlow(): Flow<List<GrammarProgressEntity>>

    @Query("SELECT * FROM grammar_progress")
    suspend fun all(): List<GrammarProgressEntity>

    @Query("SELECT * FROM grammar_progress WHERE topicId = :topicId")
    suspend fun byId(topicId: String): GrammarProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: GrammarProgressEntity)

    @Query("DELETE FROM grammar_progress")
    suspend fun deleteAll()

    @Query("UPDATE grammar_progress SET syncDirty = 0")
    suspend fun clearAllSyncDirty()
}

@Dao
interface GrammarQuizResultDao {
    @Insert
    suspend fun insert(result: GrammarQuizResultEntity): Long

    @Query("SELECT * FROM grammar_quiz_results ORDER BY finishedAt DESC, id DESC")
    fun allFlow(): Flow<List<GrammarQuizResultEntity>>

    @Query("SELECT * FROM grammar_quiz_results ORDER BY finishedAt DESC, id DESC")
    suspend fun all(): List<GrammarQuizResultEntity>

    @Query("SELECT * FROM grammar_quiz_results WHERE clientId = :clientId LIMIT 1")
    suspend fun byClientId(clientId: String): GrammarQuizResultEntity?

    @Query("UPDATE grammar_quiz_results SET syncDirty = 0")
    suspend fun clearAllSyncDirty()

    @Query("DELETE FROM grammar_quiz_results")
    suspend fun deleteAll()
}
