package com.ydskelime.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.room.withTransaction
import com.ydskelime.app.BuildConfig
import com.ydskelime.app.data.AppDatabase
import com.ydskelime.app.data.AppStateEntity
import com.ydskelime.app.data.GrammarProgressEntity
import com.ydskelime.app.data.GrammarQuizResultEntity
import com.ydskelime.app.data.QuizResultEntity
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.data.TranslationViewMode
import com.ydskelime.app.data.YdsExamEntity
import com.ydskelime.app.data.YdsExamQuestionEntity
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.ReminderSettings
import com.ydskelime.app.domain.SyncGrammarSnapshot
import com.ydskelime.app.domain.SyncMerger
import com.ydskelime.app.domain.SyncUserStateSnapshot
import com.ydskelime.app.domain.SyncWordSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SyncUiState(
    val configured: Boolean = false,
    val signedIn: Boolean = false,
    val email: String? = null,
    val isOnline: Boolean = true,
    val syncing: Boolean = false,
    val pendingChanges: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val statusNote: String? = null,
    val lastError: String? = null,
)

/**
 * Çevrimdışı öncelikli (Offline-First) arka plan senkronizasyon yöneticisi.
 * - Tüm yerel işlemler önce Room + DataStore'a yazılır.
 * - Oturum açık ve ağ varsa Dispatchers.IO üzerinde çift yönlü birleştirme (merge) yapılır.
 * - Bağlantı koptuğunda değişiklikler işaretlenir; internet gelince otomatik gönderilir.
 */
