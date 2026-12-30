package com.ydskelime.app.domain

/**
 * Android (Room v9) ve Web (IndexedDB) arasında birebir aynı kurallarla çalışan
 * saf Kotlin senkronizasyon birleştirme (conflict resolution & first-login merge) motoru.
 */
data class SyncWordSnapshot(
    val wordId: Int,
    val groupIndex: Int,
    val position: Int,
    val studied: Boolean,
    val inReviewList: Boolean,
    val isFavorite: Boolean,
    val isStuck: Boolean,
    val timesCorrect: Int,
    val timesWrong: Int,
    val lastReviewedAt: Long?,
    val updatedAt: Long,
)

data class SyncGrammarSnapshot(
    val topicId: String,
    val category: String,
    val completed: Boolean,
    val completedAt: Long,
    val reviewCount: Int,
    val updatedAt: Long,
)

data class SyncUserStateSnapshot(
    val nextGroup: Int,
    val studiesSinceReview: Int,
    val pendingGroups: List<Int>,
    val pendingUserWords: List<Int>,
    val completedStudies: Int,
    val totalAnswered: Int,
    val totalCorrect: Int,
    val lastDailyReview: String?,
    val lastMandatoryExamMilestone: Int,
    val recentExamWords: List<Int>,
    val recentYdsItems: List<String>,
    val theme: String,
    val translationView: String,
    val studySize: Int,
    val dailyGoal: Int,
    val remindersOn: Boolean,
    val reminderTimes: List<String>,
    val updatedAt: Long,
    val resetAt: Long = 0L,
)

object SyncMerger {

    /**
     * Kelime ilerlemesi birleştirme:
     * - studied: mantıksal OR (çalışılan kelime asla kaybolmaz)
     * - timesCorrect / timesWrong: monoton max
     * - inReviewList / isFavorite / isStuck: updatedAt bazlı Last-Write-Wins (LWW)
     */
    fun mergeWord(local: SyncWordSnapshot?, cloud: SyncWordSnapshot?): SyncWordSnapshot {
        require(local != null || cloud != null) { "En az bir kayıt gereklidir" }
        if (local == null) return cloud!!
        if (cloud == null) return local

        val localWins = local.updatedAt >= cloud.updatedAt
        val winner = if (localWins) local else cloud
        val fallback = if (localWins) cloud else local

        val groupIndex = when {
            winner.groupIndex >= 0 -> winner.groupIndex
            fallback.groupIndex >= 0 -> fallback.groupIndex
            else -> -1
        }
        val position = if (winner.groupIndex >= 0) winner.position else fallback.position
        val lastRev = listOfNotNull(local.lastReviewedAt, cloud.lastReviewedAt).maxOrNull()

        return SyncWordSnapshot(
            wordId = local.wordId,
            groupIndex = groupIndex,
            position = position,
            studied = local.studied || cloud.studied,
            inReviewList = winner.inReviewList,
            isFavorite = winner.isFavorite,
            isStuck = winner.isStuck,
            timesCorrect = maxOf(local.timesCorrect, cloud.timesCorrect),
            timesWrong = maxOf(local.timesWrong, cloud.timesWrong),
            lastReviewedAt = lastRev,
            updatedAt = maxOf(local.updatedAt, cloud.updatedAt),
        )
    }

    /**
     * Gramer kartı ilerlemesi birleştirme:
     * - completed: OR
     * - reviewCount: max
     * - completedAt: en erken geçerli tamamlanma zamanı (0 değilse)
     */
    fun mergeGrammar(local: SyncGrammarSnapshot?, cloud: SyncGrammarSnapshot?): SyncGrammarSnapshot {
        require(local != null || cloud != null) { "En az bir gramer kaydı gereklidir" }
        if (local == null) return cloud!!
        if (cloud == null) return local

        val completedAt = when {
            local.completedAt > 0L && cloud.completedAt > 0L -> minOf(local.completedAt, cloud.completedAt)
            local.completedAt > 0L -> local.completedAt
            else -> cloud.completedAt
        }
        return SyncGrammarSnapshot(
            topicId = local.topicId,
            category = local.category.ifBlank { cloud.category },
            completed = local.completed || cloud.completed,
            completedAt = completedAt,
            reviewCount = maxOf(local.reviewCount, cloud.reviewCount),
            updatedAt = maxOf(local.updatedAt, cloud.updatedAt),
        )
    }

    /**
     * Uygulama durumu & kullanıcı tercihleri birleştirme:
     * - Monoton ilerleme sayaçları (completedStudies, nextGroup, totalAnswered, totalCorrect,
     *   lastMandatoryExamMilestone): max(local, cloud)
     * - Değiştirilebilir tercihler (theme, translationView, studySize, reminders, dailyGoal): updatedAt LWW
     */
    fun mergeUserState(local: SyncUserStateSnapshot, cloud: SyncUserStateSnapshot?): SyncUserStateSnapshot {
        if (cloud == null) return local
        val localWins = local.updatedAt >= cloud.updatedAt
        val prefWinner = if (localWins) local else cloud

        val lastDaily = listOfNotNull(local.lastDailyReview, cloud.lastDailyReview).maxOrNull()
        return SyncUserStateSnapshot(
            nextGroup = maxOf(local.nextGroup, cloud.nextGroup),
            studiesSinceReview = prefWinner.studiesSinceReview,
            pendingGroups = (local.pendingGroups + cloud.pendingGroups).distinct().sorted(),
            pendingUserWords = (local.pendingUserWords + cloud.pendingUserWords).distinct(),
            completedStudies = maxOf(local.completedStudies, cloud.completedStudies),
            totalAnswered = maxOf(local.totalAnswered, cloud.totalAnswered),
            totalCorrect = maxOf(local.totalCorrect, cloud.totalCorrect),
            lastDailyReview = lastDaily,
            lastMandatoryExamMilestone = maxOf(local.lastMandatoryExamMilestone, cloud.lastMandatoryExamMilestone),
            recentExamWords = (local.recentExamWords + cloud.recentExamWords).distinct().takeLast(200),
            recentYdsItems = (local.recentYdsItems + cloud.recentYdsItems).distinct().takeLast(200),
            theme = prefWinner.theme,
            translationView = prefWinner.translationView,
            studySize = prefWinner.studySize,
            dailyGoal = prefWinner.dailyGoal,
            remindersOn = prefWinner.remindersOn,
            reminderTimes = prefWinner.reminderTimes,
            updatedAt = maxOf(local.updatedAt, cloud.updatedAt),
            resetAt = maxOf(local.resetAt, cloud.resetAt),
        )
    }

    /** Append-only kayıtları (deneme sınavları, quiz geçmişi) clientId bazlı tekrarsız birleştirir. */
    fun <T> mergeByClientId(
        local: List<T>,
        cloud: List<T>,
        keyOf: (T) -> String,
    ): List<T> {
        val map = LinkedHashMap<String, T>(local.size + cloud.size)
        for (item in local) {
            val k = keyOf(item)
            if (k.isNotBlank()) map[k] = item
        }
        for (item in cloud) {
            val k = keyOf(item)
            if (k.isNotBlank() && !map.containsKey(k)) {
                map[k] = item
            }
        }
        return map.values.toList()
    }
}
