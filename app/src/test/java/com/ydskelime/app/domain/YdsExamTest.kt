package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class YdsExamTest {

    private fun sampleBank(singleCount: Int = 20, passageCount: Int = 5, clozePassageCount: Int = 3): YdsBank {
        fun makeItems(prefix: String, count: Int) = (1..count).map { i ->
            YdsBankItem(
                id = "${prefix}_$i",
                prompt = "Independent YDS $prefix stem sentence number $i _____.",
                options = listOf("OptA_$i", "OptB_$i", "OptC_$i", "OptD_$i", "OptE_$i"),
                correctIndex = i % 5,
                explanation = "Türkçe açıklama ${prefix}_$i",
                sentenceTr = "Türkçe tam çeviri ${prefix}_$i.",
                tips = "Püf noktası ${prefix}_$i.",
                wordIds = listOf(if (i <= 5) i else 100 + i),
                grammarTopicIds = listOf("tense_simple_present"),
            )
        }
        val passages = (1..passageCount).map { p ->
            YdsPassage(
                id = "pg_$p",
                title = "Independent Passage $p",
                text = "Academic independent passage text $p with original content.",
                textTr = "Akademik bağımsız paragraf $p tam çevirisi.",
                wordIds = listOf(p, p + 1),
                questions = (1..3).map { q ->
                    YdsBankItem(
                        id = "pg_${p}_q$q",
                        prompt = "According to passage $p, question $q?",
                        options = listOf("PA_${p}_$q", "PB_${p}_$q", "PC_${p}_$q", "PD_${p}_$q", "PE_${p}_$q"),
                        correctIndex = q % 5,
                        explanation = "Paragraf $p soru $q açıklaması.",
                        sentenceTr = "Paragraf $p soru $q çevirisi.",
                        tips = "Paragraf ipucu $p-$q.",
                        wordIds = listOf(p),
                        grammarTopicIds = listOf("conj_contrast"),
                    )
                },
            )
        }
        val clozePassages = (1..clozePassageCount).map { c ->
            YdsClozePassage(
                id = "cp_$c",
                title = "Cloze Passage $c",
                text = "Sentence one {{1}} two {{2}} three {{3}} four {{4}} five {{5}} end.",
                textTr = "Cloze paragraf $c tam Türkçe çevirisi.",
                wordIds = listOf(c, c + 1),
                blanks = (1..5).map { b ->
                    val opts = listOf("Ans${c}_${b}_0", "Ans${c}_${b}_1", "Ans${c}_${b}_2", "Ans${c}_${b}_3", "Ans${c}_${b}_4")
                    val cIdx = b % 5
                    YdsClozeBlank(
                        blankNumber = b,
                        answer = opts[cIdx],
                        item = YdsBankItem(
                            id = "cp_${c}_b$b",
                            prompt = "Paragraftaki ($b) numaralı boşluğa hangisi gelmelidir?",
                            options = opts,
                            correctIndex = cIdx,
                            explanation = "Cloze $c boşluk $b açıklaması.",
                            sentenceTr = "Cloze paragraf $c tam Türkçe çevirisi.",
                            tips = "Cloze $c boşluk $b püf noktası.",
                            wordIds = listOf(c),
                            grammarTopicIds = listOf("prep_time_place"),
                        ),
                    )
                },
            )
        }
        return YdsBank(
            cloze = makeItems("cl", singleCount),
            prepConj = makeItems("pc", singleCount),
            translation = makeItems("tr", singleCount),
            restatement = makeItems("rs", singleCount),
            passages = passages,
            clozePassages = clozePassages,
        )
    }

    @Test fun `en az 5 calisilmis kelime yoksa bos sinav doner`() {
        val gen = YdsExamGenerator(sampleBank(), Random(1))
        val res = gen.generate(setOf(1, 2, 3, 4), YdsExamSize.MINI)
        assertTrue(res.questions.isEmpty())
    }

    @Test fun `mini 20, orta 40 ve tam 80 soru olarak 6 bolumun tamamini uretir`() {
        val bank = sampleBank(singleCount = 24, passageCount = 5, clozePassageCount = 3)
        val studied = (1..15).toSet()

        val mini = YdsExamGenerator(bank, Random(42)).generate(studied, YdsExamSize.MINI)
        assertEquals(20, mini.questions.size)
        assertFalse(mini.usedRecycledItems)
        assertEquals(YdsSection.entries.toSet(), mini.questions.map { it.section }.toSet())
        assertEquals(3, mini.questions.count { it.section == YdsSection.CLOZE_TEST })

        val medium = YdsExamGenerator(bank, Random(43)).generate(studied, YdsExamSize.MEDIUM)
        assertEquals(40, medium.questions.size)
        assertEquals(YdsSection.entries.toSet(), medium.questions.map { it.section }.toSet())
        assertEquals(4, medium.questions.count { it.section == YdsSection.CLOZE_TEST })

        val full = YdsExamGenerator(bank, Random(44)).generate(studied, YdsExamSize.FULL)
        assertEquals(80, full.questions.size)
        assertEquals(YdsSection.entries.toSet(), full.questions.map { it.section }.toSet())
        assertEquals(10, full.questions.count { it.section == YdsSection.CLOZE_TEST })

        for (q in mini.questions) {
            assertEquals(5, q.options.size)
            assertEquals(5, q.options.map { it.lowercase() }.toSet().size)
            assertTrue(q.correctIndex in 0..4)
            assertTrue(q.explanation.isNotBlank())
            assertTrue("${q.id} sentenceTr boş olmamalı", q.sentenceTr.isNotBlank())
            assertTrue("${q.id} tips boş olmamalı", q.tips.isNotBlank())
            assertTrue("${q.id} grammarTopicIds boş olmamalı", q.grammarTopicIds.isNotEmpty())
        }
    }

    @Test fun `cloze test paragraf bosluk sayisini 3, 4 ve 5 bosluga gore dogru yerlestirir`() {
        val cp = sampleBank(singleCount = 10, passageCount = 2, clozePassageCount = 1).clozePassages.single()

        val rendered3 = cp.renderForBlanks(3)
        assertTrue("(1) _____" in rendered3 && "(2) _____" in rendered3 && "(3) _____" in rendered3)
        assertFalse("(4) _____" in rendered3)
        assertFalse("{{" in rendered3)
        assertTrue(cp.blanks[3].answer in rendered3)
        assertTrue(cp.blanks[4].answer in rendered3)

        val rendered4 = cp.renderForBlanks(4)
        assertTrue("(4) _____" in rendered4)
        assertFalse("(5) _____" in rendered4)
        assertFalse("{{" in rendered4)
        assertTrue(cp.blanks[4].answer in rendered4)

        val rendered5 = cp.renderForBlanks(5)
        for (i in 1..5) assertTrue("($i) _____" in rendered5)
        assertFalse("{{" in rendered5)
    }

    @Test fun `her seferinde tekrarsiz yeni soru uretir ve tukenince bildirip en eskiden dengeli devam eder`() {
        // MINI ihtiyaçları: cloze=4, prepConj=3, clozePassage=1 (3 boşluk), translation=4, restatement=3, passages=1 (3 soru)
        val bank = sampleBank(singleCount = 9, passageCount = 3, clozePassageCount = 3)
        val gen = YdsExamGenerator(bank, Random(7))
        val studied = (1..10).toSet()
        val usage = HashMap<String, YdsItemUsage>()

        fun record(exam: YdsGeneratedExam, ts: Long) {
            exam.questions.map { it.bankGroupId }.distinct().forEach { gid ->
                val prev = usage[gid]
                usage[gid] = YdsItemUsage(gid, (prev?.seenCount ?: 0) + 1, ts)
            }
        }

        // 1. Deneme — tamamen taze (20 soru)
        assertTrue(gen.availability(YdsExamSize.MINI, usage).hasEnoughFresh)
        val e1 = gen.generate(studied, YdsExamSize.MINI, usage)
        assertEquals(20, e1.questions.size)
        assertFalse(e1.usedRecycledItems)
        record(e1, 1000L)

        // 2. Deneme — 1. ile sıfır çakışma (20 soru)
        assertTrue(gen.availability(YdsExamSize.MINI, usage).hasEnoughFresh)
        val e2 = gen.generate(studied, YdsExamSize.MINI, usage)
        assertEquals(20, e2.questions.size)
        assertFalse(e2.usedRecycledItems)
        val ids1 = e1.questions.map { it.id }.toSet()
        val ids2 = e2.questions.map { it.id }.toSet()
        assertTrue("1. ve 2. deneme arasında ortak soru olmamalı", (ids1 intersect ids2).isEmpty())
        record(e2, 2000L)

        // 3. Deneme öncesi: cloze kategorisinde yalnızca 1 yeni soru kaldı (< 4) -> yetersizlik bildirilir
        val avail3 = gen.availability(YdsExamSize.MINI, usage)
        assertFalse("Yeni sorular seçilen boyut için yetersiz olmalı", avail3.hasEnoughFresh)
        assertEquals(1, avail3.freshCloze)
        assertEquals(1, avail3.freshPassages)
        assertEquals(1, avail3.freshClozePassages)

        // allowRecycle = true ile eksikler önce 1. denemedeki (ts=1000, en eski) sorulardan tamamlanır
        val e3 = gen.generate(studied, YdsExamSize.MINI, usage, allowRecycle = true)
        assertEquals(20, e3.questions.size)
        assertTrue(e3.usedRecycledItems)
        val recycledFromE3 = e3.questions.filter { it.id in ids1 || it.id in ids2 }
        assertTrue("Geri dönüştürülen sorular önce en eski (1. deneme) sorulardan seçilmeli", recycledFromE3.all { it.id in ids1 })
    }

    @Test fun `yeniden cozme ayni sorulari ve zengin inceleme alanlarini korur`() {
        val gen = YdsExamGenerator(sampleBank(), Random(99))
        val original = gen.generate((1..10).toSet(), YdsExamSize.MINI).questions
        val replayed = gen.prepareReplay(original)
        assertEquals(original.map { it.id }, replayed.map { it.id })
        for (i in original.indices) {
            assertEquals(original[i].options[original[i].correctIndex], replayed[i].options[replayed[i].correctIndex])
            assertEquals(original[i].options.toSet(), replayed[i].options.toSet())
            assertEquals(original[i].sentenceTr, replayed[i].sentenceTr)
            assertEquals(original[i].tips, replayed[i].tips)
            assertEquals(original[i].grammarTopicIds, replayed[i].grammarTopicIds)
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