class CloudSyncManager(
    context: Context,
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val client: SupabaseSyncClient = SupabaseSyncClient(
        BuildConfig.SUPABASE_URL,
        BuildConfig.SUPABASE_ANON_KEY,
    ),
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("yds_cloud_sync_v1", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var scheduledJob: Job? = null

    private val _uiState = MutableStateFlow(
        SyncUiState(
            configured = client.isConfigured,
            signedIn = loadSession() != null,
            email = loadSession()?.email,
            isOnline = checkOnline(),
            lastSyncedAt = prefs.getLong(KEY_LAST_SYNCED, 0L),
        ),
    )
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    init {
        registerNetworkObserver()
    }

    fun googleOAuthUrl(): String? =
        if (client.isConfigured) client.googleOAuthUrl("ydskelime://auth-callback") else null

    suspend fun signIn(email: String, password: String): AuthOutcome {
        val outcome = client.signIn(email, password)
        if (outcome is AuthOutcome.Success) {
            saveSession(outcome.session)
            _uiState.update {
                it.copy(
                    signedIn = true,
                    email = outcome.session.email,
                    lastError = null,
                    statusNote = "Giriş yapıldı, yerel veriler bulutla birleştiriliyor…",
                )
            }
            syncNow()
        }
        return outcome
    }

    suspend fun signUp(email: String, password: String): AuthOutcome {
        val outcome = client.signUp(email, password)
        if (outcome is AuthOutcome.Success) {
            saveSession(outcome.session)
            _uiState.update {
                it.copy(
                    signedIn = true,
                    email = outcome.session.email,
                    lastError = null,
                    statusNote = "Hesap oluşturuldu, ilerlemeniz yedekleniyor…",
                )
            }
            syncNow()
        }
        return outcome
    }

    suspend fun resetPassword(email: String): AuthOutcome = client.resetPassword(email)

    fun signOut() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .apply()
        _uiState.update {
            it.copy(
                signedIn = false,
                email = null,
                syncing = false,
                pendingChanges = false,
                lastError = null,
                statusNote = "Çıkış yapıldı. Yerel verileriniz cihazda güvenle korunuyor.",
            )
        }
    }

    /** Yerel bir çalışma/ayar değişikliğinden sonra arka planda sessizce kuyruğa alır. */
    fun notifyLocalChange() {
        val session = loadSession() ?: return
        if (!client.isConfigured) return
        if (!checkOnline()) {
            _uiState.update {
                it.copy(
                    isOnline = false,
                    pendingChanges = true,
                    statusNote = "Çevrimdışı mod — bağlantı gelince eşitlenecek",
                )
            }
            return
        }
        scheduledJob?.cancel()
        scheduledJob = scope.launch {
            delay(1_200)
            if (loadSession()?.userId == session.userId) {
                syncNow()
            }
        }
    }

    suspend fun syncNow(): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (!client.isConfigured) {
                return@withLock Result.failure(IllegalStateException("Bulut yapılandırması tanımlı değil."))
            }
            var session = loadSession()
                ?: return@withLock Result.failure(IllegalStateException("Oturum açık değil."))

            if (!checkOnline()) {
                _uiState.update {
                    it.copy(
                        isOnline = false,
                        pendingChanges = true,
                        syncing = false,
                        statusNote = "Çevrimdışı mod — bağlantı gelince eşitlenecek",
                    )
                }
                return@withLock Result.failure(IllegalStateException("İnternet bağlantısı yok."))
            }

            _uiState.update { it.copy(syncing = true, lastError = null, isOnline = true) }

            // 1. Buluttan çek (401 olursa refresh token ile yenile)
            var pullResult = client.pullAll(session)
            if (pullResult.isFailure && pullResult.exceptionOrNull()?.message?.contains("(401)") == true) {
                val refreshed = client.refreshSession(session.refreshToken)
                if (refreshed != null) {
                    session = refreshed
                    saveSession(refreshed)
                    pullResult = client.pullAll(session)
                }
            }

            val cloud = pullResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        syncing = false,
                        pendingChanges = true,
                        lastError = err.localizedMessage ?: "Bulut bağlantısı kurulamadı.",
                    )
                }
                return@withLock Result.failure(err)
            }

            // 2. Yerel verileri oku ve SyncMerger ile kayıpsız birleştir (ilk giriş merge dahil!)
            val merged = mergeLocalWithCloud(cloud)

            // 3. Birleşmiş veriyi buluta yaz
            val pushRes = client.pushBundle(session, merged)
            if (pushRes.isFailure) {
                val msg = pushRes.exceptionOrNull()?.localizedMessage ?: "Buluta yüklenemedi."
                _uiState.update {
                    it.copy(syncing = false, pendingChanges = true, lastError = msg)
                }
                return@withLock pushRes
            }

            // 4. Dirty işaretlerini temizle ve zaman damgasını kaydet
            clearDirtyFlags(merged.words.map { it.wordId })
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_SYNCED, now).apply()
            _uiState.update {
                it.copy(
                    syncing = false,
                    pendingChanges = false,
                    lastSyncedAt = now,
                    lastError = null,
                    statusNote = "Tüm cihazlarla güncel",
                )
            }
            Result.success(Unit)
        }
    }

    private suspend fun mergeLocalWithCloud(cloud: CloudSyncBundle): CloudSyncBundle {
        val now = System.currentTimeMillis()
        val localStateEntity = db.state().get() ?: AppStateEntity()
        val localTheme = settings.theme.first()
        val localTrans = settings.translationView.first()
        val localSize = settings.studySize.first()
        val localRem = settings.reminders.first()
        val localRecentExam = settings.recentExamWords.first()
        val localRecentYds = settings.recentYdsItems.first()

        val localStateSnap = SyncUserStateSnapshot(
            nextGroup = localStateEntity.nextGroup,
            studiesSinceReview = localStateEntity.studiesSinceReview,
            pendingGroups = localStateEntity.toProgress().pendingGroups,
            pendingUserWords = localStateEntity.toProgress().pendingUserWords,
            completedStudies = localStateEntity.completedStudies,
            totalAnswered = localStateEntity.totalAnswered,
            totalCorrect = localStateEntity.totalCorrect,
            lastDailyReview = localStateEntity.lastDailyReview,
            lastMandatoryExamMilestone = localStateEntity.lastMandatoryExamMilestone,
            recentExamWords = localRecentExam.toList(),
            recentYdsItems = localRecentYds.toList(),
            theme = localTheme.name,
            translationView = localTrans.name,
            studySize = localSize,
            dailyGoal = localSize,
            remindersOn = localRem.enabled,
            reminderTimes = localRem.times.map { "%02d:%02d".format(it.hour, it.minute) },
            updatedAt = if (localStateEntity.updatedAt > 0L) localStateEntity.updatedAt else now,
        )
        val mergedState = SyncMerger.mergeUserState(localStateSnap, cloud.userState)

        // Kelime ilerlemelerini birleştir
        val localWords = db.words().syncCandidates()
        val localWordMap = localWords.associateBy { it.id }
        val cloudWordMap = cloud.words.associateBy { it.wordId }
        val allWordIds = (localWordMap.keys + cloudWordMap.keys).distinct()
        val mergedWords = ArrayList<SyncWordSnapshot>(allWordIds.size)

        val localEntitiesById = db.words().byIds(allWordIds).associateBy { it.id }
        val updatedEntities = ArrayList<com.ydskelime.app.data.WordEntity>()

        for (wid in allWordIds) {
            val le = localEntitiesById[wid]
            val localSnap = le?.let {
                SyncWordSnapshot(
                    wordId = it.id,
                    groupIndex = it.groupIndex,
                    position = it.position,
                    studied = it.studied,
                    inReviewList = it.inReviewList,
                    isFavorite = it.isFavorite,
                    isStuck = it.isStuck,
                    timesCorrect = it.timesCorrect,
                    timesWrong = it.timesWrong,
                    lastReviewedAt = it.updatedAt.takeIf { ts -> ts > 0L },
                    updatedAt = if (it.updatedAt > 0L) it.updatedAt else if (it.studied || it.isFavorite || it.isStuck) now else 0L,
                )
            }
            val mergedW = SyncMerger.mergeWord(localSnap, cloudWordMap[wid])
            mergedWords += mergedW
            if (le != null) {
                updatedEntities += le.copy(
                    groupIndex = mergedW.groupIndex,
                    position = mergedW.position,
                    studied = mergedW.studied,
                    inReviewList = mergedW.inReviewList,
                    isFavorite = mergedW.isFavorite,
                    isStuck = mergedW.isStuck,
                    timesCorrect = mergedW.timesCorrect,
                    timesWrong = mergedW.timesWrong,
                    updatedAt = mergedW.updatedAt,
                    syncDirty = false,
                )
            }
        }

        // Gramer ilerlemesi birleştirme
        val localGrammar = db.grammarProgress().all().associateBy { it.topicId }
        val cloudGrammar = cloud.grammar.associateBy { it.topicId }
        val allTopicIds = (localGrammar.keys + cloudGrammar.keys).distinct()
        val mergedGrammar = allTopicIds.map { tid ->
            val lg = localGrammar[tid]?.let {
                SyncGrammarSnapshot(
                    topicId = it.topicId,
                    category = it.category,
                    completed = it.completed,
                    completedAt = it.completedAt,
                    reviewCount = it.reviewCount,
                    updatedAt = if (it.updatedAt > 0L) it.updatedAt else it.completedAt,
                )
            }
            SyncMerger.mergeGrammar(lg, cloudGrammar[tid])
        }

        // Gramer quiz sonuçları birleştirme
        val localGramQuizzes = db.grammarQuizResults().all().map {
            SyncGrammarQuizResultSnapshot(
                clientId = it.clientId.ifBlank { "gqr_${it.id}_${it.finishedAt}" },
                category = it.category,
                finishedAt = it.finishedAt,
                totalQuestions = it.totalQuestions,
                correctCount = it.correctCount,
                scorePercent = it.scorePercent,
            )
        }
        val mergedGramQuizzes = SyncMerger.mergeByClientId(localGramQuizzes, cloud.grammarQuizzes) { it.clientId }

        // YDS deneme sınavları birleştirme
        val localExams = db.ydsExams().allExams().map { ex ->
            val qs = db.ydsExams().questionsOf(ex.id)
            val ansArr = JSONArray()
            for (q in qs) {
                ansArr.put(
                    JSONObject()
                        .put("id", q.itemId)
                        .put("bankGroupId", q.bankGroupId)
                        .put("section", q.section)
                        .put("prompt", q.prompt)
                        .put("options", runCatching { JSONArray(q.optionsJson) }.getOrElse { JSONArray() })
                        .put("correctIndex", q.correctIndex)
                        .put("selectedIndex", q.selectedIndex)
                        .put("explanation", q.explanation)
                        .put("sentenceTr", q.sentenceTr)
                        .put("tips", q.tips)
                        .put("grammarTopicIds", JSONArray(q.grammarTopicIdsCsv.split(',').filter(String::isNotBlank)))
                        .put("wordIds", JSONArray(q.wordIdsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }))
                        .put("passageTitle", q.passageTitle ?: JSONObject.NULL)
                        .put("passageText", q.passageText ?: JSONObject.NULL)
                        .put("wordId", q.wordId ?: JSONObject.NULL)
                )
            }
            SyncYdsExamSnapshot(
                clientId = ex.clientId.ifBlank { "and_${ex.id}_${ex.createdAt}" },
                createdAt = ex.createdAt,
                sizeName = ex.sizeName,
                totalQuestions = ex.totalQuestions,
                correctCount = ex.correctCount,
                wrongCount = ex.wrongCount,
                blankCount = ex.blankCount,
                scorePercent = ex.scorePercent,
                answersJson = ansArr.toString(),
            )
        }
        val mergedExams = SyncMerger.mergeByClientId(localExams, cloud.ydsExams) { it.clientId }

        // Quiz sonuçları birleştirme
        val localQuizResults = db.results().all().map { r ->
            SyncQuizResultSnapshot(
                clientId = r.clientId.ifBlank { "qr_${r.id}_${r.finishedAt}" },
                kind = r.kind,
                finishedAt = r.finishedAt,
                correct = r.correct,
                wrong = r.wrong,
                wrongWordIds = r.wrongWordIds.split(',').mapNotNull { it.trim().toIntOrNull() },
            )
        }
        val mergedQuizResults = SyncMerger.mergeByClientId(localQuizResults, cloud.quizResults) { it.clientId }

        // Birleşmiş sonuçları tek transaction ile Room'a yaz
        db.withTransaction {
            if (updatedEntities.isNotEmpty()) {
                db.words().insertAll(updatedEntities)
            }
            db.state().put(
                localStateEntity.copy(
                    nextGroup = mergedState.nextGroup,
                    studiesSinceReview = mergedState.studiesSinceReview,
                    pendingGroups = mergedState.pendingGroups.joinToString(","),
                    pendingUserWords = mergedState.pendingUserWords.joinToString(","),
                    completedStudies = mergedState.completedStudies,
                    totalAnswered = mergedState.totalAnswered,
                    totalCorrect = mergedState.totalCorrect,
                    lastDailyReview = mergedState.lastDailyReview,
                    lastMandatoryExamMilestone = mergedState.lastMandatoryExamMilestone,
                    updatedAt = mergedState.updatedAt,
                    syncDirty = false,
                ),
            )
            for (g in mergedGrammar) {
                db.grammarProgress().upsert(
                    GrammarProgressEntity(
                        topicId = g.topicId,
                        category = g.category,
                        completed = g.completed,
                        completedAt = g.completedAt,
                        reviewCount = g.reviewCount,
                        updatedAt = g.updatedAt,
                        syncDirty = false,
                    ),
                )
            }
            for (gq in cloud.grammarQuizzes) {
                if (db.grammarQuizResults().byClientId(gq.clientId) == null) {
                    db.grammarQuizResults().insert(
                        GrammarQuizResultEntity(
                            category = gq.category,
                            finishedAt = gq.finishedAt,
                            totalQuestions = gq.totalQuestions,
                            correctCount = gq.correctCount,
                            scorePercent = gq.scorePercent,
                            clientId = gq.clientId,
                            syncDirty = false,
                        ),
                    )
                }
            }
            for (ex in cloud.ydsExams) {
                if (db.ydsExams().examByClientId(ex.clientId) == null) {
                    val newExamId = db.ydsExams().insertExam(
                        YdsExamEntity(
                            createdAt = ex.createdAt,
                            sizeName = ex.sizeName,
                            totalQuestions = ex.totalQuestions,
                            correctCount = ex.correctCount,
                            wrongCount = ex.wrongCount,
                            blankCount = ex.blankCount,
                            scorePercent = ex.scorePercent,
                            clientId = ex.clientId,
                            syncDirty = false,
                        ),
                    )
                    val ansArr = runCatching { JSONArray(ex.answersJson) }.getOrElse { JSONArray() }
                    val qEntities = (0 until ansArr.length()).mapNotNull { pos ->
                        val o = ansArr.optJSONObject(pos) ?: return@mapNotNull null
                        val qObj = o.optJSONObject("question") ?: o
                        val opts = qObj.optJSONArray("options")?.toString() ?: "[]"
                        val gIds = qObj.optJSONArray("grammarTopicIds")?.let { a ->
                            (0 until a.length()).map { a.optString(it) }.filter(String::isNotBlank).joinToString(",")
                        }.orEmpty()
                        val wIds = qObj.optJSONArray("wordIds")?.let { a ->
                            (0 until a.length()).map { a.optInt(it) }.joinToString(",")
                        }.orEmpty()
                        YdsExamQuestionEntity(
                            examId = newExamId,
                            position = pos,
                            itemId = qObj.optString("id", "q_$pos"),
                            bankGroupId = qObj.optString("bankGroupId", qObj.optString("id", "q_$pos")),
                            section = qObj.optString("section", "CLOZE"),
                            prompt = qObj.optString("prompt", ""),
                            optionsJson = opts,
                            correctIndex = qObj.optInt("correctIndex", 0),
                            selectedIndex = o.optInt("selectedIndex", -1),
                            explanation = qObj.optString("explanation", ""),
                            passageTitle = qObj.optString("passageTitle").takeIf { it.isNotBlank() && it != "null" },
                            passageText = qObj.optString("passageText").takeIf { it.isNotBlank() && it != "null" },
                            wordId = qObj.optInt("wordId", -1).takeIf { it > 0 },
                            askedAt = ex.createdAt,
                            sentenceTr = qObj.optString("sentenceTr", ""),
                            tips = qObj.optString("tips", ""),
                            grammarTopicIdsCsv = gIds,
                            wordIdsCsv = wIds,
                        )
                    }
                    if (qEntities.isNotEmpty()) db.ydsExams().insertQuestions(qEntities)
                }
            }
            for (qr in cloud.quizResults) {
                if (db.results().byClientId(qr.clientId) == null) {
                    db.results().insert(
                        QuizResultEntity(
                            kind = qr.kind,
                            finishedAt = qr.finishedAt,
                            correct = qr.correct,
                            wrong = qr.wrong,
                            wrongWordIds = qr.wrongWordIds.joinToString(","),
                            clientId = qr.clientId,
                            syncDirty = false,
                        ),
                    )
                }
            }
        }

        // Tercihleri DataStore'a uygula
        ThemeMode.entries.firstOrNull { it.name == mergedState.theme }?.let { settings.setTheme(it) }
        TranslationViewMode.entries.firstOrNull { it.name == mergedState.translationView }
            ?.let { settings.setTranslationView(it) }
        if (mergedState.studySize in Grouping.SIZES) settings.setStudySize(mergedState.studySize)
        if (mergedState.recentExamWords.isNotEmpty()) settings.setRecentExamWords(mergedState.recentExamWords.toSet())
        if (mergedState.recentYdsItems.isNotEmpty()) settings.setRecentYdsItems(mergedState.recentYdsItems.toSet())
        if (mergedState.reminderTimes.isNotEmpty()) {
            val decoded = ReminderSettings.decodeTimes(mergedState.reminderTimes.joinToString(","))
            if (decoded.isNotEmpty()) {
                settings.updateReminders { ReminderSettings(decoded, enabled = mergedState.remindersOn) }
            }
        }

        return CloudSyncBundle(
            userState = mergedState,
            words = mergedWords,
            grammar = mergedGrammar,
            grammarQuizzes = mergedGramQuizzes,
            ydsExams = mergedExams,
            quizResults = mergedQuizResults,
        )
    }

    private suspend fun clearDirtyFlags(wordIds: List<Int>) {
        if (wordIds.isNotEmpty()) {
            wordIds.chunked(500).forEach { db.words().clearSyncDirty(it) }
        }
        db.grammarProgress().clearAllSyncDirty()
        db.grammarQuizResults().clearAllSyncDirty()
        db.ydsExams().clearAllSyncDirty()
        db.results().clearAllSyncDirty()
    }

    private fun checkOnline(): Boolean = runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun registerNetworkObserver() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val hadPending = _uiState.value.pendingChanges
                    _uiState.update { it.copy(isOnline = true) }
                    if (hadPending && loadSession() != null) {
                        scope.launch { syncNow() }
                    }
                }

                override fun onLost(network: Network) {
                    _uiState.update {
                        it.copy(
                            isOnline = false,
                            statusNote = if (it.signedIn) "Çevrimdışı mod — bağlantı gelince eşitlenecek" else it.statusNote,
                        )
                    }
                }
            })
        }
    }

    private fun saveSession(s: AuthSession) {
        prefs.edit()
            .putString(KEY_USER_ID, s.userId)
            .putString(KEY_EMAIL, s.email)
            .putString(KEY_ACCESS, s.accessToken)
            .putString(KEY_REFRESH, s.refreshToken)
            .apply()
    }

    private fun loadSession(): AuthSession? {
        val uid = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val access = prefs.getString(KEY_ACCESS, null)?.takeIf { it.isNotBlank() } ?: return null
        return AuthSession(
            userId = uid,
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            accessToken = access,
            refreshToken = prefs.getString(KEY_REFRESH, "").orEmpty(),
        )
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_LAST_SYNCED = "last_synced_at"
    }
}
