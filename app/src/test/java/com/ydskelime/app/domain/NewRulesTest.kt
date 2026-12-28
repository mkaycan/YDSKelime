package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DailyReviewTest {
    private val p = StudyProgress(groupCount = 10, nextGroup = 1)

    @Test fun `gun degisince hizli tekrar istenir, ayni gun tekrar istenmez`() {
        assertTrue(StudyRules.dailyReviewRequired("2026-12-15", "2026-12-14", 10))
        assertTrue(StudyRules.dailyReviewRequired("2026-12-15", null, 10))
        assertFalse(StudyRules.dailyReviewRequired("2026-12-15", "2026-12-15", 10))
    }

    @Test fun `hic calisilmis kelime yoksa kilit uygulanmaz`() {
        assertFalse(StudyRules.dailyReviewRequired("2026-12-15", null, 0))
        assertEquals(StudyGate.OPEN, StudyRules.gate(p, dailyRequired = false))
    }

    @Test fun `rastgele 10 farkli calisilmis kelime secilir, azsa hepsi`() {
        val studied = (1..40).toList()
        val picked = StudyRules.dailyReviewWords(studied, Random(1))
        assertEquals(10, picked.toSet().size)
        assertTrue(studied.containsAll(picked))
        assertFalse(picked == StudyRules.dailyReviewWords(studied, Random(2)))
        assertEquals(setOf(1, 2, 3), StudyRules.dailyReviewWords(listOf(1, 2, 3), Random(1)).toSet())
    }

    @Test fun `gunluk ve 3 calisma kilidi birlikteyse once gunluk istenir`() {
        val locked = p.copy(studiesSinceReview = 3, pendingGroups = listOf(1, 2, 3))
        assertEquals(StudyGate.DAILY_REVIEW, StudyRules.gate(locked, dailyRequired = true))
        assertEquals(StudyGate.MANDATORY_REVIEW, StudyRules.gate(locked, dailyRequired = false))
        assertEquals(StudyGate.DAILY_REVIEW, StudyRules.gate(locked, dailyRequired = true, userStudy = true))
        assertNotNull(StudyRules.gateReason(StudyGate.DAILY_REVIEW, locked))
        assertNull(StudyRules.gateReason(StudyGate.OPEN, p))
    }
}

class UserStudyLockTest {
    @Test fun `kullanici calismalari 3 calisma kuralina sayilir`() {
        var p = StudyProgress(groupCount = 10)
        p = StudyRules.onStudyCompleted(p, 0)
        p = StudyRules.onUserStudyCompleted(p, listOf(1_000_000, 1_000_001))
        p = StudyRules.onUserStudyCompleted(p, listOf(1_000_002))
        assertEquals(StudyGate.MANDATORY_REVIEW, StudyRules.gate(p, false))
        assertEquals(StudyGate.MANDATORY_REVIEW, StudyRules.gate(p, false, userStudy = true))
        assertEquals(listOf(0), p.pendingGroups)
        assertEquals(listOf(1_000_000, 1_000_001, 1_000_002), p.pendingUserWords)
        p = StudyRules.onMandatoryReviewCompleted(p)
        assertEquals(StudyGate.OPEN, StudyRules.gate(p, false))
        assertTrue(p.pendingUserWords.isEmpty())
        assertEquals(1, p.nextGroup)
    }

    @Test fun `bekleyen kelimelerin hepsi silinirse kilitli kalinmaz`() {
        var p = StudyProgress(groupCount = 10, studiesSinceReview = 3, pendingUserWords = listOf(7, 8))
        p = StudyRules.onUserWordDeleted(p, 7)
        assertTrue(StudyRules.mandatoryReviewRequired(p))
        p = StudyRules.onUserWordDeleted(p, 8)
        assertFalse(StudyRules.mandatoryReviewRequired(p))
    }

    @Test fun `tum hazir kelimeler bitse de kullanici calismasi acik kalir`() {
        val p = StudyProgress(nextGroup = 10, groupCount = 10)
        assertEquals(StudyGate.ALL_STUDIED, StudyRules.gate(p, false))
        assertEquals(StudyGate.OPEN, StudyRules.gate(p, false, userStudy = true))
    }
}

class TypingRulesTest {
    private val accepted = listOf("abolish")
    private fun eval(text: String, hints: Int = 0) = TypingRules.evaluate(accepted, text, hints)

