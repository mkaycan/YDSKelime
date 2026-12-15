package com.ydskelime.app.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Günün bir saati. Metin biçimi "08:30"dur; ayarlarda da böyle saklanır. */
data class ReminderTime(val hour: Int, val minute: Int) : Comparable<ReminderTime> {
    init {
        require(hour in 0..23 && minute in 0..59)
    }

    override fun compareTo(other: ReminderTime) = compareValuesBy(this, other, { it.hour }, { it.minute })
    override fun toString() = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    /** [now]'dan sonraki ilk tetik zamanı: saat bugün geçtiyse (ya da tam şu ansa) ertesi gün. */
    fun nextTrigger(now: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        // 24 saat eklemek yerine gün artırılır; yaz/kış saati geçişinde de aynı saatte çalar.
        if (c.timeInMillis <= now) c.add(Calendar.DATE, 1)
        return c.timeInMillis
    }

    companion object {
        fun parse(text: String): ReminderTime? {
            val (h, m) = text.trim().split(':').takeIf { it.size == 2 } ?: return null
            return runCatching { ReminderTime(h.toInt(), m.toInt()) }.getOrNull()
        }
    }
}

/** Hatırlatma saatleri (sıralı, tekrarsız, en fazla [MAX]) ve açık/kapalı durumu. */
data class ReminderSettings(val times: List<ReminderTime> = emptyList(), val enabled: Boolean = false) {
    /** Alarm kurulacak saatler. */
    val active: List<ReminderTime> get() = if (enabled) times else emptyList()
    val canAdd: Boolean get() = times.size < MAX

    /** İlk saat eklenince bildirimler de açılır; sonrakiler açık/kapalı durumunu değiştirmez. */
    fun add(t: ReminderTime): ReminderSettings =
        if (!canAdd || t in times) this else ReminderSettings((times + t).sorted(), enabled || times.isEmpty())

    fun replace(old: ReminderTime, new: ReminderTime): ReminderSettings =
        if (old !in times) this else copy(times = (times - old + new).distinct().sorted())

    /** Son saat silinince bildirimler kapanır. */
    fun remove(t: ReminderTime): ReminderSettings = (times - t).let { ReminderSettings(it, enabled && it.isNotEmpty()) }

    fun turn(on: Boolean): ReminderSettings = copy(enabled = on && times.isNotEmpty())

    fun encodeTimes(): String = times.joinToString(",")

    companion object {
        const val MAX = 3

        fun decodeTimes(text: String?): List<ReminderTime> =
            text.orEmpty().split(',').mapNotNull(ReminderTime::parse).distinct().sorted().take(MAX)
    }
}
