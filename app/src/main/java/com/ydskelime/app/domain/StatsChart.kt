package com.ydskelime.app.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** İstatistik grafiği dönem seçimi. */
enum class StatsPeriod(val label: String) {
    DAILY("Günlük (7 Gün)"),
    WEEKLY("Haftalık (6 Hafta)"),
}

/** Tek bir gün veya hafta dilimindeki çalışma hacmi ve başarı özeti. */
data class StatsBucket(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val studiedWords: Int,
    val completedGrammar: Int,
    val totalAnswered: Int,
    val totalCorrect: Int,
) {
    val totalStudied: Int get() = studiedWords + completedGrammar
    val accuracyPercent: Int?
        get() = if (totalAnswered > 0) ((totalCorrect * 100f) / totalAnswered).toInt().coerceIn(0, 100) else null
}

/** İstatistik ekranı grafik zaman serisi (Dispatchers.Default üzerinde üretilir). */
data class StatsTimeline(
    val daily: List<StatsBucket>,
    val weekly: List<StatsBucket>,
    val hasEnoughData: Boolean,
)

/** Quiz, YDS deneme veya gramer sınavından gelen tekil başarı kaydı. */
data class AccuracyPoint(
    val timestampMillis: Long,
    val totalQuestions: Int,
    val correctCount: Int,
)

/**
 * Mevcut Room zaman damgalarından günlük (7 gün) ve haftalık (6 hafta) ilerleme serilerini hesaplar.
 * Harici kütüphane gerektirmez; API 24+ (java.util.Calendar) ile tamamen uyumludur.
 */
object StatsChartCalculator {
    private val trLocale = Locale("tr", "TR")
    private val shortDays = arrayOf("", "Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt")
    private val shortMonths = arrayOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val DAILY_COUNT = 7
    private const val WEEKLY_COUNT = 6

    fun compute(
        wordTimestamps: List<Long>,
        grammarTimestamps: List<Long>,
        accuracyPoints: List<AccuracyPoint>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): StatsTimeline {
        val todayStart = startOfDay(nowMillis, timeZone)
        val daily = (DAILY_COUNT - 1 downTo 0).map { offset ->
            val start = addDays(todayStart, -offset, timeZone)
            val end = addDays(start, 1, timeZone)
            val cal = Calendar.getInstance(timeZone, trLocale).apply { timeInMillis = start }
            val dayOfWeek = shortDays[cal.get(Calendar.DAY_OF_WEEK)]
            val dayNum = cal.get(Calendar.DAY_OF_MONTH)
            val monthName = shortMonths[cal.get(Calendar.MONTH)]
            aggregateBucket(
                key = "d_${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}",
                shortLabel = dayOfWeek,
                fullLabel = "$dayNum $monthName ($dayOfWeek)",
                start = start,
                end = end,
                wordTimestamps = wordTimestamps,
                grammarTimestamps = grammarTimestamps,
                accuracyPoints = accuracyPoints,
            )
        }

        val currentWeekStart = startOfWeekMonday(nowMillis, timeZone)
        val weekly = (WEEKLY_COUNT - 1 downTo 0).map { offset ->
            val start = addDays(currentWeekStart, -offset * 7, timeZone)
            val end = addDays(start, 7, timeZone)
            val startCal = Calendar.getInstance(timeZone, trLocale).apply { timeInMillis = start }
            val endCal = Calendar.getInstance(timeZone, trLocale).apply { timeInMillis = end - DAY_MS }
            val sLabel = "${startCal.get(Calendar.DAY_OF_MONTH)} ${shortMonths[startCal.get(Calendar.MONTH)]}"
            val eLabel = "${endCal.get(Calendar.DAY_OF_MONTH)} ${shortMonths[endCal.get(Calendar.MONTH)]}"
            aggregateBucket(
                key = "w_${startCal.get(Calendar.YEAR)}_${startCal.get(Calendar.WEEK_OF_YEAR)}_$offset",
                shortLabel = sLabel,
                fullLabel = "$sLabel – $eLabel",
                start = start,
                end = end,
                wordTimestamps = wordTimestamps,
                grammarTimestamps = grammarTimestamps,
                accuracyPoints = accuracyPoints,
            )
        }

        val hasData = weekly.any { it.totalStudied > 0 || it.totalAnswered > 0 }
        return StatsTimeline(
            daily = daily,
            weekly = weekly,
            hasEnoughData = hasData,
        )
    }

    private fun aggregateBucket(
        key: String,
        shortLabel: String,
        fullLabel: String,
        start: Long,
        end: Long,
        wordTimestamps: List<Long>,
        grammarTimestamps: List<Long>,
        accuracyPoints: List<AccuracyPoint>,
    ): StatsBucket {
        var words = 0
        for (ts in wordTimestamps) {
            if (ts in start until end) words++
        }
        var grammar = 0
        for (ts in grammarTimestamps) {
            if (ts in start until end) grammar++
        }
        var answered = 0
        var correct = 0
        for (p in accuracyPoints) {
            if (p.timestampMillis in start until end && p.totalQuestions > 0) {
                answered += p.totalQuestions
                correct += p.correctCount.coerceIn(0, p.totalQuestions)
            }
        }
        return StatsBucket(
            key = key,
            shortLabel = shortLabel,
            fullLabel = fullLabel,
            studiedWords = words,
            completedGrammar = grammar,
            totalAnswered = answered,
            totalCorrect = correct,
        )
    }

    private fun startOfDay(ts: Long, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz, trLocale)
        cal.timeInMillis = ts
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun startOfWeekMonday(ts: Long, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz, trLocale)
        cal.timeInMillis = startOfDay(ts, tz)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val diffToMonday = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
        cal.add(Calendar.DAY_OF_YEAR, diffToMonday)
        return cal.timeInMillis
    }

    private fun addDays(start: Long, days: Int, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz, trLocale)
        cal.timeInMillis = start
        cal.add(Calendar.DAY_OF_YEAR, days)
        return cal.timeInMillis
    }
}
