package com.ydskelime.app.domain

object Grouping {
    /** Bir çalışmadaki kelime sayısı için seçenekler (Ayarlar). */
    val SIZES = listOf(10, 15, 20, 25, 30)
    const val DEFAULT_SIZE = 10

    /**
     * Sıralı kelime kimliklerini, sırayı bozmadan [size]'lık gruplara böler.
     * Sonuç veritabanına bir kez yazılır; uygulama yeniden açıldığında tekrar çağrılmaz.
     */
    fun intoGroups(ids: List<Int>, size: Int = DEFAULT_SIZE): List<List<Int>> {
        require(size > 0)
        return ids.chunked(size)
    }

    /** [count] kelimelik bir seçimin çalışma boyları; son grup küçük olabilir. */
    fun sizes(count: Int, size: Int): List<Int> = intoGroups(List(count) { it }, size).map { it.size }

    /** wordId -> (grup, gruptaki sıra) eşlemesi. */
    fun assignments(groups: List<List<Int>>): Map<Int, Pair<Int, Int>> {
        val map = HashMap<Int, Pair<Int, Int>>()
        groups.forEachIndexed { g, list -> list.forEachIndexed { p, id -> map[id] = g to p } }
        return map
    }
}
