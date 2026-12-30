package com.ydskelime.app.data

import android.content.Context
import com.ydskelime.app.domain.GrammarQuizQuestion
import com.ydskelime.app.domain.GrammarQuizType
import org.json.JSONObject

/** assets/grammar_quizzes.json dosyasını IO üzerinde ayrıştırır (tamamen çevrimdışı). */
object GrammarQuizImporter {
    fun readAsset(context: Context): String =
        context.assets.open("grammar_quizzes.json").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parse(json: String): List<GrammarQuizQuestion> {
        val arr = JSONObject(json).optJSONArray("questions") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val opts = o.getJSONArray("options")
            GrammarQuizQuestion(
                id = o.getString("id"),
                category = o.getString("category"),
                grammarTopicId = o.getString("grammar_topic_id"),
                questionType = GrammarQuizType.fromCode(o.optString("question_type", "FILL_BLANK")),
                prompt = o.getString("prompt"),
                sentenceTr = o.optString("sentence_tr", ""),
                options = (0 until opts.length()).map { opts.getString(it) },
                correctIndex = o.getInt("correct_index"),
                explanation = o.getString("explanation"),
                tips = o.optString("tips", ""),
                passageTitle = o.optString("passage_title", ""),
                passageText = o.optString("passage_text", ""),
            )
        }
    }
}
