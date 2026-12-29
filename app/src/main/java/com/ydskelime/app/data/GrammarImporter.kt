package com.ydskelime.app.data

import android.content.Context
import com.ydskelime.app.domain.GrammarEntry
import com.ydskelime.app.domain.GrammarExample
import com.ydskelime.app.domain.GrammarPattern
import com.ydskelime.app.domain.GrammarTopic
import com.ydskelime.app.domain.SentenceRole
import com.ydskelime.app.domain.SentenceSegment
import org.json.JSONArray
import org.json.JSONObject

/** assets/grammar_cards.json dosyasını ayrıştırır (Dispatchers.IO üzerinden okunup önbelleğe alınır). */
object GrammarImporter {
    fun readAsset(context: Context): String =
        context.assets.open("grammar_cards.json").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parse(json: String): List<GrammarTopic> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("topics") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GrammarTopic(
                id = o.getString("id"),
                order = o.getInt("order"),
                title = o.getString("title"),
                subtitle = o.optString("subtitle", ""),
                category = o.optString("category", "Genel"),
                summary = o.getString("summary"),
                keyPatterns = parsePatterns(o.optJSONArray("key_patterns")),
                explanation = o.optString("explanation", ""),
                keyHighlights = parseStrings(o.optJSONArray("key_highlights")),
                entries = parseEntries(o.optJSONArray("items")),
                intermediateExamples = parseExamples(o.optJSONArray("intermediate_examples")),
                ydsExamples = parseExamples(o.optJSONArray("yds_examples")),
                tactics = parseStrings(o.optJSONArray("tactics")),
                commonTraps = parseStrings(o.optJSONArray("common_traps")),
            )
        }.sortedBy { it.order }
    }

    private fun parsePatterns(arr: JSONArray?): List<GrammarPattern> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GrammarPattern(o.getString("pattern"), o.getString("meaning"))
        }
    }

    private fun parseEntries(arr: JSONArray?): List<GrammarEntry> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GrammarEntry(
                term = o.getString("term"),
                function = o.getString("function"),
                structure = o.getString("structure"),
                exampleEn = o.getString("example_en"),
                exampleTr = o.getString("example_tr"),
            )
        }
    }

    private fun parseExamples(arr: JSONArray?): List<GrammarExample> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GrammarExample(
                en = o.getString("en"),
                tr = o.getString("tr"),
                focus = o.optString("focus", ""),
                segments = parseSegments(o.optJSONArray("segments")),
            )
        }
    }

    private fun parseSegments(arr: JSONArray?): List<SentenceSegment> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SentenceSegment(
                text = o.getString("text"),
                role = SentenceRole.fromCode(o.optString("role", "plain")),
                label = o.optString("label", ""),
            )
        }
    }

    private fun parseStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.getString(it) }
    }
}
