package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GroupingTest {
    private val ids = (1..1124).toList()

    @Test fun `kelimeler 10'luk gruplara bolunur, son grup kalan kelimeleri alir`() {
        val groups = Grouping.intoGroups(ids)
        assertEquals(113, groups.size)
        assertTrue(groups.dropLast(1).all { it.size == 10 })
        assertEquals(4, groups.last().size)
    }

    @Test fun `her kelime tam olarak bir gruba girer`() {
        val groups = Grouping.intoGroups(ids)
        val flat = groups.flatten()
        assertEquals(ids.size, flat.size)
        assertEquals(ids.toSet(), flat.toSet())
    }

    @Test fun `gruplar verilen sirayi korur`() {
        assertEquals(ids.reversed(), Grouping.intoGroups(ids.reversed()).flatten())
    }

    @Test fun `kayitli grup ve sira bilgisinden ayni gruplar kurulur`() {
        val a = Grouping.intoGroups(ids)
        val assign = Grouping.assignments(a)
        // Kayıtlı (grup, sıra) bilgisinden grupları yeniden kurmak aynı sonucu verir
        val rebuilt = assign.entries.groupBy({ it.value.first }, { it }).toSortedMap()
            .values.map { l -> l.sortedBy { it.value.second }.map { it.key } }
        assertEquals(a, rebuilt)
    }
}

class LockRuleTest {
    private val start = StudyProgress(groupCount = 113)

