package com.ydskelime.app.data.sync

import com.ydskelime.app.domain.SyncGrammarSnapshot
import com.ydskelime.app.domain.SyncUserStateSnapshot
import com.ydskelime.app.domain.SyncWordSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val displayName: String = "",
    val avatarUrl: String? = null,
)

data class SyncYdsExamSnapshot(
    val clientId: String,
    val createdAt: Long,
    val sizeName: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val scorePercent: Int,
    val answersJson: String,
)

data class SyncQuizResultSnapshot(
    val clientId: String,
    val kind: String,
    val finishedAt: Long,
    val correct: Int,
    val wrong: Int,
    val wrongWordIds: List<Int>,
)

data class SyncGrammarQuizResultSnapshot(
    val clientId: String,
    val category: String,
    val finishedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val scorePercent: Int,
)

data class CloudSyncBundle(
    val userState: SyncUserStateSnapshot?,
    val words: List<SyncWordSnapshot>,
    val grammar: List<SyncGrammarSnapshot>,
    val grammarQuizzes: List<SyncGrammarQuizResultSnapshot>,
    val ydsExams: List<SyncYdsExamSnapshot>,
    val quizResults: List<SyncQuizResultSnapshot>,
)

sealed interface AuthOutcome {
    data class Success(val session: AuthSession, val message: String? = null) : AuthOutcome
    data class Info(val message: String) : AuthOutcome
    data class Failure(val error: String) : AuthOutcome
}

/**
 * Ağır üçüncü taraf SDK veya Play Services gerektirmeyen hafif Supabase GoTrue + PostgREST istemcisi.
 * Tüm çağrılar Dispatchers.IO üzerinde yürür.
 */
