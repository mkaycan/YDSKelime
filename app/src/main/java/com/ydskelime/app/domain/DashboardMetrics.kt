package com.ydskelime.app.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Hedef sınav seçeneği (geri sayım takvimi için). */
data class TargetExamOption(
    val id: String,
    val label: String,
    val dateIso: String,
)

/** Günlük seri kilometre taşı (YDS Mind özgün rozetleri). */
data class StreakMilestone(
    val days: Int,
    val title: String,
    val reached: Boolean,
)

data class StreakSummary(
    val currentStreak: Int,
    val activeToday: Boolean,
    val nextMilestone: StreakMilestone?,
    val milestones: List<StreakMilestone>,
)

data class DailyTaskItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val done: Boolean,
)

data class DailyTasksSummary(
    val tasks: List<DailyTaskItem>,
    val completedCount: Int,
    val totalCount: Int,
) {
    val progress: Float get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
}

/** İstatistik zaman aralığı filtresi. */
enum class StatsTimeRange(val label: String, val daysBack: Int?) {
    TODAY("Bugün", 0),
    DAYS_7("Son 7 Gün", 7),
    DAYS_30("Son 30 Gün", 30),
    ALL("Tüm Zamanlar", null),
}

data class PeriodStatsSummary(
    val period: StatsTimeRange,
    val totalAnswered: Int,
    val totalCorrect: Int,
    val accuracyPercent: Int,
    val completedSessions: Int,
    val completedGrammar: Int,
    val completedExams: Int,
)

data class ActivityRecord(
    val timestampMs: Long,
    val kind: String,
    val answered: Int,
    val correct: Int,
)

/**
 * YDS Mind v6.0 saf Kotlin pano (dashboard) hesaplayıcısı:
 * - Hedef sınav geri sayımı
 * - Mevcut Room zaman damgalarından günlük çalışma serisi ve rozetler
 * - Günlük 3 hedef görevi
 * - Günün yüksek frekanslı YDS kelimesi (deterministik)
 * - Zaman filtreli istatistik özeti (Bugün / 7 Gün / 30 Gün / Tümü)
 */
object DashboardMetrics {

    val DEFAULT_TARGET_EXAMS: List<TargetExamOption> = listOf(
        TargetExamOption("yokdil_2027_1", "YÖKDİL 2027/1", "2027-02-28"),
        TargetExamOption("yds_2027_1", "YDS 2027/1", "2027-03-28"),
        TargetExamOption("ydt_2027", "YDT 2027", "2027-06-21"),
        TargetExamOption("yokdil_2027_2", "YÖKDİL 2027/2", "2027-07-25"),
        TargetExamOption("yds_2027_2", "YDS 2027/2", "2027-11-21"),
    )

    val DEFAULT_TARGET_EXAM: TargetExamOption = DEFAULT_TARGET_EXAMS[1] // YDS 2027/1
    const val DEFAULT_TARGET_SCORE = 85
    val TARGET_SCORE_OPTIONS = listOf(60, 65, 70, 75, 80, 85, 90, 95)

    private val MILESTONE_DEFS = listOf(
        1 to "İlk Adım",
        3 to "Kararlı",
        7 to "Haftalık",
        14 to "İstikrarlı",
        30 to "YDS Ustası",
    )

    fun findExamOption(id: String?): TargetExamOption =
        DEFAULT_TARGET_EXAMS.firstOrNull { it.id == id } ?: DEFAULT_TARGET_EXAM

    /** [targetDateIso] ile [todayDateIso] arasındaki kalan gün sayısını hesaplar (en az 0). */
    fun daysUntilExam(targetDateIso: String, todayDateIso: String): Int {
        val targetMs = parseIsoDateUtc(targetDateIso) ?: return 0
        val todayMs = parseIsoDateUtc(todayDateIso) ?: return 0
        val diffDays = ((targetMs - todayMs) / 86_400_000L).toInt()
        return diffDays.coerceAtLeast(0)
    }

    /** Tüm çalışma/sınav/gramer zaman damgalarından ardışık gün serisini hesaplar. */
    fun computeStreak(
        activityTimestamps: List<Long>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): StreakSummary {
        val activeDays = activityTimestamps
            .filter { it > 0L }
            .map { dayKey(it, timeZone) }
            .toSet()

        val todayKey = dayKey(nowMillis, timeZone)
        val activeToday = todayKey in activeDays

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Bugün henüz çalışılmadıysa dünden geriye aktif seri kontrol edilir
        if (!activeToday) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        var streak = 0
        while (dayKey(cal.timeInMillis, timeZone) in activeDays) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        val milestones = MILESTONE_DEFS.map { (days, title) ->
            StreakMilestone(days = days, title = title, reached = streak >= days)
        }
        val next = milestones.firstOrNull { !it.reached }

        return StreakSummary(
            currentStreak = streak,
            activeToday = activeToday,
            nextMilestone = next,
            milestones = milestones,
        )
    }