    @Test fun `3 calisma tamamlaninca yeni calisma kilitlenir`() {
        var p = start
        repeat(3) { i ->
            assertTrue("çalışma ${i + 1} başlatılabilmeli", StudyRules.canStartNewStudy(p))
            p = StudyRules.onStudyCompleted(p, p.nextGroup)
        }
        assertFalse(StudyRules.canStartNewStudy(p))
        assertTrue(StudyRules.mandatoryReviewRequired(p))
        assertEquals(listOf(0, 1, 2), p.pendingGroups)
        assertNotNull(StudyRules.lockReason(p))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `kilitliyken dorduncu calisma tamamlanamaz`() {
        var p = start
        repeat(3) { p = StudyRules.onStudyCompleted(p, p.nextGroup) }
        StudyRules.onStudyCompleted(p, p.nextGroup)
    }

    @Test fun `zorunlu tekrar bitince kilit acilir ve sayac sifirlanir`() {
        var p = start
        repeat(3) { p = StudyRules.onStudyCompleted(p, p.nextGroup) }
        p = StudyRules.onMandatoryReviewCompleted(p)
        assertTrue(StudyRules.canStartNewStudy(p))
        assertEquals(0, p.studiesSinceReview)
        assertTrue(p.pendingGroups.isEmpty())
        assertEquals(3, p.nextGroup)
        assertEquals(3, p.completedStudies)
        assertNull(StudyRules.lockReason(p))
    }

    @Test fun `calisilmis grup tekrar yeni calismaya girmez`() {
        var p = start
        p = StudyRules.onStudyCompleted(p, 0)
        assertEquals(1, p.nextGroup)
        try {
            StudyRules.onStudyCompleted(p, 0)
            throw AssertionError("aynı grup ikinci kez çalışılabildi")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun `tum gruplar bitince yeni calisma baslatilamaz`() {
        val p = StudyProgress(nextGroup = 113, groupCount = 113)
        assertFalse(StudyRules.canStartNewStudy(p))
        assertNotNull(StudyRules.lockReason(p))
    }
}

class NotLearnedRuleTest {
    private fun a(id: Int, t: QuestionType, ok: Boolean) = Answer(id, t, ok)

    @Test fun `3 sorudan biri yanlissa kelime ogrenilmedi sayilir ve tekrar listesine girer`() {
        val answers = listOf(
            a(1, QuestionType.EN_TO_TR, true), a(1, QuestionType.TR_TO_EN, true), a(1, QuestionType.FILL_BLANK, true),
            a(2, QuestionType.EN_TO_TR, true), a(2, QuestionType.TR_TO_EN, false), a(2, QuestionType.FILL_BLANK, true),
            a(3, QuestionType.EN_TO_TR, false), a(3, QuestionType.TR_TO_EN, false), a(3, QuestionType.FILL_BLANK, false),
        )
        assertEquals(setOf(2, 3), StudyRules.notLearned(answers))
        assertEquals(setOf(9, 2, 3), StudyRules.reviewListAfterStudy(setOf(9), answers))
    }

    @Test fun `tekrar quizinde dogru bilinen kelime listeden cikar`() {
        val answers = listOf(a(5, QuestionType.EN_TO_TR, true), a(6, QuestionType.FILL_BLANK, false))
        assertEquals(setOf(6, 7), StudyRules.reviewListAfterReview(setOf(5, 6, 7), answers))
    }

    @Test fun `once yanlis sonra dogru bilinen kelime de listeden cikar`() {
        val answers = listOf(a(5, QuestionType.EN_TO_TR, false), a(5, QuestionType.TR_TO_EN, true))
        assertEquals(emptySet<Int>(), StudyRules.reviewListAfterReview(setOf(5), answers))
    }

    @Test fun `genel tekrarda once tekrar listesi gelir ve limit uygulanir`() {
        val studied = (1..60).toList()
        val review = setOf(10, 20, 30)
        val order = StudyRules.generalReviewOrder(studied, review, 20, Random(1))
        assertEquals(20, order.size)
        assertEquals(review, order.take(3).toSet())
        assertEquals(60, StudyRules.generalReviewOrder(studied, review, null, Random(1)).size)
    }

    @Test fun `ardisik sinavlarda ayni kelimeler havuz tukenmeden tekrarlanmaz`() {
        val studied = (1..60).toList()
        var recent = emptySet<Int>()
        val seen = mutableListOf<Int>()
        repeat(3) { i ->
            val batch = StudyRules.generalReviewOrder(studied, emptySet(), 20, Random(i + 1), recent)
            assertEquals(20, batch.size)
            assertEquals("oturum içinde tekrar olmamalı", 20, batch.toSet().size)
            assertTrue("önceki sınavlardaki kelimeler tekrar gelmemeli", batch.none { it in seen })
            seen += batch
            recent = StudyRules.nextRecentExamWords(recent, batch, studied)
        }
        assertEquals(studied.toSet(), seen.toSet())
        // Döngü tamamlandıktan sonraki sınav hemen 3. sınavın kelimeleriyle çakışmamalı
        val fourth = StudyRules.generalReviewOrder(studied, emptySet(), 20, Random(99), recent)
        assertTrue(fourth.none { it in seen.takeLast(20) })
    }

    @Test fun `gunluk hizli tekrarda yakin zamanda sorulmamis kelimeler onceliklidir`() {
        val studied = (1..25).toList()
        val first = StudyRules.dailyReviewWords(studied, Random(1))
        val second = StudyRules.dailyReviewWords(studied, Random(2), recentlyAsked = first.toSet())
        assertEquals(10, first.toSet().size)
        assertEquals(10, second.toSet().size)
        assertTrue(second.none { it in first })
    }
}

class MandatoryReviewTest {
    private val words = (1..30).map { Word(it, "word$it", "anlam$it", exampleEn = "This is word$it here.", answerForm = "word$it") }
    private val gen = QuizGenerator(words, Random(5))

    @Test fun `yanlislar sona eklenir, 30 kelimenin hepsi dogru bilinince biter`() {
        val mc = QuestionType.MULTIPLE_CHOICE
        val run = QuizRun(words.map { gen.randomQuestion(it, mc) }, requeueWrong = true) { id ->
            gen.randomQuestion(words.first { it.id == id }, mc)
        }
        val wrongOnce = setOf(3, 8, 15)
        val seen = HashMap<Int, Int>()
        var steps = 0
        while (!run.isFinished) {
            val q = run.current!!
            val n = seen.merge(q.wordId, 1, Int::plus)!!
            val pick = if (q.wordId in wrongOnce && n == 1) (q.correctIndex + 1) % 4 else q.correctIndex
            run.answer(pick)
            run.next()
            steps++
            // Bitmeden önce bitiş koşulu sağlanmamalı
            if (!run.isFinished) assertFalse(steps < 30 && StudyRules.mandatoryReviewFinished(words.map { it.id }, run.allAnswers))
        }
        assertEquals(33, steps)                  // 30 + 3 tekrar sorusu
        assertEquals(30, run.correctCount)
        assertEquals(3, run.wrongCount)
        assertEquals(listOf(3, 8, 15), run.wrongWordIds)
        // Yanlış yapılan kelimeler 30 sorudan sonra (sonda) tekrar soruldu
        assertTrue(StudyRules.mandatoryReviewFinished(words.map { it.id }, run.allAnswers))
    }

    @Test fun `ust uste yanlis yapilan kelime dogru bilinene kadar sorulur`() {
        val mc = QuestionType.MULTIPLE_CHOICE
        val run = QuizRun(words.take(2).map { gen.randomQuestion(it, mc) }, requeueWrong = true) { id ->
            gen.randomQuestion(words.first { it.id == id }, mc)
        }
        var wrongLeft = 4
        while (!run.isFinished) {
            val q = run.current!!
            val pick = if (q.wordId == 1 && wrongLeft-- > 0) (q.correctIndex + 1) % 4 else q.correctIndex
            run.answer(pick); run.next()
        }
        assertEquals(6, run.total)
        assertTrue(StudyRules.mandatoryReviewFinished(listOf(1, 2), run.allAnswers))
    }

    @Test fun `bir kelime hic dogru bilinmediyse bitis kosulu saglanmaz`() {
        val answers = listOf(Answer(1, QuestionType.EN_TO_TR, true), Answer(2, QuestionType.EN_TO_TR, false))
        assertFalse(StudyRules.mandatoryReviewFinished(listOf(1, 2), answers))
    }
}

class QuizGeneratorTest {
    private val pool = listOf(
        Word(1, "abolish", "İptal Etmek, Kaldırmak", exampleEn = "They abolish the law.", answerForm = "abolish"),
        Word(2, "abolition", "Kaldırma, Yürürlükten Kaldırma", exampleEn = "The abolition was slow.", answerForm = "abolition"),
        Word(3, "fridge", "Buzdolabı", exampleEn = "The fridge is cold.", answerForm = "fridge"),
        Word(4, "refrigerator", "Buzdolabı", exampleEn = "A refrigerator keeps food.", answerForm = "refrigerator"),
        Word(5, "allocate", "Tahsis Etmek, Dağıtmak", exampleEn = "Allocate the funds.", answerForm = "Allocate"),
        Word(6, "accumulate", "Toplamak, Biriktirmek", exampleEn = "Metals accumulate in fish.", answerForm = "accumulate"),
        Word(7, "anticipate", "1) Öngörmek 2) Beklemek", exampleEn = "We anticipate growth.", answerForm = "anticipate"),
        Word(8, "lorry", "Kamyon", exampleEn = "The lorry stopped.", answerForm = "lorry"),
        Word(9, "truck", "Kamyon", exampleEn = "The truck stopped.", answerForm = "truck"),
    )

    @Test fun `calisma quizi 30 soru, yalnizca 3 tur dengeli dagilir ve cumle tamamlama icermez`() {
        val gen = QuizGenerator(pool, Random(11))
        for (count in listOf(3, 5, 9)) {
            val picked = pool.take(count)
            val qs = gen.questionsForStudy(picked)
            assertEquals("Her kelime sayısında 30 soru üretilmeli (count=$count)", QuizGenerator.STUDY_QUIZ_SIZE, qs.size)
            assertTrue("Cümle tamamlama çalışma quizinde olmamalı", qs.none { it.type == QuestionType.FILL_BLANK })
            assertTrue("Sadece TR_TO_EN, EN_TO_TR, TYPING olmalı", qs.all { it.type in QuestionType.STUDY_TYPES })
            assertEquals(10, qs.count { it.type == QuestionType.TR_TO_EN })
            assertEquals(10, qs.count { it.type == QuestionType.EN_TO_TR })
            assertEquals(10, qs.count { it.type == QuestionType.TYPING })
            assertEquals("Tüm çalışılan kelimeler sorulmalı", picked.map { it.id }.toSet(), qs.map { it.wordId }.toSet())
            qs.filter { !it.type.isTyped }.forEach { q ->
                assertEquals(4, q.options.size)
                assertEquals(4, q.options.toSet().size)
                assertTrue(q.correctIndex in 0..3)
            }
        }
    }

    @Test fun `cumle tamamlama sinavi yalnizca bosluk doldurma sorulari uretir`() {
        val gen = QuizGenerator(pool, Random(6))
        val withoutSentence = Word(99, "noexample", "örneksiz")
        val qs = gen.questionsForSentenceCompletion(pool.take(5) + withoutSentence)
        assertEquals(5, qs.size)
        assertTrue(qs.all { it.type == QuestionType.FILL_BLANK })
        assertTrue(qs.none { it.wordId == 99 })
        assertTrue(qs.all { QuizGenerator.BLANK in it.prompt && it.options.size == 4 && it.correctIndex in 0..3 })
    }

    @Test fun `dinle ve yaz sorusu ingilizceyi gostermez, yazma kurallari aynidir`() {
        val gen = QuizGenerator(pool, Random(4))
        val q = gen.question(pool[0], QuestionType.LISTENING)
        assertEquals("İptal Etmek, Kaldırmak", q.prompt)
        assertFalse("abolish" in q.prompt)
        assertEquals(listOf("abolish"), q.accepted)
        assertTrue(QuizRun(listOf(q)).answerTyped("Abolish ", 3).learned)
        assertFalse(QuizRun(listOf(q)).answerTyped("abolish", 4).learned)
        assertFalse(QuizRun(listOf(q)).answerTyped("", 3, hintExhausted = true).learned)
        // Yazma sınavında iki tür de gelir
        val types = (1..40).map { gen.randomQuestion(pool[0], QuestionType.TYPED).type }.toSet()
        assertEquals(QuestionType.TYPED.toSet(), types)
    }

    @Test fun `es anlamli kelime celdirici olarak gelmez`() {
        val gen = QuizGenerator(pool, Random(2))
        repeat(50) {
            val q = gen.question(pool[2], QuestionType.TR_TO_EN) // fridge = Buzdolabı
            assertFalse("refrigerator çeldirici olmamalı", "refrigerator" in q.options)
            val q2 = gen.question(pool[7], QuestionType.TR_TO_EN) // lorry = Kamyon
            assertFalse("truck" in q2.options)
        }
    }

    @Test fun `bosluk doldurma kelimeyi cumleden cikarir ve buyuk harfi korur`() {
        val gen = QuizGenerator(pool, Random(3))
        val q = gen.question(pool[4], QuestionType.FILL_BLANK)
        assertEquals("_____ the funds.", q.prompt)
        assertEquals("Allocate", q.options[q.correctIndex])
        assertTrue(q.options.all { it.first().isUpperCase() })
    }

    @Test fun `sik sirasi karisir`() {
        val gen = QuizGenerator(pool, Random(9))
        val positions = (1..40).map { gen.question(pool[0], QuestionType.EN_TO_TR).correctIndex }.toSet()
        assertTrue(positions.size > 1)
    }

    @Test fun `benzer sonekli kelime daha makul celdirici puani alir`() {
        val gen = QuizGenerator(pool, Random(1))
        val target = pool[5] // accumulate
        assertTrue(gen.score(target, pool[4], QuestionType.TR_TO_EN) > gen.score(target, pool[7], QuestionType.TR_TO_EN))
    }

    @Test fun `calisma quizinde ayni kelime art arda gelmez ve yinelenen girdiler tekillesir`() {
        val gen = QuizGenerator(pool, Random(7))
        val duplicated = pool.take(5) + pool.take(2)
        repeat(20) {
            val qs = gen.questionsForStudy(duplicated)
            assertEquals(QuizGenerator.STUDY_QUIZ_SIZE, qs.size)
            assertEquals(pool.take(5).map { it.id }.toSet(), qs.map { it.wordId }.toSet())
            assertTrue(qs.none { it.type == QuestionType.FILL_BLANK })
            for (i in 1 until qs.size) {
                assertFalse(
                    "soru ${i - 1} ve $i aynı kelime (${qs[i].wordId})",
                    qs[i].wordId == qs[i - 1].wordId,
                )
            }
        }
    }

    @Test fun `tekrar sorulan soruda onceki soru turu dislanir`() {
        val gen = QuizGenerator(pool, Random(3))
        repeat(30) {
            val q = gen.randomQuestion(pool[0], QuestionType.entries, excludeType = QuestionType.EN_TO_TR)
            assertFalse(q.type == QuestionType.EN_TO_TR)
        }
    }

    @Test fun `buyuk havuzda 30 kelimelik calisma quizi hizli ve tutarli uretilir`() {
        val bigPool = (1..2760).map { i ->
            Word(
                id = i,
                word = "sampleword$i",
                turkish = if (i % 2 == 0) "1) örnek anlam $i (not), yapmak" else "örnek kavram $i (ek)",
                exampleEn = "Researchers examine sampleword$i carefully in modern studies.",
                answerForm = "sampleword$i",
                partOfSpeech = if (i % 2 == 0) "verb" else "noun",
            )
        }
        val gen = QuizGenerator(bigPool, Random(13))
        for (studyCount in listOf(10, 15, 20, 25, 30)) {
            val qs = gen.questionsForStudy(bigPool.take(studyCount))
            assertEquals(QuizGenerator.STUDY_QUIZ_SIZE, qs.size)
            assertEquals(10, qs.count { it.type == QuestionType.TR_TO_EN })
            assertEquals(10, qs.count { it.type == QuestionType.EN_TO_TR })
            assertEquals(10, qs.count { it.type == QuestionType.TYPING })
            assertTrue(qs.none { it.type == QuestionType.FILL_BLANK })
            assertEquals(bigPool.take(studyCount).map { it.id }.toSet(), qs.map { it.wordId }.toSet())
            assertTrue(qs.filter { !it.type.isTyped }.all { it.options.size == 4 && it.options.toSet().size == 4 })
            for (i in 1 until qs.size) {
                assertFalse(qs[i].wordId == qs[i - 1].wordId)
            }
        }
    }
}
