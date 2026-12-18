package com.ydskelime.app.data

import android.content.Context
import com.ydskelime.app.domain.YdsBank
import com.ydskelime.app.domain.YdsBankItem
import com.ydskelime.app.domain.YdsPassage
import org.json.JSONArray
import org.json.JSONObject

/** assets/yds_exam.json dosyasını ayrıştırır ve şık listelerini JSON olarak kodlar/çözer (IO üzerinde). */
object YdsExamImporter {
    fun readAsset(context: Context): String =
        context.assets.open("yds_exam.json").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parse(json: String): YdsBank {
        val root = JSONObject(json)
        return YdsBank(
            cloze = parseItems(root.optJSONArray("cloze")),
            prepConj = parseItems(root.optJSONArray("prep_conj")),
            translation = parseItems(root.optJSONArray("translation")),
            restatement = parseItems(root.optJSONArray("restatement")),
            passages = parsePassages(root.optJSONArray("passages")),
        )
    }

    fun encodeOptions(options: List<String>): String =
        JSONArray().apply { options.forEach { put(it) } }.toString()

    fun decodeOptions(json: String): List<String> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getString(it) }
    }

    private fun parseItems(arr: JSONArray?): List<YdsBankItem> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i -> parseItem(arr.getJSONObject(i)) }
    }

    private fun parseItem(o: JSONObject): YdsBankItem {
        val optsArr = o.getJSONArray("options")
        val options = (0 until optsArr.length()).map { optsArr.getString(it) }
        val widsArr = o.optJSONArray("word_ids")
        val wordIds = if (widsArr != null) (0 until widsArr.length()).map { widsArr.getInt(it) } else emptyList()
        return YdsBankItem(
            id = o.getString("id"),
            prompt = o.getString("prompt"),
            options = options,
            correctIndex = o.getInt("correct_index"),
            explanation = o.getString("explanation"),
            wordIds = wordIds,
        )
    }

    private fun parsePassages(arr: JSONArray?): List<YdsPassage> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val widsArr = o.optJSONArray("word_ids")
            val wordIds = if (widsArr != null) (0 until widsArr.length()).map { widsArr.getInt(it) } else emptyList()
            YdsPassage(
                id = o.getString("id"),
                title = o.getString("title"),
                text = o.getString("text"),
                wordIds = wordIds,
                questions = parseItems(o.getJSONArray("questions")),
            )
        }
    }
}