    @Test fun `buyuk kucuk harf ve bastaki sondaki bosluk onemsiz, yazim kesin`() {
        assertTrue(eval("  ABOLISH ").learned)
        assertFalse(eval("abolsh").spelledCorrectly)
        assertFalse(eval("abolishes").spelledCorrectly)
        assertFalse(eval("").spelledCorrectly)
    }

    @Test fun `3 ipucu hakki vardir, 3 hak asilinca veya tukenince yanlis sayilir`() {
        assertEquals(3, TypingRules.MAX_HINTS)
        assertEquals(TypingRules.Outcome(true, true, false), eval("abolish", 0))
        assertEquals(TypingRules.Outcome(true, true, false), eval("abolish", 1))
        assertEquals(TypingRules.Outcome(true, true, false), eval("abolish", 3))
        assertEquals(TypingRules.Outcome(false, false, true), eval("abolish", 4))
        assertEquals(TypingRules.Outcome(false, false, true), TypingRules.evaluate(accepted, "abolish", 3, hintExhausted = true))
        assertEquals(TypingRules.Outcome(false, false, false), eval("abolis", 1))
    }

    @Test fun `1 ipucu ilk harfi, 2 ve 3 ipucu rastgele harfleri acar, 4 istekte hak dolar`() {
        val word = "sustainable"
        val r = Random(42)
        val s1 = TypingRules.nextHint(word, 0, emptySet(), r)
        assertFalse(s1.exhausted)
        assertEquals(1, s1.hintsUsed)
        assertEquals(setOf(0), s1.revealedIndices)
        assertTrue(TypingRules.mask(word, s1.revealedIndices).startsWith("s "))

        val s2 = TypingRules.nextHint(word, s1.hintsUsed, s1.revealedIndices, r)
        assertFalse(s2.exhausted)
        assertEquals(2, s2.hintsUsed)
        assertEquals(2, s2.revealedIndices.size)
        assertTrue(0 in s2.revealedIndices)

        val s3 = TypingRules.nextHint(word, s2.hintsUsed, s2.revealedIndices, r)
        assertFalse(s3.exhausted)
        assertEquals(3, s3.hintsUsed)
        assertEquals(3, s3.revealedIndices.size)
        assertTrue(0 in s3.revealedIndices)

        // 4. ipucu isteği: hak doldu -> otomatik yanlış tetiklenir
        val s4 = TypingRules.nextHint(word, s3.hintsUsed, s3.revealedIndices, r)
        assertTrue(s4.exhausted)
        assertEquals(3, s4.hintsUsed)
        assertEquals(s3.revealedIndices, s4.revealedIndices)

        // Farklı rastgele tohumlarla 2. harfin farklı konumlar seçebildiği doğrulanır
        val secondPicks = (1..20).map { seed ->
            (TypingRules.nextHint(word, 1, setOf(0), Random(seed)).revealedIndices - 0).single()
        }.toSet()
        assertTrue("2. ipucu sabit sırada değil rastgele açmalı: $secondPicks", secondPicks.size > 1)

        assertEquals(6, TypingRules.letterCount("set off"))
        assertFalse(TypingRules.mask("set off", emptySet()).any { it.isLetter() })
    }

    @Test fun `sozluk bicimindeki girdilerden beklenen yazimlar`() {
        assertEquals(listOf("set off"), TypingRules.acceptedAnswers("set off, out"))
        assertEquals(listOf("compete with", "compete against"), TypingRules.acceptedAnswers("compete with/against"))
        assertEquals(listOf("turn out", "turn out to be"), TypingRules.acceptedAnswers("turn out (to be)"))
        assertEquals("take something for granted", TypingRules.acceptedAnswers("take sth. for granted")[1])
        assertTrue("VIP" in TypingRules.acceptedAnswers("V.I.P."))
        assertEquals(listOf("what's its name"), TypingRules.acceptedAnswers("what's its (his/her) name"))
        assertEquals("range from", TypingRules.acceptedAnswers("range from … to").first())
    }

