package com.ydskelime.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Android Room veritabanı ile Web/Supabase uygulamasının (cross-platform/src/lib/migration.ts)
 * birebir ortak JSON yedek/eşitleme biçimi.
 */
object BackupCodec {
    const val FORMAT_VERSION = 1

    data class Snapshot(
        val words: List<WordRecord>,
        val appState: AppStateRecord?,
        val userStudies: List<UserStudyEntity>,
        val userStudyWords: List<UserStudyWordEntity>,
    )

    data class WordRecord(
        val id: Int?,
        val word: String,
        val turkish: String,
        val pronunciation: String,
        val exampleEn: String,
        val exampleTr: String,
        val answerForm: String,
        val exampleGlosses: String,
        val grammarNote: String,
        val partOfSpeech: String,
        val frequencyRank: Int,
        val usageFunction: String,
        val usageReason: String,
        val synonyms: String = "",
        val emoji: String?,
        val groupIndex: Int,
        val position: Int,
        val studied: Boolean,
        val inReviewList: Boolean,
        val isFavorite: Boolean,
        val isStuck: Boolean,
        val isUser: Boolean,
        val timesCorrect: Int,
        val timesWrong: Int,
    )

    data class AppStateRecord(
        val nextGroup: Int,
        val studiesSinceReview: Int,
        val completedStudies: Int,
        val totalAnswered: Int,
        val totalCorrect: Int,
        val lastDailyReview: String?,
        val studySize: Int?,
    )

    data class ImportSummary(
        val userWordsAdded: Int,
        val progressMerged: Int,
        val studiesAdded: Int,
    )

