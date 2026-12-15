package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class WordSearchTest {
    private val words = listOf(
        Word(1, "improve", "geliştirmek", studied = true, isFavorite = true),
        Word(2, "decline", "azalmak; reddetmek", studied = true, inReviewList = true),
        Word(3, "angry", "kızgın", isStuck = true),
        Word(4, "look for", "aramak"),
        Word(5, "reimprove", "yeniden geliştirmek"),
        Word(1_000_000, "zzmine", "İstanbul'a ait", isUser = true),
    )
    private val search = WordSearch(words)
    private fun ids(q: String, f: WordFilter = WordFilter()) = search.find(q, f).map { it.id }

    @Test fun `ingilizce ve turkce arar, buyuk kucuk harf ve bosluk onemsiz`() {
        assertEquals(listOf(1, 5), ids("  IMPROVE "))
        assertEquals(listOf(1, 5), ids("İmprove"))
        assertEquals(listOf(3), ids("KIZGIN"))
        assertEquals(listOf(3), ids("kızgın"))
        assertEquals(listOf(2), ids("redd"))
        assertEquals(listOf(4), ids("Look   For"))
        assertEquals("kullanıcının kelimesi", listOf(1_000_000), ids("istanbul"))
        assertTrue(ids("bulunmayan").isEmpty())
    }

    @Test fun `bos sorgu hepsini alfabetik verir, aranan metinle baslayan once gelir`() {
        assertEquals(listOf(3, 2, 1, 4, 5, 1_000_000), ids("  "))
        assertEquals(listOf(1, 5), ids("geliştirmek"))
    }

    @Test fun `filtreler birlikte uygulanir`() {
        assertEquals(listOf(2, 1), ids("", WordFilter(studied = true)))
        assertEquals(listOf(3, 4, 5, 1_000_000), ids("", WordFilter(studied = false)))
        assertEquals(listOf(1), ids("", WordFilter(favorite = true)))
        assertEquals(listOf(3), ids("", WordFilter(stuck = true)))
        assertEquals(listOf(2), ids("", WordFilter(wrong = true)))
        assertTrue(ids("", WordFilter(studied = false, favorite = true)).isEmpty())
        assertTrue(ids("improve", WordFilter(wrong = true)).isEmpty())
    }

    @Test fun `secim calisma boyutuna bolunur, son grup kucuk kalir`() {
        assertEquals(listOf(10, 10, 3), Grouping.sizes(23, 10))
        assertEquals(listOf(15, 8), Grouping.sizes(23, 15))
        assertEquals(listOf(4), Grouping.sizes(4, 30))
        assertEquals(listOf(25, 25), Grouping.sizes(50, 25))
    }
}

class ReminderRulesTest {
    private val zone = TimeZone.getTimeZone("Europe/Istanbul")
    private fun at(s: String, z: TimeZone = zone) =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).apply { timeZone = z }.parse(s)!!.time

    @Test fun `saat gelmediyse bugun, gectiyse ya da tam simdiyse yarin`() {
        val t = ReminderTime(8, 30)
        assertEquals(at("2026-12-14 08:30:00"), t.nextTrigger(at("2026-12-14 08:29:59"), zone))
        assertEquals(at("2026-12-15 08:30:00"), t.nextTrigger(at("2026-12-14 08:30:00"), zone))
        assertEquals(at("2026-12-15 08:30:00"), t.nextTrigger(at("2026-12-14 21:00:00"), zone))
        assertEquals("yıl sonu", at("2027-01-01 08:30:00"), t.nextTrigger(at("2026-12-31 09:00:00"), zone))
        assertEquals(at("2026-12-15 00:00:00"), ReminderTime(0, 0).nextTrigger(at("2026-12-14 23:59:00"), zone))
    }

    @Test fun `yaz saati gecisinde de ayni saatte calar`() {
        val berlin = TimeZone.getTimeZone("Europe/Berlin")   // 29.03.2026 gecesi saatler 1 ileri alınır
        assertEquals(
            at("2026-03-29 08:30:00", berlin), ReminderTime(8, 30).nextTrigger(at("2026-03-28 09:00:00", berlin), berlin),
        )
    }

    @Test fun `en fazla uc saat, sirali ve tekrarsiz`() {
        val a = ReminderTime(20, 0); val b = ReminderTime(8, 30); val c = ReminderTime(12, 5)
        val r = ReminderSettings().add(a).add(b).add(b).add(c).add(ReminderTime(23, 0))
        assertEquals(listOf(b, c, a), r.times)
        assertTrue(r.enabled)
        assertEquals("08:30,12:05,20:00", r.encodeTimes())
        assertEquals(r.times, ReminderSettings.decodeTimes(r.encodeTimes()))
        assertEquals(listOf(b), ReminderSettings.decodeTimes("25:00,x,08:30,,9"))
        assertNull(ReminderTime.parse("08:60"))
        assertEquals(listOf(b, c, ReminderTime(21, 0)), r.replace(a, ReminderTime(21, 0)).times)
    }

    @Test fun `kapaliyken alarm yok, son saat silinince kapanir`() {
        val r = ReminderSettings().add(ReminderTime(8, 0)).add(ReminderTime(9, 0))
        assertTrue(r.turn(false).active.isEmpty())
        assertEquals("kapalıyken eklemek açmaz", false, r.turn(false).add(ReminderTime(10, 0)).enabled)
        assertEquals(ReminderSettings(), r.remove(ReminderTime(8, 0)).remove(ReminderTime(9, 0)))
        assertEquals(ReminderSettings(), ReminderSettings().turn(true))
    }
}