class SupabaseSyncClient(
    private val baseUrl: String,
    private val anonKey: String,
) {
    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && anonKey.isNotBlank()

    private val cleanUrl: String get() = baseUrl.trimEnd('/')

    fun googleOAuthUrl(redirectTo: String): String =
        "$cleanUrl/auth/v1/authorize?provider=google&redirect_to=${URLEncoder.encode(redirectTo, "UTF-8")}"

    suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String): AuthOutcome = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext AuthOutcome.Failure("Supabase yapılandırması (SUPABASE_URL / SUPABASE_ANON_KEY) tanımlı değil.")
        val body = JSONObject()
            .put("provider", "google")
            .put("id_token", idToken)
            .apply { if (rawNonce.isNotBlank()) put("nonce", rawNonce) }
            .toString()
        val res = runCatching {
            http("POST", "$cleanUrl/auth/v1/token?grant_type=id_token", body, null)
        }.getOrElse {
            return@withContext AuthOutcome.Failure("İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edip tekrar deneyin.")
        }
        parseAuthResponse(res, isSignUp = false)
    }

    suspend fun signIn(email: String, password: String): AuthOutcome = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext AuthOutcome.Failure("Supabase yapılandırması (SUPABASE_URL / SUPABASE_ANON_KEY) tanımlı değil.")
        val body = JSONObject().put("email", email.trim()).put("password", password).toString()
        val res = runCatching {
            http("POST", "$cleanUrl/auth/v1/token?grant_type=password", body, null)
        }.getOrElse {
            return@withContext AuthOutcome.Failure("İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edin.")
        }
        parseAuthResponse(res, isSignUp = false)
    }

    suspend fun signUp(email: String, password: String): AuthOutcome = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext AuthOutcome.Failure("Supabase yapılandırması tanımlı değil.")
        val body = JSONObject().put("email", email.trim()).put("password", password).toString()
        val res = runCatching {
            http("POST", "$cleanUrl/auth/v1/signup", body, null)
        }.getOrElse {
            return@withContext AuthOutcome.Failure("İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edin.")
        }
        parseAuthResponse(res, isSignUp = true)
    }

    suspend fun resetPassword(email: String): AuthOutcome = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext AuthOutcome.Failure("Supabase yapılandırması tanımlı değil.")
        val body = JSONObject().put("email", email.trim()).toString()
        val res = runCatching {
            http("POST", "$cleanUrl/auth/v1/recover", body, null)
        }.getOrElse {
            return@withContext AuthOutcome.Failure("İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edin.")
        }
        if (res.code in 200..299) {
            AuthOutcome.Info("Şifre sıfırlama bağlantısı e-posta adresinize gönderildi.")
        } else {
            AuthOutcome.Failure(extractError(res.body, "Şifre sıfırlama isteği başarısız oldu."))
        }
    }

    suspend fun refreshSession(refreshToken: String): AuthSession? = withContext(Dispatchers.IO) {
        if (!isConfigured || refreshToken.isBlank()) return@withContext null
        val body = JSONObject().put("refresh_token", refreshToken).toString()
        val res = http("POST", "$cleanUrl/auth/v1/token?grant_type=refresh_token", body, null)
        when (val parsed = parseAuthResponse(res, isSignUp = false)) {
            is AuthOutcome.Success -> parsed.session
            else -> null
        }
    }

    suspend fun pullAll(session: AuthSession): Result<CloudSyncBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = URLEncoder.encode(session.userId, "UTF-8")
            val stateRes = restGet("sync_user_state?user_id=eq.$uid&select=*", session)
            val wordsRes = restGet("sync_word_progress?user_id=eq.$uid&select=*", session)
            val gramRes = restGet("sync_grammar_progress?user_id=eq.$uid&select=*", session)
            val gqRes = restGet("sync_grammar_quiz_results?user_id=eq.$uid&select=*", session)
            val ydsRes = restGet("sync_yds_exams?user_id=eq.$uid&select=*", session)
            val qrRes = restGet("sync_quiz_results?user_id=eq.$uid&select=*", session)

            CloudSyncBundle(
                userState = parseUserState(stateRes),
                words = parseWordList(wordsRes),
                grammar = parseGrammarList(gramRes),
                grammarQuizzes = parseGrammarQuizList(gqRes),
                ydsExams = parseYdsExamList(ydsRes),
                quizResults = parseQuizResultList(qrRes),
            )
        }
    }

    suspend fun pushBundle(session: AuthSession, bundle: CloudSyncBundle): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            bundle.userState?.let { st ->
                val obj = JSONObject()
                    .put("user_id", session.userId)
                    .put("next_group", st.nextGroup)
                    .put("studies_since_review", st.studiesSinceReview)
                    .put("pending_groups", JSONArray(st.pendingGroups))
                    .put("pending_user_words", JSONArray(st.pendingUserWords))
                    .put("completed_studies", st.completedStudies)
                    .put("total_answered", st.totalAnswered)
                    .put("total_correct", st.totalCorrect)
                    .put("last_daily_review", st.lastDailyReview ?: JSONObject.NULL)
                    .put("last_mandatory_exam_milestone", st.lastMandatoryExamMilestone)
                    .put("recent_exam_words", JSONArray(st.recentExamWords))
                    .put("recent_yds_items", JSONArray(st.recentYdsItems))
                    .put("theme", st.theme)
                    .put("translation_view", st.translationView)
                    .put("study_size", st.studySize)
                    .put("daily_goal", st.dailyGoal)
                    .put("reminders_on", st.remindersOn)
                    .put("reminder_times", JSONArray(st.reminderTimes))
                    .put("updated_at", toIso(st.updatedAt))
                if (st.resetAt > 0L) obj.put("reset_at", toIso(st.resetAt))
                restUpsert("sync_user_state?on_conflict=user_id", JSONArray().put(obj).toString(), session)
            }

            if (bundle.words.isNotEmpty()) {
                bundle.words.chunked(250).forEach { chunk ->
                    val arr = JSONArray()
                    for (w in chunk) {
                        arr.put(
                            JSONObject()
                                .put("user_id", session.userId)
                                .put("word_id", w.wordId)
                                .put("group_index", w.groupIndex)
                                .put("position", w.position)
                                .put("studied", w.studied)
                                .put("in_review_list", w.inReviewList)
                                .put("is_favorite", w.isFavorite)
                                .put("is_stuck", w.isStuck)
                                .put("times_correct", w.timesCorrect)
                                .put("times_wrong", w.timesWrong)
                                .put("last_reviewed_at", w.lastReviewedAt?.let(::toIso) ?: JSONObject.NULL)
                                .put("updated_at", toIso(w.updatedAt))
                        )
                    }
                    restUpsert("sync_word_progress?on_conflict=user_id,word_id", arr.toString(), session)
                }
            }

            if (bundle.grammar.isNotEmpty()) {
                val arr = JSONArray()
                for (g in bundle.grammar) {
                    arr.put(
                        JSONObject()
                            .put("user_id", session.userId)
                            .put("topic_id", g.topicId)
                            .put("category", g.category)
                            .put("completed", g.completed)
                            .put("completed_at", if (g.completedAt > 0L) toIso(g.completedAt) else JSONObject.NULL)
                            .put("review_count", g.reviewCount)
                            .put("updated_at", toIso(g.updatedAt))
                    )
                }
                restUpsert("sync_grammar_progress?on_conflict=user_id,topic_id", arr.toString(), session)
            }

            if (bundle.grammarQuizzes.isNotEmpty()) {
                val arr = JSONArray()
                for (gq in bundle.grammarQuizzes) {
                    arr.put(
                        JSONObject()
                            .put("user_id", session.userId)
                            .put("client_id", gq.clientId)
                            .put("category", gq.category)
                            .put("finished_at", toIso(gq.finishedAt))
                            .put("total_questions", gq.totalQuestions)
                            .put("correct_count", gq.correctCount)
                            .put("score_percent", gq.scorePercent)
                    )
                }
                restUpsert("sync_grammar_quiz_results?on_conflict=user_id,client_id", arr.toString(), session)
            }

            if (bundle.ydsExams.isNotEmpty()) {
                val arr = JSONArray()
                for (ex in bundle.ydsExams) {
                    arr.put(
                        JSONObject()
                            .put("user_id", session.userId)
                            .put("client_id", ex.clientId)
                            .put("created_at", toIso(ex.createdAt))
                            .put("size_name", ex.sizeName)
                            .put("total_questions", ex.totalQuestions)
                            .put("correct_count", ex.correctCount)
                            .put("wrong_count", ex.wrongCount)
                            .put("blank_count", ex.blankCount)
                            .put("score_percent", ex.scorePercent)
                            .put("answers_json", runCatching { JSONArray(ex.answersJson) }.getOrElse { JSONArray() })
                    )
                }
                restUpsert("sync_yds_exams?on_conflict=user_id,client_id", arr.toString(), session)
            }

            if (bundle.quizResults.isNotEmpty()) {
                val arr = JSONArray()
                for (qr in bundle.quizResults.take(100)) {
                    arr.put(
                        JSONObject()
                            .put("user_id", session.userId)
                            .put("client_id", qr.clientId)
                            .put("kind", qr.kind)
                            .put("finished_at", toIso(qr.finishedAt))
                            .put("correct", qr.correct)
                            .put("wrong", qr.wrong)
                            .put("wrong_word_ids", JSONArray(qr.wrongWordIds))
                    )
                }
                restUpsert("sync_quiz_results?on_conflict=user_id,client_id", arr.toString(), session)
            }
        }
    }

    /**
     * Kullanıcının buluttaki tüm çalışma, gramer, deneme ve quiz kayıtlarını siler;
     * sync_user_state satırını reset_at zaman damgasıyla sıfırlanmış duruma çeker.
     */
    suspend fun clearAllUserProgress(
        session: AuthSession,
        resetState: SyncUserStateSnapshot,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = URLEncoder.encode(session.userId, "UTF-8")
            restDelete("sync_word_progress?user_id=eq.$uid", session)
            restDelete("sync_grammar_progress?user_id=eq.$uid", session)
            restDelete("sync_grammar_quiz_results?user_id=eq.$uid", session)
            restDelete("sync_yds_exams?user_id=eq.$uid", session)
            restDelete("sync_quiz_results?user_id=eq.$uid", session)

            val obj = JSONObject()
                .put("user_id", session.userId)
                .put("next_group", 0)
                .put("studies_since_review", 0)
                .put("pending_groups", JSONArray())
                .put("pending_user_words", JSONArray())
                .put("completed_studies", 0)
                .put("total_answered", 0)
                .put("total_correct", 0)
                .put("last_daily_review", resetState.lastDailyReview ?: JSONObject.NULL)
                .put("last_mandatory_exam_milestone", 0)
                .put("recent_exam_words", JSONArray())
                .put("recent_yds_items", JSONArray())
                .put("theme", resetState.theme)
                .put("translation_view", resetState.translationView)
                .put("study_size", resetState.studySize)
                .put("daily_goal", resetState.dailyGoal)
                .put("reminders_on", resetState.remindersOn)
                .put("reminder_times", JSONArray(resetState.reminderTimes))
                .put("updated_at", toIso(resetState.updatedAt))
                .put("reset_at", toIso(resetState.resetAt))
            restUpsert("sync_user_state?on_conflict=user_id", JSONArray().put(obj).toString(), session)
        }
    }

    private fun restGet(path: String, session: AuthSession): JSONArray {
        val res = http("GET", "$cleanUrl/rest/v1/$path", null, session.accessToken)
        if (res.code !in 200..299) error("Bulut okuma hatası (${res.code}): ${res.body}")
        return if (res.body.trim().startsWith("[")) JSONArray(res.body) else JSONArray()
    }

    private fun restDelete(path: String, session: AuthSession) {
        val res = http("DELETE", "$cleanUrl/rest/v1/$path", null, session.accessToken)
        if (res.code !in 200..299) error("Bulut silme hatası (${res.code}): ${res.body}")
    }

    private fun restUpsert(path: String, jsonBody: String, session: AuthSession) {
        val res = http(
            "POST",
            "$cleanUrl/rest/v1/$path",
            jsonBody,
            session.accessToken,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
        )
        if (res.code !in 200..299) error("Bulut yazma hatası (${res.code}): ${res.body}")
    }

    private data class HttpResponse(val code: Int, val body: String)

    private fun http(
        method: String,
        urlStr: String,
        body: String?,
        bearerToken: String?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): HttpResponse {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Accept", "application/json")
            if (bearerToken != null) setRequestProperty("Authorization", "Bearer $bearerToken")
            if (body != null) {
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                doOutput = true
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            HttpResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseAuthResponse(res: HttpResponse, isSignUp: Boolean): AuthOutcome {
        if (res.code !in 200..299) {
            return AuthOutcome.Failure(extractError(res.body, "Giriş yapılamadı. Bilgilerinizi kontrol edin."))
        }
        return runCatching {
            val obj = JSONObject(res.body)
            val access = obj.optString("access_token", "")
            val refresh = obj.optString("refresh_token", "")
            val user = obj.optJSONObject("user")
            val uid = user?.optString("id", "").orEmpty()
            val mail = user?.optString("email", "").orEmpty()
            val meta = user?.optJSONObject("user_metadata")
            val displayName = meta?.optString("full_name", "")
                ?.ifBlank { meta.optString("name", "") }
                .orEmpty()
            val avatarUrl = meta?.optString("avatar_url", "")
                ?.ifBlank { meta.optString("picture", "") }
                ?.takeIf { it.isNotBlank() }
            if (access.isBlank() || uid.isBlank()) {
                if (isSignUp) {
                    AuthOutcome.Info("Kayıt oluşturuldu! E-posta kutunuzdaki doğrulama bağlantısına tıkladıktan sonra giriş yapabilirsiniz.")
                } else {
                    AuthOutcome.Failure("Oturum belirteci alınamadı.")
                }
            } else {
                AuthOutcome.Success(AuthSession(uid, mail, access, refresh, displayName, avatarUrl))
            }
        }.getOrElse {
            AuthOutcome.Failure("Sunucu yanıtı okunamadı.")
        }
    }

    private fun extractError(raw: String, fallback: String): String {
        val msg = runCatching {
            val o = JSONObject(raw)
            o.optString("msg").ifBlank {
                o.optString("error_description").ifBlank { o.optString("message") }
            }
        }.getOrDefault("")
        return when {
            msg.contains("Invalid login credentials", ignoreCase = true) -> "E-posta veya şifre hatalı."
            msg.contains("Email not confirmed", ignoreCase = true) -> "E-posta adresiniz henüz doğrulanmamış. Gelen kutunuzu kontrol edin."
            msg.contains("User already registered", ignoreCase = true) -> "Bu e-posta ile zaten bir hesap kayıtlı."
            msg.contains("Password should be", ignoreCase = true) -> "Şifre en az 6 karakter olmalıdır."
            msg.isNotBlank() -> msg
            else -> fallback
        }
    }

    private fun parseUserState(arr: JSONArray): SyncUserStateSnapshot? {
        if (arr.length() == 0) return null
        val o = arr.getJSONObject(0)
        return SyncUserStateSnapshot(
            nextGroup = o.optInt("next_group", 0),
            studiesSinceReview = o.optInt("studies_since_review", 0),
            pendingGroups = intArray(o.optJSONArray("pending_groups")),
            pendingUserWords = intArray(o.optJSONArray("pending_user_words")),
            completedStudies = o.optInt("completed_studies", 0),
            totalAnswered = o.optInt("total_answered", 0),
            totalCorrect = o.optInt("total_correct", 0),
            lastDailyReview = o.optString("last_daily_review").takeIf { it.isNotBlank() && it != "null" },
            lastMandatoryExamMilestone = o.optInt("last_mandatory_exam_milestone", 0),
            recentExamWords = intArray(o.optJSONArray("recent_exam_words")),
            recentYdsItems = strArray(o.optJSONArray("recent_yds_items")),
            theme = o.optString("theme", "SYSTEM"),
            translationView = o.optString("translation_view", "INTERLINEAR"),
            studySize = o.optInt("study_size", 10),
            dailyGoal = o.optInt("daily_goal", 10),
            remindersOn = o.optBoolean("reminders_on", false),
            reminderTimes = strArray(o.optJSONArray("reminder_times")),
            updatedAt = parseIso(o.optString("updated_at")),
            resetAt = parseIso(o.optString("reset_at")),
        )
    }

    private fun parseWordList(arr: JSONArray): List<SyncWordSnapshot> =
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SyncWordSnapshot(
                wordId = o.getInt("word_id"),
                groupIndex = o.optInt("group_index", -1),
                position = o.optInt("position", 0),
                studied = o.optBoolean("studied", false),
                inReviewList = o.optBoolean("in_review_list", false),
                isFavorite = o.optBoolean("is_favorite", false),
                isStuck = o.optBoolean("is_stuck", false),
                timesCorrect = o.optInt("times_correct", 0),
                timesWrong = o.optInt("times_wrong", 0),
                lastReviewedAt = parseIso(o.optString("last_reviewed_at")).takeIf { it > 0L },
                updatedAt = parseIso(o.optString("updated_at")),
            )
        }

    private fun parseGrammarList(arr: JSONArray): List<SyncGrammarSnapshot> =
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SyncGrammarSnapshot(
                topicId = o.getString("topic_id"),
                category = o.optString("category", ""),
                completed = o.optBoolean("completed", false),
                completedAt = parseIso(o.optString("completed_at")),
                reviewCount = o.optInt("review_count", 0),
                updatedAt = parseIso(o.optString("updated_at")),
            )
        }

    private fun parseGrammarQuizList(arr: JSONArray): List<SyncGrammarQuizResultSnapshot> =
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SyncGrammarQuizResultSnapshot(
                clientId = o.getString("client_id"),
                category = o.getString("category"),
                finishedAt = parseIso(o.optString("finished_at")),
                totalQuestions = o.optInt("total_questions", 0),
                correctCount = o.optInt("correct_count", 0),
                scorePercent = o.optInt("score_percent", 0),
            )
        }

    private fun parseYdsExamList(arr: JSONArray): List<SyncYdsExamSnapshot> =
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SyncYdsExamSnapshot(
                clientId = o.getString("client_id"),
                createdAt = parseIso(o.optString("created_at")),
                sizeName = o.optString("size_name", "MINI"),
                totalQuestions = o.optInt("total_questions", 0),
                correctCount = o.optInt("correct_count", 0),
                wrongCount = o.optInt("wrong_count", 0),
                blankCount = o.optInt("blank_count", 0),
                scorePercent = o.optInt("score_percent", 0),
                answersJson = o.optJSONArray("answers_json")?.toString() ?: "[]",
            )
        }

    private fun parseQuizResultList(arr: JSONArray): List<SyncQuizResultSnapshot> =
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SyncQuizResultSnapshot(
                clientId = o.getString("client_id"),
                kind = o.optString("kind", "STUDY"),
                finishedAt = parseIso(o.optString("finished_at")),
                correct = o.optInt("correct", 0),
                wrong = o.optInt("wrong", 0),
                wrongWordIds = intArray(o.optJSONArray("wrong_word_ids")),
            )
        }

    private fun intArray(a: JSONArray?): List<Int> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optInt(it) }

    private fun strArray(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }

    companion object {
        fun toIso(epochMs: Long): String {
            val ms = if (epochMs > 0L) epochMs else System.currentTimeMillis()
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date(ms))
        }

        fun parseIso(raw: String?): Long {
            if (raw.isNullOrBlank() || raw == "null") return 0L
            val trimmed = raw.trim()
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
            )
            for (p in patterns) {
                runCatching {
                    val sdf = SimpleDateFormat(p, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                    return sdf.parse(trimmed)?.time ?: 0L
                }
            }
            return 0L
        }
    }
}