    fun encode(
        words: List<WordEntity>,
        state: AppStateEntity?,
        studies: List<UserStudyEntity>,
        studyWords: List<UserStudyWordEntity>,
        studySize: Int,
        exportedAtIso: String,
    ): String {
        val root = JSONObject()
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", exportedAtIso)

        val wordsArr = JSONArray()
        words.filter {
            it.isUser || it.studied || it.inReviewList || it.isFavorite || it.isStuck ||
                it.timesCorrect > 0 || it.timesWrong > 0
        }.forEach { w ->
            wordsArr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("word", w.word)
                    put("turkish", w.turkish)
                    put("pronunciation", w.pronunciation)
                    put("exampleEn", w.exampleEn)
                    put("exampleTr", w.exampleTr)
                    put("answerForm", w.answerForm)
                    put("exampleGlosses", w.exampleGlosses)
                    put("grammarNote", w.grammarNote)
                    put("partOfSpeech", w.partOfSpeech)
                    put("frequencyRank", w.frequencyRank)
                    put("usageFunction", w.usageFunction)
                    put("usageReason", w.usageReason)
                    put("synonyms", w.synonyms)
                    if (w.emoji != null) put("emoji", w.emoji)
                    put("groupIndex", w.groupIndex)
                    put("position", w.position)
                    put("studied", w.studied)
                    put("inReviewList", w.inReviewList)
                    put("isFavorite", w.isFavorite)
                    put("isStuck", w.isStuck)
                    put("isUser", w.isUser)
                    put("timesCorrect", w.timesCorrect)
                    put("timesWrong", w.timesWrong)
                }
            )
        }
        root.put("words", wordsArr)

        if (state != null) {
            root.put(
                "app_state",
                JSONObject().apply {
                    put("nextGroup", state.nextGroup)
                    put("studiesSinceReview", state.studiesSinceReview)
                    put("completedStudies", state.completedStudies)
                    put("totalAnswered", state.totalAnswered)
                    put("totalCorrect", state.totalCorrect)
                    if (state.lastDailyReview != null) put("lastDailyReview", state.lastDailyReview)
                    put("studySize", studySize)
                }
            )
        }

        val studiesArr = JSONArray()
        studies.forEach { s ->
            studiesArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("createdAt", s.createdAt)
                }
            )
        }
        root.put("user_studies", studiesArr)

        val studyWordsArr = JSONArray()
        studyWords.forEach { sw ->
            studyWordsArr.put(
                JSONObject().apply {
                    put("studyId", sw.studyId)
                    put("wordId", sw.wordId)
                    put("position", sw.position)
                    put("done", sw.done)
                }
            )
        }
        root.put("user_study_words", studyWordsArr)

        return root.toString(2)
    }

    fun decode(json: String): Snapshot {
        val trimmed = json.trim()
        require(trimmed.isNotEmpty()) { "Yedek dosyası boş." }
        val wordsArr: JSONArray
        var stateObj: JSONObject? = null
        var studiesArr: JSONArray? = null
        var studyWordsArr: JSONArray? = null

        if (trimmed.startsWith("[")) {
            wordsArr = JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            wordsArr = root.optJSONArray("words") ?: JSONArray()
            stateObj = root.optJSONObject("app_state")
            studiesArr = root.optJSONArray("user_studies")
            studyWordsArr = root.optJSONArray("user_study_words")
        }

        val words = ArrayList<WordRecord>(wordsArr.length())
        for (i in 0 until wordsArr.length()) {
            val o = wordsArr.optJSONObject(i) ?: continue
            val word = o.optString("word", "").trim()
            val turkish = o.optString("turkish", "").trim()
            if (word.isEmpty() || turkish.isEmpty()) continue
            val id = if (o.has("id") && !o.isNull("id")) o.optInt("id") else null
            words += WordRecord(
                id = id,
                word = word,
                turkish = turkish,
                pronunciation = str(o, "pronunciation", "pronunciation_tr"),
                exampleEn = str(o, "exampleEn", "example_en"),
                exampleTr = str(o, "exampleTr", "example_tr"),
                answerForm = str(o, "answerForm", "answer_form").ifBlank { word },
                exampleGlosses = str(o, "exampleGlosses", "example_glosses"),
                grammarNote = str(o, "grammarNote", "grammar_note"),
                partOfSpeech = str(o, "partOfSpeech", "part_of_speech"),
                frequencyRank = intVal(o, "frequencyRank", "frequency_rank", 0),
                usageFunction = str(o, "usageFunction", "usage_function"),
                usageReason = str(o, "usageReason", "usage_reason"),
                synonyms = str(o, "synonyms", "synonyms"),
                emoji = if (o.isNull("emoji")) null else o.optString("emoji").takeIf { it.isNotBlank() },
                groupIndex = intVal(o, "groupIndex", "group_index", WordEntity.NO_GROUP),
                position = intVal(o, "position", "position", 0),
                studied = boolVal(o, "studied", "studied"),
                inReviewList = boolVal(o, "inReviewList", "in_review_list"),
                isFavorite = boolVal(o, "isFavorite", "is_favorite"),
                isStuck = boolVal(o, "isStuck", "is_stuck"),
                isUser = boolVal(o, "isUser", "is_user") || (id != null && id >= WordEntity.FIRST_USER_ID),
                timesCorrect = intVal(o, "timesCorrect", "times_correct", 0).coerceAtLeast(0),
                timesWrong = intVal(o, "timesWrong", "times_wrong", 0).coerceAtLeast(0),
            )
        }

        val state = stateObj?.let { s ->
            AppStateRecord(
                nextGroup = intVal(s, "nextGroup", "next_group", 0).coerceAtLeast(0),
                studiesSinceReview = intVal(s, "studiesSinceReview", "studies_since_review", 0).coerceAtLeast(0),
                completedStudies = intVal(s, "completedStudies", "completed_studies", 0).coerceAtLeast(0),
                totalAnswered = intVal(s, "totalAnswered", "total_answered", 0).coerceAtLeast(0),
                totalCorrect = intVal(s, "totalCorrect", "total_correct", 0).coerceAtLeast(0),
                lastDailyReview = str(s, "lastDailyReview", "last_daily_review").takeIf { it.isNotBlank() },
                studySize = intVal(s, "studySize", "study_size", 0).takeIf { it > 0 },
            )
        }

        val studies = ArrayList<UserStudyEntity>()
        if (studiesArr != null) {
            for (i in 0 until studiesArr.length()) {
                val o = studiesArr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                studies += UserStudyEntity(
                    id = o.optLong("id", 0L),
                    name = name,
                    createdAt = o.optLong("createdAt", o.optLong("created_at", System.currentTimeMillis())),
                )
            }
        }

        val studyWords = ArrayList<UserStudyWordEntity>()
        if (studyWordsArr != null) {
            for (i in 0 until studyWordsArr.length()) {
                val o = studyWordsArr.optJSONObject(i) ?: continue
                val sid = o.optLong("studyId", o.optLong("study_id", -1L))
                val wid = o.optInt("wordId", o.optInt("word_id", -1))
                if (sid <= 0 || wid <= 0) continue
                studyWords += UserStudyWordEntity(
                    studyId = sid,
                    wordId = wid,
                    position = o.optInt("position", 0).coerceAtLeast(0),
                    done = boolVal(o, "done", "done"),
                )
            }
        }

        return Snapshot(words, state, studies, studyWords)
    }

    private fun str(o: JSONObject, a: String, b: String): String {
        if (o.has(a) && !o.isNull(a)) return o.optString(a, "")
        if (o.has(b) && !o.isNull(b)) return o.optString(b, "")
        return ""
    }

    private fun intVal(o: JSONObject, a: String, b: String, default: Int): Int {
        if (o.has(a) && !o.isNull(a)) return o.optInt(a, default)
        if (o.has(b) && !o.isNull(b)) return o.optInt(b, default)
        return default
    }

    private fun boolVal(o: JSONObject, a: String, b: String): Boolean {
        val raw = when {
            o.has(a) && !o.isNull(a) -> o.opt(a)
            o.has(b) && !o.isNull(b) -> o.opt(b)
            else -> null
        }
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            is String -> raw.equals("true", ignoreCase = true) || raw == "1"
            else -> false
        }
    }
}
