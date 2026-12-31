package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * YDS Mind v6.0 birim testleri:
 * - Hedef sınav geri sayımı
 * - Günlük seri ve özgün YDS Mind kilometre taşları
 * - Bugünkü 3 günlük görev
 * - Günün kelimesi determinizmi
 * - Zaman filtreli istatistikler (Bugün / 7G / 30G / Tümü)
 * - Yarım kalan YDS deneme taslağı (YdsExamDraft) JSON döngüsü
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class V60DashboardTest {

    @Test
    fun `hedef sinav geri sayimi kalan gunu dogru ve negatif olmayacak sekilde hesaplar`() {
        assertEquals(87, DashboardMetrics.daysUntilExam("2027-03-28", "2026-12-31"))
        assertEquals(0, DashboardMetrics.daysUntilExam("2026-12-31", "2026-12-31"))
        assertEquals(0, DashboardMetrics.daysUntilExam("2025-01-01", "2026-12-31"))
    }

    @Test
    fun `gunluk seri ve rozetler ardisik gunleri dogru hesaplar`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = utcMs(2026, Calendar.DECEMBER, 31, 14, 0)
        val day1 = utcMs(2026, Calendar.DECEMBER, 31, 10, 0)
        val day2 = utcMs(2026, Calendar.DECEMBER, 30, 18, 0)
        val day3 = utcMs(2026, Calendar.DECEMBER, 29, 9, 0)
        val gapDay = utcMs(2026, Calendar.DECEMBER, 27, 12, 0)

        val s = DashboardMetrics.computeStreak(listOf(day1, day2, day3, gapDay), now, tz)
        assertEquals(3, s.currentStreak)
        assertTrue(s.activeToday)
        assertTrue(s.milestones.first { it.days == 1 }.reached)
        assertTrue(s.milestones.first { it.days == 3 }.reached)
        assertFalse(s.milestones.first { it.days == 7 }.reached)
        assertEquals(7, s.nextMilestone?.days)
    }

    @Test
    fun `bugunku gorevler ve zaman filtreli istatistikler dogru hesaplanir`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = utcMs(2026, Calendar.DECEMBER, 31, 15, 0)
        val oldDay = utcMs(2026, Calendar.NOVEMBER, 1, 12, 0)

        val acts = listOf(
            ActivityRecord(now, "STUDY", answered = 30, correct = 24),
            ActivityRecord(oldDay, "STUDY", answered = 30, correct = 15),
        )
        val tasks = DashboardMetrics.computeDailyTasks(acts, listOf(now), now, tz)
        assertEquals(3, tasks.completedCount)
        assertEquals(1f, tasks.progress)

        val todayStats = DashboardMetrics.computePeriodStats(StatsTimeRange.TODAY, acts, listOf(now), emptyList(), now, tz)
        assertEquals(30, todayStats.totalAnswered)
        assertEquals(80, todayStats.accuracyPercent)
        assertEquals(1, todayStats.completedGrammar)

        val allStats = DashboardMetrics.computePeriodStats(StatsTimeRange.ALL, acts, listOf(now, oldDay), listOf(now), now, tz)
        assertEquals(60, allStats.totalAnswered)
        assertEquals(65, allStats.accuracyPercent)
        assertEquals(2, allStats.completedGrammar)
        assertEquals(1, allStats.completedExams)
    }

    @Test
    fun `gunun kelimesi deterministiktir ve yarim kalan YDS deneme taslagi kayipsiz geri yuklenir`() {
        val words = (1..20).map {
            Word(id = it, word = "word$it", turkish = "anlam$it", exampleEn = "Example $it.")
        }
        val a = DashboardMetrics.wordOfTheDay(words, "2026-12-31")
        val b = DashboardMetrics.wordOfTheDay(words, "2026-12-31")
        assertNotNull(a)
        assertEquals(a!!.id, b!!.id)

        val q = YdsQuestion(
            id = "cl_1",
            bankGroupId = "cl_1",
            section = YdsSection.CLOZE,
            prompt = "Test _____ prompt.",
            options = listOf("a", "b", "c", "d", "e"),
            correctIndex = 2,
            explanation = "Açıklama",
            sentenceTr = "Türkçe çeviri",
            tips = "Püf noktası",
            grammarTopicIds = listOf("tenses_simple_present"),
            wordIds = listOf(1, 2),
        )
        val draft = YdsExamDraft(
            size = YdsExamSize.MINI,
            currentIndex = 0,
            usedRecycledItems = false,
            sourceExamId = null,
            questions = listOf(q),
            selectedByIndex = mapOf(0 to 2),
            updatedAt = 123456L,
        )
        val encoded = YdsExamDraft.encode(draft)
        val decoded = YdsExamDraft.decode(encoded)
        assertNotNull(decoded)
        assertEquals(YdsExamSize.MINI, decoded!!.size)
        assertEquals(1, decoded.totalQuestions)
        assertEquals(2, decoded.selectedByIndex[0])
        assertEquals(100, decoded.progressPercent)
    }

    private fun utcMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
