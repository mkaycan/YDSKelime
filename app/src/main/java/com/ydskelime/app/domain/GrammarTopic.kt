package com.ydskelime.app.domain

/** Gramer kartındaki hızlı kalıp/formül satırı. */
data class GrammarPattern(
    val pattern: String,
    val meaning: String,
)

/** YDS sınav mantığına uygun akademik örnek cümle ve Türkçe karşılığı. */
data class GrammarExample(
    val en: String,
    val tr: String,
    val focus: String = "",
)

/** Çevrimdışı YDS Gramer özet kartı (hafızada kalıcı özet + örnekler + sınav taktikleri). */
data class GrammarTopic(
    val id: String,
    val order: Int,
    val title: String,
    val subtitle: String,
    val category: String,
    val summary: String,
    val keyPatterns: List<GrammarPattern>,
    val examples: List<GrammarExample>,
    val tactics: List<String>,
    val commonTraps: List<String>,
    val sources: List<String>,
)
