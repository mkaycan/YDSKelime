package com.ydskelime.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kelime birleştirme: tekrar tespiti ve ilerlemenin korunması. */
class ContentSyncTest {
    private fun raw(id: Int, word: String = "w$id") =
        WordImporter.Raw(id, word, "anlam$id", exampleEn = "A $word here.", exampleTr = "tr", glosses = "a=bir", grammarNote = "not", frequencyRank = 101 - id)

    private fun old(id: Int, group: Int, studied: Boolean = false, word: String = "w$id") = WordEntity(
        id, word, "ESKİ $id", "", "A $word here.", "tr", word, null, "🙂", false, group, id % 10,
        studied = studied, inReviewList = studied && id % 2 == 0, timesCorrect = id,
    )

    @Test fun `ilk kurulumda tum kelimeler 10'luk gruplara dagilir`() {
        val plan = ContentSync.plan(emptyList(), (1..25).map { raw(it) }, 0)
        assertEquals(3, plan.groupCount)
        assertEquals(25, plan.added)
        assertEquals(listOf(10, 10, 5), (0..2).map { g -> plan.words.count { it.groupIndex == g } })
    }

    @Test fun `calisilmis gruplar degismez, calisilmamislar sikliga gore siralanir`() {
        val existing = (0 until 24).map { old(it + 1, it / 10, studied = it < 10) }   // gruplar 10, 10, 4
        val plan = ContentSync.plan(existing, (1..60).map { raw(it) }, nextGroup = 1)
        assertEquals(60, plan.words.size)
        assertEquals(36, plan.added)
        val after = plan.words.associateBy { it.id }
        existing.filter { it.studied }.forEach { e ->
            val a = after.getValue(e.id)
            assertEquals(e.groupIndex to e.position, a.groupIndex to a.position)
            assertTrue(a.studied)
            assertEquals(e.inReviewList, a.inReviewList)
            assertEquals(e.timesCorrect, a.timesCorrect)
        }
        val open = plan.words.filter { !it.studied }
        assertTrue(open.all { it.groupIndex in 1 until plan.groupCount })
        assertEquals(6, plan.groupCount)
        assertTrue((1..5).all { g -> open.count { it.groupIndex == g } == 10 })
        // raw(): id büyüdükçe daha sık (sıra numarası küçük) → sıra 60, 59, … 11
        assertEquals((60 downTo 11).toList(), open.sortedBy { it.groupIndex * 10 + it.position }.map { it.id })
        assertTrue(plan.words.all { it.frequencyRank == 101 - it.id })
    }

    @Test fun `ilerleme korunur, karsilik guncellenir, eksik alanlar dolar`() {
        val e = old(1, 0).copy(exampleTr = "", emoji = null)
        val a = ContentSync.plan(listOf(e), listOf(raw(1).copy(emoji = "⭐")), 0).words.single()
        assertEquals("anlam1", a.turkish)
        assertEquals("tr", a.exampleTr)
        assertEquals("⭐", a.emoji)
        assertEquals("a=bir", a.exampleGlosses)
        assertEquals("not", a.grammarNote)
        assertEquals(1, a.timesCorrect)
    }

    @Test fun `duzeltilen yazim okunusuyla gelir, kullanici kelimesi degismez`() {
        val pool = old(1, 0, studied = true, word = "turn back on").copy(pronunciation = "törn bek an", isFavorite = true)
        val mine = old(WordEntity.FIRST_USER_ID, WordEntity.NO_GROUP, word = "benim").copy(isUser = true)
        val fixed = raw(1, "turn one's back on").copy(pronunciation = "törn wanz bek an")
        val a = ContentSync.plan(listOf(pool, mine), listOf(fixed), 1).words.single()   // kullanıcı kaydı yazılmaz
        assertEquals(listOf("turn one's back on", "törn wanz bek an", "anlam1"), listOf(a.word, a.pronunciation, a.turkish))
        assertTrue(a.studied && a.isFavorite)
        assertEquals(pool.groupIndex to pool.position, a.groupIndex to a.position)
    }

    @Test fun `bos okunus doldurulur, dolu okunus degismez`() {
        val existing = listOf(old(1, 0), old(2, 0).copy(pronunciation = "Eboliş"))
        val raw = listOf(raw(1).copy(pronunciation = "yeni bir"), raw(2).copy(pronunciation = "yeni iki"))
        val a = ContentSync.plan(existing, raw, 0).words.associate { it.id to it.pronunciation }
        assertEquals(mapOf(1 to "yeni bir", 2 to "Eboliş"), a)
    }

    @Test fun `ayni yazimdaki kelime ikinci kez eklenmez`() {
        val user = old(WordEntity.FIRST_USER_ID, WordEntity.NO_GROUP, word = " Zeal").copy(isUser = true)
        val plan = ContentSync.plan(listOf(old(1, 0), user), listOf(raw(1), raw(2, "zeal"), raw(3)), 0)
        assertEquals(1, plan.added)
        assertEquals(setOf(1, 3), plan.words.map { it.id }.toSet())   // kullanıcı kaydına dokunulmaz
    }
}