    /** Bugünkü 3 somut günlük görevi gerçek aktivite kayıtlarından hesaplar. */
    fun computeDailyTasks(
        quizActivities: List<ActivityRecord>,
        grammarCompletedTimestamps: List<Long>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DailyTasksSummary {
        val today = dayKey(nowMillis, timeZone)
        val todayQuizzes = quizActivities.filter { it.timestampMs > 0L && dayKey(it.timestampMs, timeZone) == today }
        val wordStudyDone = todayQuizzes.any {
            it.kind.equals("STUDY", ignoreCase = true) ||
                it.kind.equals("TYPE_STUDY", ignoreCase = true) ||
                it.kind.equals("USER_STUDY", ignoreCase = true)
        }
        val grammarDone = grammarCompletedTimestamps.any { it > 0L && dayKey(it, timeZone) == today }
        val answeredToday = todayQuizzes.sumOf { it.answered }
        val tenQuestionsDone = answeredToday >= 10

        val tasks = listOf(
            DailyTaskItem(
                id = "word_study",
                title = "1 kelime çalışması tamamla",
                subtitle = if (wordStudyDone) "Bugünkü kelime çalışman tamamlandı" else "Yeni Kelime, Türüne Göre veya Benim Çalışmam",
                done = wordStudyDone,
            ),
            DailyTaskItem(
                id = "grammar_topic",
                title = "1 gramer konusu bitir",
                subtitle = if (grammarDone) "Bugün gramer ilerlemesi kaydedildi" else "42 konudan dilediğin birini tamamla",
                done = grammarDone,
            ),
            DailyTaskItem(
                id = "ten_questions",
                title = "En az 10 soru çöz",
                subtitle = if (tenQuestionsDone) "Bugün $answeredToday soru çözüldü" else "$answeredToday / 10 soru çözüldü",
                done = tenQuestionsDone,
            ),
        )
        return DailyTasksSummary(
            tasks = tasks,
            completedCount = tasks.count { it.done },
            totalCount = tasks.size,
        )
    }

    /** Havuzdaki yüksek YDS öncelikli kelimelerden o güne özel deterministik bir kelime seçer. */
    fun wordOfTheDay(pool: List<Word>, todayDateIso: String): Word? {
        if (pool.isEmpty()) return null
        val candidates = pool.filter { !it.isUser && it.exampleEn.isNotBlank() }.ifEmpty { pool }
        val topSlice = candidates.take(minOf(600, candidates.size))
        val hash = abs(todayDateIso.hashCode())
        return topSlice[hash % topSlice.size]
    }

    /** Seçilen zaman aralığına göre (Bugün / 7 Gün / 30 Gün / Tümü) istatistikleri hesaplar. */
    fun computePeriodStats(
        period: StatsTimeRange,
        quizActivities: List<ActivityRecord>,
        grammarCompletedTimestamps: List<Long>,
        examTimestamps: List<Long>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): PeriodStatsSummary {
        val cutoffMs: Long = when (val d = period.daysBack) {
            null -> Long.MIN_VALUE
            0 -> startOfDayMillis(nowMillis, timeZone)
            else -> startOfDayMillis(nowMillis, timeZone) - (d - 1).toLong() * 86_400_000L
        }

        val filteredQuizzes = quizActivities.filter { it.timestampMs >= cutoffMs }
        val answered = filteredQuizzes.sumOf { it.answered }
        val correct = filteredQuizzes.sumOf { it.correct }
        val accuracy = if (answered == 0) 0 else ((correct * 100f) / answered).toInt().coerceIn(0, 100)
        val grammarCount = grammarCompletedTimestamps.count { it >= cutoffMs }
        val examCount = examTimestamps.count { it >= cutoffMs }

        return PeriodStatsSummary(
            period = period,
            totalAnswered = answered,
            totalCorrect = correct,
            accuracyPercent = accuracy,
            completedSessions = filteredQuizzes.size,
            completedGrammar = grammarCount,
            completedExams = examCount,
        )
    }

    private fun startOfDayMillis(nowMillis: Long, timeZone: TimeZone): Long =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun dayKey(epochMs: Long, timeZone: TimeZone): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = timeZone
        return sdf.format(Date(epochMs))
    }

    private fun parseIsoDateUtc(iso: String): Long? = runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        sdf.parse(iso.trim())?.time
    }.getOrNull()
}