    @Test fun `3 ipucu hakki dolunca quizde otomatik yanlis sayilir ve yanlis cevap listesine duser`() {
        fun q(id: Int) = Question(id, QuestionType.TYPING, "anlam", null, emptyList(), -1, accepted = listOf("word"))
        val run = QuizRun(listOf(q(1), q(2), q(3)))
        assertTrue(run.answerTyped("word", 3).learned); run.next()
        val exhausted = run.answerTyped("", 3, hintExhausted = true)
        assertFalse(exhausted.learned)
        assertTrue(exhausted.hintExhausted)
        run.next()
        assertFalse(run.answerTyped("wrod", 0).learned); run.next()
        assertTrue(run.isFinished)
        assertEquals(1, run.correctCount)
        assertEquals(2, run.wrongCount)
        assertEquals(1, run.tooManyHints)
        assertEquals(listOf(2, 3), run.wrongWordIds)
        assertEquals(setOf(2, 3), StudyRules.reviewListAfterReview(setOf(1), run.allAnswers))
        assertEquals(setOf(2, 3), StudyRules.reviewListAfterStudy(emptySet(), run.allAnswers))
    }
}

class WordKeysTest {
    private val all = listOf(Word(1, "Abolish", "x"), Word(2, "carry out", "y"))

    @Test fun `ayni kelime kucuk harf ve kirpma ile bulunur`() {
        assertEquals(1, WordKeys.findDuplicate("  abolish ", all)?.id)
        assertEquals(2, WordKeys.findDuplicate("Carry   Out", all)?.id)
        assertNull(WordKeys.findDuplicate("abolished", all))
        assertNull(WordKeys.findDuplicate("abolish", all, exceptId = 1))
    }

    @Test fun `kelime cumlede baska kelimenin parcasiyken eslesmez`() {
        assertEquals(17..19, WordKeys.rangeOf("The capital is a cap.", "cap"))
        assertNull(WordKeys.rangeOf("The capital.", "cap"))
        assertEquals("Set off", WordKeys.answerFormIn("Set off early.", "set off"))
        assertEquals("", WordKeys.answerFormIn("", "set off"))
    }

    @Test fun `ornek cumlesi olmayan kelimede bosluk doldurma sorulmaz`() {
        val pool = (1..8).map { Word(it, "word$it", "anlam$it") }
        val gen = QuizGenerator(pool, Random(1))
        val qs = gen.questionsForStudy(pool.take(2))
        assertEquals(QuizGenerator.STUDY_QUIZ_SIZE, qs.size)
        assertTrue(qs.none { it.type == QuestionType.FILL_BLANK })
        assertTrue(gen.questionsForSentenceCompletion(pool).isEmpty())
    }

    @Test fun `satir alti karsiliklar sirasiyla kodlanip geri okunur`() {
        val pairs = listOf("The" to "(belirli)", "cat" to "kedi", "saw" to "görmek", "the" to "(belirli)", "cat." to "kedi")
        assertEquals(pairs, Glosses.decode(Glosses.encode(pairs)))
        assertTrue(Glosses.decode("").isEmpty())
    }
}

