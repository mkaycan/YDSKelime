package com.ydskelime.app.data

import android.content.Context
import com.ydskelime.app.domain.YdsBank
import com.ydskelime.app.domain.YdsBankItem
import com.ydskelime.app.domain.YdsPassage
import org.json.JSONArray
import org.json.JSONObject

/** assets/yds_exam.json dosyasını ayrıştırır (yalnızca IO iş parçacığında çağrılır). */
object YdsExamImporter {
    fun readAsset(context: Context): String =
        context.assets.open("yds_exam.json").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parse(json: String): YdsBank {
        val root = JSONObject(json)
        val prepConj = parseItems(root.optJSONArray("prep_conj"))
        val restatement = parseItems(root.optJSONArray("restatement"))
        val passages = parsePassages(root.optJSONArray("passages"))
        return YdsBank(prepConj, restatement, passages)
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
