package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class YdsExamTest {

    private fun sampleBank(): YdsBank {
        fun makeItems(prefix: String, count: Int) = (1..count).map { i ->
            YdsBankItem(
                id = "${prefix}_$i",
                prompt = "Independent YDS $prefix stem sentence number $i _____.",
                options = listOf("OptA_$i", "OptB_$i", "OptC_$i", "OptD_$i", "OptE_$i"),
                correctIndex = i % 5,
                explanation = "Türkçe açıklama ${prefix}_$i",
                wordIds = listOf(if (i <= 3) i else 100 + i),
            )
        }
        val passages = (1..3).map { p ->
            YdsPassage(
                id = "pg_$p",
                title = "Independent Passage $p",
                text = "Academic independent passage text $p with original content.",
                wordIds = listOf(p, p + 1),
                questions = (1..3).map { q ->
                    YdsBankItem(
                        id = "pg_${p}_q$q",
                        prompt = "According to passage $p, question $q?",
                        options = listOf("PA_${p}_$q", "PB_${p}_$q", "PC_${p}_$q", "PD_${p}_$q", "PE_${p}_$q"),
                        correctIndex = q % 5,
                        explanation = "Paragraf $p soru $q açıklaması.",
                    )
                },
            )
        }
        return YdsBank(
            cloze = makeItems("cl", 7),
            prepConj = makeItems("pc", 7),
            translation = makeItems("tr", 7),
            restatement = makeItems("rs", 7),
            passages = passages,
        )
    }

    @Test fun `en az 5 calisilmis kelime yoksa bos sinav doner`() {
        val gen = YdsExamGenerator(sampleBank(), Random(1))
        val res = gen.generate(setOf(1, 2, 3, 4), YdsExamSize.MINI)
        assertTrue(res.questions.isEmpty())
    }

    @Test fun `deneme sinavi 5 bolumun tamamini bagimsiz 5 sikla uretir`() {
        val gen = YdsExamGenerator(sampleBank(), Random(42))
        val studied = (1..10).toSet()
        val res = gen.generate(studied, YdsExamSize.MINI)

        assertEquals(YdsExamSize.MINI.approxTotal, res.questions.size)
        assertFalse(res.usedRecycledItems)
        assertEquals(15, res.freshUsedCount)
        assertEquals(YdsSection.entries.toSet(), res.questions.map { it.section }.toSet())
        assertEquals(res.questions.size, res.questions.map { it.id }.toSet().size)

        for (q in res.questions) {
            assertEquals(5, q.options.size)
            assertEquals(5, q.options.map { it.lowercase() }.toSet().size)
            assertTrue(q.correctIndex in 0..4)
            assertTrue(q.explanation.isNotBlank())
        }
        val passageQs = res.questions.filter { it.section == YdsSection.PASSAGE }
        assertEquals(3, passageQs.size)
        assertTrue(passageQs.all { !it.passageText.isNullOrBlank() && !it.passageTitle.isNullOrBlank() })
    }

    @Test fun `her seferinde tekrarsiz yeni soru uretir ve tukenince bildirip en eskiden dengeli devam eder`() {
        val bank = sampleBank()
        val gen = YdsExamGenerator(bank, Random(7))
        val studied = (1..10).toSet()
        val usage = HashMap<String, YdsItemUsage>()

        fun record(exam: YdsGeneratedExam, ts: Long) {
            exam.questions.map { it.bankGroupId }.distinct().forEach { gid ->
                val prev = usage[gid]
                usage[gid] = YdsItemUsage(gid, (prev?.seenCount ?: 0) + 1, ts)
            }
        }

        // 1. Deneme — tamamen taze
        assertTrue(gen.availability(YdsExamSize.MINI, usage).hasEnoughFresh)
        val e1 = gen.generate(studied, YdsExamSize.MINI, usage)
        assertEquals(15, e1.questions.size)
        assertFalse(e1.usedRecycledItems)
        record(e1, 1000L)

        // 2. Deneme — 1. ile sıfır çakışma
        assertTrue(gen.availability(YdsExamSize.MINI, usage).hasEnoughFresh)
        val e2 = gen.generate(studied, YdsExamSize.MINI, usage)
        assertEquals(15, e2.questions.size)
        assertFalse(e2.usedRecycledItems)
        val ids1 = e1.questions.map { it.id }.toSet()
        val ids2 = e2.questions.map { it.id }.toSet()
        assertTrue("1. ve 2. deneme arasında ortak soru olmamalı", (ids1 intersect ids2).isEmpty())
        record(e2, 2000L)

        // 3. Deneme öncesi: her tekli kategoride yalnızca 1 yeni soru kaldı (< 3) -> tükenme / yetersizlik bildirilir
        val avail3 = gen.availability(YdsExamSize.MINI, usage)
        assertFalse("Yeni sorular seçilen boyut için yetersiz olmalı", avail3.hasEnoughFresh)
        assertEquals(1, avail3.freshCloze)
        assertEquals(1, avail3.freshPassages)

        // Kullanıcı "En Eski / En Az Çözülenlerden Devam Et" (allowRecycle = true) seçtiğinde:
        // Önce kalan taze sorular alınır, eksikler 1. denemedeki (ts=1000, en eski) sorulardan tamamlanır!
        val e3 = gen.generate(studied, YdsExamSize.MINI, usage, allowRecycle = true)
        assertEquals(15, e3.questions.size)
        assertTrue(e3.usedRecycledItems)
        val recycledFromE3 = e3.questions.filter { it.id in ids1 || it.id in ids2 }
        assertTrue("Geri dönüştürülen sorular önce en eski (1. deneme) sorulardan seçilmeli", recycledFromE3.all { it.id in ids1 })
    }

    @Test fun `yeniden cozme ayni sorulari korur ve dogru sik metnini bozmadan karistirir`() {
        val gen = YdsExamGenerator(sampleBank(), Random(99))
        val original = gen.generate((1..10).toSet(), YdsExamSize.MINI).questions
        val replayed = gen.prepareReplay(original)
        assertEquals(original.map { it.id }, replayed.map { it.id })
        for (i in original.indices) {
            assertEquals(original[i].options[original[i].correctIndex], replayed[i].options[replayed[i].correctIndex])
            assertEquals(original[i].options.toSet(), replayed[i].options.toSet())
        }
    }

    @Test fun `bos birakilan sorular dogru ve yanlis sayisindan ayri hesaplanir`() {
        val q = YdsQuestion("q1", YdsSection.CLOZE, "P", listOf("A", "B", "C", "D", "E"), 2, "Açıklama")
        val correct = YdsAnswer(q, 2)
        val wrong = YdsAnswer(q, 0)
        val blank = YdsAnswer(q, YdsAnswer.BLANK_OPTION)
        assertTrue(correct.correct && !correct.isWrong && !correct.isBlank)
        assertTrue(wrong.isWrong && !wrong.correct && !wrong.isBlank)
        assertTrue(blank.isBlank && !blank.correct && !blank.isWrong)
        assertEquals(66, YdsExamGenerator.scorePercent(2, 3))
    }
}