class MandatoryExamCycleTest {
    @Test fun `her 7 calismada mini 20, 14 te orta 40, 28 de tam 80 zorunlu deneme kilidi calisir`() {
        assertEquals(YdsExamSize.MINI, StudyRules.mandatoryExamSizeForMilestone(7))
        assertEquals(YdsExamSize.MEDIUM, StudyRules.mandatoryExamSizeForMilestone(14))
        assertEquals(YdsExamSize.MINI, StudyRules.mandatoryExamSizeForMilestone(21))
        assertEquals(YdsExamSize.FULL, StudyRules.mandatoryExamSizeForMilestone(28))
        assertEquals(YdsExamSize.MINI, StudyRules.mandatoryExamSizeForMilestone(35))
        assertEquals(YdsExamSize.MEDIUM, StudyRules.mandatoryExamSizeForMilestone(42))
        assertEquals(YdsExamSize.FULL, StudyRules.mandatoryExamSizeForMilestone(56))

        // 6 çalışmada kilit yok, kalan çalışma = 1 (Mini Deneme)
        val p6 = StudyProgress(completedStudies = 6, groupCount = 100)
        assertFalse(StudyRules.mandatoryExamRequired(p6))
        assertEquals(StudyGate.OPEN, StudyRules.gate(p6, dailyRequired = false))
        assertEquals(YdsExamSize.MINI to 1, StudyRules.nextMandatoryExamInfo(p6))

        // 7. çalışmada Mini Deneme (20 soru) zorunlu olur
        val p7 = StudyProgress(completedStudies = 7, groupCount = 100)
        assertTrue(StudyRules.mandatoryExamRequired(p7))
        assertEquals(YdsExamSize.MINI, StudyRules.pendingMandatoryExamSize(p7))
        assertEquals(StudyGate.MANDATORY_EXAM, StudyRules.gate(p7, dailyRequired = false))
        assertEquals(StudyGate.MANDATORY_EXAM, StudyRules.gate(p7, dailyRequired = false, userStudy = true))
        assertNotNull(StudyRules.gateReason(StudyGate.MANDATORY_EXAM, p7))

        // Mini Deneme tamamlanınca kilit açılır ve sonraki zorunlu deneme 14'te Orta Deneme olur
        val p7Done = StudyRules.onMandatoryExamCompleted(p7, YdsExamSize.MINI)
        assertFalse(StudyRules.mandatoryExamRequired(p7Done))
        assertEquals(7, p7Done.lastMandatoryExamMilestone)
        assertEquals(YdsExamSize.MEDIUM to 7, StudyRules.nextMandatoryExamInfo(p7Done))

        // 14. çalışmada Orta Deneme (40 soru) zorunlu — Mini çözmek kilidi açmaz!
        val p14 = p7Done.copy(completedStudies = 14)
        assertEquals(YdsExamSize.MEDIUM, StudyRules.pendingMandatoryExamSize(p14))
        val p14AfterMini = StudyRules.onMandatoryExamCompleted(p14, YdsExamSize.MINI)
        assertTrue("Orta Deneme zorunluyken Mini çözmek kilidi açmamalı", StudyRules.mandatoryExamRequired(p14AfterMini))
        val p14AfterMedium = StudyRules.onMandatoryExamCompleted(p14, YdsExamSize.MEDIUM)
        assertFalse(StudyRules.mandatoryExamRequired(p14AfterMedium))
        assertEquals(14, p14AfterMedium.lastMandatoryExamMilestone)

        // 28. çalışmada Tam Deneme (80 soru) zorunlu — Orta çözmek kilidi açmaz, Tam çözmek açar!
        val p28 = p14AfterMedium.copy(completedStudies = 28, lastMandatoryExamMilestone = 21)
        assertEquals(YdsExamSize.FULL, StudyRules.pendingMandatoryExamSize(p28))
        assertTrue(StudyRules.mandatoryExamRequired(StudyRules.onMandatoryExamCompleted(p28, YdsExamSize.MEDIUM)))
        val p28Done = StudyRules.onMandatoryExamCompleted(p28, YdsExamSize.FULL)
        assertFalse(StudyRules.mandatoryExamRequired(p28Done))
        assertEquals(28, p28Done.lastMandatoryExamMilestone)
    }
}

class TurkishMeaningFormatTest {
    @Test fun `numarali coklu anlamlar temiz virgullu metne donusturulur`() {
        assertEquals("Erişim, Giriş, Yol", TurkishMeaning.format("1) Erişim, Giriş 2) Yol"))
        assertEquals("terk etmek, bırakmak", TurkishMeaning.format("1- terk etmek 2- bırakmak"))
        assertEquals("kabul etmek, üstlenmek, benimsemek", TurkishMeaning.format("1. kabul etmek 2. üstlenmek 3. benimsemek"))
        assertEquals("düz, sade", TurkishMeaning.format("düz, sade"))
        assertEquals("", TurkishMeaning.format("   "))
    }
}

class GrammarQuizGeneratorTest {
    @Test fun `gramer quizi 5 sikli sorulari dogru sikki bozmadan karistirir`() {
        val bank = (1..5).map { i ->
            GrammarQuizQuestion(
                id = "gq_test_$i",
                category = "Tenses",
                grammarTopicId = "tense_simple_present",
                prompt = "Test sentence $i _____.",
                options = listOf("A_$i", "B_$i", "C_$i", "D_$i", "E_$i"),
                correctIndex = i % 5,
                sentenceTr = "Çeviri $i",
                explanation = "Açıklama $i",
                tips = "İpucu $i",
            )
        }
        val qs = GrammarQuizGenerator.generateForCategory(bank, "Tenses", Random(123))
        assertEquals(5, qs.size)
        for (q in qs) {
            val orig = bank.first { it.id == q.id }
            assertEquals(5, q.options.size)
            assertEquals(orig.options[orig.correctIndex], q.options[q.correctIndex])
            assertEquals(orig.options.toSet(), q.options.toSet())
        }
    }
}
