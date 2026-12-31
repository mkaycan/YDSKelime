package com.ydskelime.app.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * Yarım bırakılan YDS deneme sınavının cihaz içi taslak kaydı (Kaldığın Yerden Devam Et).
 */
data class YdsExamDraft(
    val size: YdsExamSize,
    val currentIndex: Int,
    val usedRecycledItems: Boolean,
    val sourceExamId: Long?,
    val questions: List<YdsQuestion>,
    /** Soru indeksi -> seçilen şık (-1: boş bırakıldı, 0..4: şık). */
    val selectedByIndex: Map<Int, Int>,
    val updatedAt: Long,
) {
    val totalQuestions: Int get() = questions.size
    val answeredCount: Int get() = selectedByIndex.size
    val progressPercent: Int
        get() = if (totalQuestions == 0) 0 else ((answeredCount * 100f) / totalQuestions).toInt().coerceIn(0, 100)

    companion object {
        fun encode(draft: YdsExamDraft): String {
            val root = JSONObject()
                .put("size", draft.size.name)
                .put("currentIndex", draft.currentIndex)
                .put("usedRecycledItems", draft.usedRecycledItems)
                .put("sourceExamId", draft.sourceExamId ?: JSONObject.NULL)
                .put("updatedAt", draft.updatedAt)

            val qArr = JSONArray()
            for (q in draft.questions) {
                qArr.put(
                    JSONObject()
                        .put("id", q.id)
                        .put("bankGroupId", q.bankGroupId)
                        .put("section", q.section.name)
                        .put("prompt", q.prompt)
                        .put("options", JSONArray(q.options))
                        .put("correctIndex", q.correctIndex)
                        .put("explanation", q.explanation)
                        .put("passageTitle", q.passageTitle ?: JSONObject.NULL)
                        .put("passageText", q.passageText ?: JSONObject.NULL)
                        .put("wordId", q.wordId ?: JSONObject.NULL)
                        .put("sentenceTr", q.sentenceTr)
                        .put("tips", q.tips)
                        .put("grammarTopicIds", JSONArray(q.grammarTopicIds))
                        .put("wordIds", JSONArray(q.wordIds))
                )
            }
            root.put("questions", qArr)

            val selObj = JSONObject()
            draft.selectedByIndex.forEach { (idx, sel) -> selObj.put(idx.toString(), sel) }
            root.put("selectedByIndex", selObj)
            return root.toString()
        }

        fun decode(raw: String?): YdsExamDraft? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val root = JSONObject(raw)
                val size = YdsExamSize.entries.firstOrNull { it.name == root.optString("size") }
                    ?: return null
                val qArr = root.optJSONArray("questions") ?: return null
                if (qArr.length() == 0) return null

                val questions = ArrayList<YdsQuestion>(qArr.length())
                for (i in 0 until qArr.length()) {
                    val o = qArr.getJSONObject(i)
                    val optsJson = o.getJSONArray("options")
                    val opts = (0 until optsJson.length()).map { optsJson.getString(it) }
                    val sec = YdsSection.entries.firstOrNull { it.name == o.optString("section") }
                        ?: YdsSection.CLOZE
                    val gArr = o.optJSONArray("grammarTopicIds")
                    val gIds = if (gArr == null) emptyList() else (0 until gArr.length()).mapNotNull {
                        gArr.optString(it).takeIf(String::isNotBlank)
                    }
                    val wArr = o.optJSONArray("wordIds")
                    val wIds = if (wArr == null) emptyList() else (0 until wArr.length()).map { wArr.optInt(it) }
                    questions += YdsQuestion(
                        id = o.getString("id"),
                        bankGroupId = o.optString("bankGroupId", o.getString("id")),
                        section = sec,
                        prompt = o.getString("prompt"),
                        options = opts,
                        correctIndex = o.getInt("correctIndex"),
                        explanation = o.optString("explanation", ""),
                        passageTitle = o.optString("passageTitle").takeIf { it.isNotBlank() && it != "null" },
                        passageText = o.optString("passageText").takeIf { it.isNotBlank() && it != "null" },
                        wordId = if (o.isNull("wordId")) null else o.optInt("wordId"),
                        sentenceTr = o.optString("sentenceTr", ""),
                        tips = o.optString("tips", ""),
                        grammarTopicIds = gIds,
                        wordIds = wIds,
                    )
                }

                val selMap = HashMap<Int, Int>()
                val selObj = root.optJSONObject("selectedByIndex")
                if (selObj != null) {
                    val keys = selObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        k.toIntOrNull()?.let { idx -> selMap[idx] = selObj.optInt(k, -1) }
                    }
                }

                YdsExamDraft(
                    size = size,
                    currentIndex = root.optInt("currentIndex", 0).coerceIn(0, questions.lastIndex),
                    usedRecycledItems = root.optBoolean("usedRecycledItems", false),
                    sourceExamId = if (root.isNull("sourceExamId")) null else root.optLong("sourceExamId"),
                    questions = questions,
                    selectedByIndex = selMap,
                    updatedAt = root.optLong("updatedAt", 0L),
                )
            }.getOrNull()
        }
    }
}
