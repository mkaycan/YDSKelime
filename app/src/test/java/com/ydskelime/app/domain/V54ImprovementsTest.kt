package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

class V54ImprovementsTest {

    @Test
    fun `inline typing aligns typed letters, hints, cursor, spaces and overflow`() {
        val model = TypingRules.buildInlineSlots(
            answer = "turn out",
            typed = "tur",
            revealedIndices = setOf(0, 5),
        )
        assertEquals(8, model.slots.size)
        assertEquals('t', model.slots[0].typedChar)
        assertEquals('t', model.slots[0].hintChar)
        assertFalse(model.slots[0].isCursor)
        assertEquals('u', model.slots[1].typedChar)
        assertEquals('r', model.slots[2].typedChar)
        // Sıradaki boş harf imleç olmalı
        assertNull(model.slots[3].typedChar)
        assertTrue(model.slots[3].isCursor)
        // Boşluk ayraç olarak korunmalı
        assertFalse(model.slots[4].isLetter)
        assertEquals(' ', model.slots[4].fixedChar)
        // İkinci kelimenin açılan ipucu harfi görünmeli
        assertEquals('o', model.slots[5].hintChar)
        assertNull(model.slots[5].typedChar)
        assertFalse(model.slots[5].isCursor)
        assertEquals("", model.overflow)

        // Boşluklu tam yazım ve fazlalık karakter
        val full = TypingRules.buildInlineSlots("turn out", "turn outxy", emptySet())
        assertEquals('t', full.slots[7].typedChar)
        assertEquals("xy", full.overflow)
    }

    @Test
    fun `grammar section quiz generates 10 balanced questions across 3 types and prioritizes topic`() {
        val pool = buildList {
            for (i in 1..5) {
                add(sampleGrammarQ("fb_$i", "Tenses", if (i == 1) "tenses_simple_past" else "tenses_future", GrammarQuizType.FILL_BLANK))
            }
            for (i in 1..3) {
                add(sampleGrammarQ("sc_$i", "Tenses", if (i == 1) "tenses_simple_past" else "tenses_present_perfect", GrammarQuizType.SENTENCE_COMPLETION))
            }
            for (i in 1..3) {
                add(sampleGrammarQ("tr_$i", "Tenses", if (i == 1) "tenses_simple_past" else "tenses_past_perfect", GrammarQuizType.TRANSLATION))
            }
        }

        val generated = GrammarQuizGenerator.generateForCategory(
            allQuestions = pool,
            category = "Tenses",
            preferredTopicId = "tenses_simple_past",
            random = Random(42),
        )
        assertEquals(GrammarQuizGenerator.SECTION_QUIZ_SIZE, generated.size)
        assertEquals(4, generated.count { it.questionType == GrammarQuizType.FILL_BLANK })
        assertEquals(3, generated.count { it.questionType == GrammarQuizType.SENTENCE_COMPLETION })
        assertEquals(3, generated.count { it.questionType == GrammarQuizType.TRANSLATION })
        // Öncelikli alt konunun 3 sorusunun tamamı seçilmiş olmalı
        assertEquals(3, generated.count { it.grammarTopicId == "tenses_simple_past" })
    }

    @Test
    fun `stats chart returns empty flag when no study or exam records exist`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 12, 0)
        val timeline = StatsChartCalculator.compute(
            wordTimestamps = emptyList(),
            grammarTimestamps = emptyList(),
            accuracyPoints = emptyList(),
            nowMillis = now,
            timeZone = tz,
        )
        assertFalse(timeline.hasEnoughData)
        assertEquals(7, timeline.daily.size)
        assertEquals(6, timeline.weekly.size)
        assertTrue(timeline.daily.all { it.totalStudied == 0 && it.accuracyPercent == null })
    }

    @Test
    fun `stats chart aggregates daily and weekly studied words, grammar and accuracy trend`() {
        val tz = TimeZone.getTimeZone("UTC")
        val now = utcMillis(2026, Calendar.DECEMBER, 29, 15, 0)
        val yesterday = utcMillis(2026, Calendar.DECEMBER, 28, 10, 0)
        val lastWeek = utcMillis(2026, Calendar.DECEMBER, 22, 10, 0)

        val timeline = StatsChartCalculator.compute(
            wordTimestamps = listOf(now, now - 60_000L, yesterday, lastWeek),
            grammarTimestamps = listOf(now, lastWeek),
            accuracyPoints = listOf(
                AccuracyPoint(now, totalQuestions = 20, correctCount = 16), // %80
                AccuracyPoint(yesterday, totalQuestions = 10, correctCount = 6), // %60
                AccuracyPoint(lastWeek, totalQuestions = 10, correctCount = 9), // %90
            ),
            nowMillis = now,
            timeZone = tz,
        )

        assertTrue(timeline.hasEnoughData)
        val todayBucket = timeline.daily.last()
        assertEquals(2, todayBucket.studiedWords)
        assertEquals(1, todayBucket.completedGrammar)
        assertEquals(80, todayBucket.accuracyPercent)

        val yesterdayBucket = timeline.daily[5]
        assertEquals(1, yesterdayBucket.studiedWords)
        assertEquals(0, yesterdayBucket.completedGrammar)
        assertEquals(60, yesterdayBucket.accuracyPercent)

        val currentWeekBucket = timeline.weekly.last()
        assertEquals(3, currentWeekBucket.studiedWords)
        assertEquals(1, currentWeekBucket.completedGrammar)
        // Bu hafta: (16 + 6) / (20 + 10) = 22 / 30 = %73
        assertEquals(73, currentWeekBucket.accuracyPercent)

        val prevWeekBucket = timeline.weekly[4]
        assertEquals(1, prevWeekBucket.studiedWords)
        assertEquals(1, prevWeekBucket.completedGrammar)
        assertEquals(90, prevWeekBucket.accuracyPercent)
    }

    private fun sampleGrammarQ(
        id: String,
        cat: String,
        topicId: String,
        type: GrammarQuizType,
    ) = GrammarQuizQuestion(
        id = id,
        category = cat,
        grammarTopicId = topicId,
        questionType = type,
        prompt = "Sample prompt for $id _____",
        sentenceTr = "Örnek çeviri $id",
        options = listOf("opt1", "opt2", "opt3", "opt4", "opt5"),
        correctIndex = 0,
        explanation = "Açıklama $id",
        tips = "Püf noktası $id",
    )

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
