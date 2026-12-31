package com.ydskelime.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.room.withTransaction
import com.ydskelime.app.domain.AccuracyPoint
import com.ydskelime.app.domain.Answer
import com.ydskelime.app.domain.GrammarQuizQuestion
import com.ydskelime.app.domain.GrammarTopic
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StatsChartCalculator
import com.ydskelime.app.domain.StatsTimeline
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.StudyProgress
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.TurkishMeaning
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.WordKeys
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsBank
import com.ydskelime.app.domain.YdsExamDraft
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsItemUsage
import com.ydskelime.app.domain.YdsQuestion
import com.ydskelime.app.domain.YdsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class Stats(
    val learned: Int,
    val studied: Int,
    val completedStudies: Int,
    val totalAnswered: Int,
    val totalCorrect: Int,
    val reviewListSize: Int,
    val totalWords: Int,
) {
    val accuracy: Double get() = if (totalAnswered == 0) 0.0 else totalCorrect.toDouble() / totalAnswered
}

/** Tekrar bölümünün üç listesi. */
data class ReviewLists(
    val stuck: List<Word> = emptyList(),
    val favorite: List<Word> = emptyList(),
    val wrong: List<Word> = emptyList(),
)

data class StudyStatus(
    val progress: StudyProgress = StudyProgress(),
    val gate: StudyGate = StudyGate.OPEN,
    /** Kullanıcı çalışmaları için engel ("tüm kelimeler çalışıldı" burada engel değildir). */
    val userGate: StudyGate = StudyGate.OPEN,
)

sealed interface SaveResult {
    data class Saved(val id: Int) : SaveResult
    data class Duplicate(val existing: Word) : SaveResult
    data object MissingFields : SaveResult
}

/** "Türüne Göre Çalış" ve Deneme çözümünden "Benim Çalışmam"a kelime ekleme sonucu. */
sealed interface AddToMyStudyResult {
    data class Added(val studyName: String, val currentCount: Int, val limit: Int) : AddToMyStudyResult
    data class AlreadyInStudy(val studyName: String) : AddToMyStudyResult
    data class LimitReached(val studyName: String, val limit: Int) : AddToMyStudyResult
}

/** Room'dan okunan tam geçmiş YDS deneme sınavı kaydı (özet + tüm sorular ve kullanıcı cevapları). */
data class YdsExamRecord(
    val exam: YdsExamEntity,
    val answers: List<YdsAnswer>,
)

class Repository(
    private val context: Context,
    private val db: AppDatabase,
    /** Bir çalışmadaki kelime sayısı (ayar). */
    val studySize: Flow<Int> = flowOf(Grouping.DEFAULT_SIZE),
    private val settings: SettingsStore? = null,
    private val onLocalMutation: () -> Unit = {},
    private val onGuestUsage: (GuestQuotaCategory) -> Unit = {},
    private val today: () -> String = { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
) {
    private val words = db.words()
    private val state = db.state()
    private val studies = db.userStudies()
    private val ydsExams = db.ydsExams()
    private val grammarProgress = db.grammarProgress()
    private val grammarQuizResults = db.grammarQuizResults()
    private val initLock = Mutex()
    @Volatile private var initialized = false
    @Volatile private var poolCache: List<Word>? = null
    @Volatile private var wordIdIndexCache: Map<String, Int>? = null
    @Volatile private var ydsBankCache: YdsBank? = null
    @Volatile private var grammarTopicsCache: List<GrammarTopic>? = null
    @Volatile private var grammarQuizCache: List<GrammarQuizQuestion>? = null
    private val day = MutableStateFlow(today())
    private val memoryRecentExam = MutableStateFlow<Set<Int>>(emptySet())
    private val memoryYdsDraft = MutableStateFlow<YdsExamDraft?>(null)

    fun todayDateIso(): String = today()

    fun ydsDraftFlow(): Flow<YdsExamDraft?> =
        settings?.ydsDraftJson?.map { YdsExamDraft.decode(it) } ?: memoryYdsDraft

    suspend fun currentYdsDraft(): YdsExamDraft? =
        settings?.ydsDraftJson?.first()?.let { YdsExamDraft.decode(it) } ?: memoryYdsDraft.value

    suspend fun saveYdsDraft(draft: YdsExamDraft?) {
        memoryYdsDraft.value = draft
        settings?.setYdsDraftJson(draft?.let { YdsExamDraft.encode(it) })
    }

    /**
     * İlk açılışta words.json'u Room'a aktarır; uygulama güncellendiyse yeni içeriği mevcut
     * ilerlemeyi bozmadan birleştirir. Ardından günün ilk açılışını işler.
     */
    suspend fun ensureInitialized() {
        initLock.withLock {
            if (!initialized) {
                withContext(Dispatchers.IO) { syncContent() }
                alignGroups()
                initialized = true
            }
        }
        onAppOpened()
    }

    private suspend fun syncContent() {
        val st = state.get()
        if (st != null && st.contentVersion >= WordImporter.CONTENT_VERSION && words.count() > 0) return
        val raw = WordImporter.parseAsset(context)
        val size = studySize.first()
        db.withTransaction {
            val current = state.get() ?: AppStateEntity()
            val plan = ContentSync.plan(words.all(), raw, current.nextGroup, size)
            words.insertAll(plan.words)
            state.put(current.copy(groupCount = plan.groupCount, contentVersion = WordImporter.CONTENT_VERSION))
        }
        poolCache = null
        wordIdIndexCache = null
    }

    /** Ayarlar'da kelime sayısı değişince çağrılır. */
    suspend fun applyStudySize() {
        ensureInitialized()
        alignGroups()
    }

    /** Sıradaki gruplar ayardaki kelime sayısına uymuyorsa yeniden böler. */
    private suspend fun alignGroups() {
        val size = studySize.first()
        db.withTransaction {
            val st = state.get() ?: return@withTransaction
            val next = aligned(st, size)
            if (next != st) state.put(next)
        }
    }

    /**
     * Çalışılmamış havuz kelimeleri [AppStateEntity.nextGroup]'tan başlayarak [size]'lık gruplarda değilse yeniden
     * gruplar. Çalışılmış kelimelere ve zorunlu tekrarı bekleyen gruplara dokunmaz.
     */
    private suspend fun aligned(st: AppStateEntity, size: Int): AppStateEntity {
        val open = words.openPool()
        val groups = Grouping.intoGroups(ContentSync.byFrequency(open), size)
        val pos = Grouping.assignments(groups)
        val moved = open.mapNotNull { w ->
            val (g, p) = pos.getValue(w.id)
            w.copy(groupIndex = st.nextGroup + g, position = p).takeIf { it != w }
        }
        if (moved.isNotEmpty()) words.insertAll(moved)
        return st.copy(groupCount = st.nextGroup + groups.size)
    }

    /** Uygulama her öne geldiğinde çağrılır; gün değiştiyse günlük kilit yeniden hesaplanır. */
    suspend fun onAppOpened() {
        val now = today()
        db.withTransaction {
            val st = state.get() ?: return@withTransaction
            // Günün ilk açılışında çalışılmış kelime yoksa o gün hızlı tekrar istenmez.
            if (st.lastDailyReview != now && words.studiedIds().isEmpty()) state.put(st.copy(lastDailyReview = now))
        }
        day.value = now
    }

    suspend fun pool(): List<Word> = poolCache ?: words.all().map { it.toDomain() }
        .sortedBy { it.id }.also { poolCache = it }

    fun statusFlow(): Flow<StudyStatus> =
        combine(state.flow(), words.studiedCountFlow(), day) { st, studied, d -> status(st, studied, d) }

    suspend fun status(): StudyStatus = status(state.get(), words.studiedIds().size, today())

    private fun status(st: AppStateEntity?, studied: Int, d: String): StudyStatus {
        val s = st ?: AppStateEntity()
        val p = s.toProgress()
        val daily = StudyRules.dailyReviewRequired(d, s.lastDailyReview, studied)
        return StudyStatus(p, StudyRules.gate(p, daily), StudyRules.gate(p, daily, userStudy = true))
    }

    fun reviewListsFlow(): Flow<ReviewLists> =
        combine(words.stuckFlow(), words.favoriteFlow(), words.reviewListFlow()) { s, f, w ->
            ReviewLists(s.map { it.toDomain() }, f.map { it.toDomain() }, w.map { it.toDomain() })
        }

    /** Bütün havuz (hazır + kullanıcının kelimeleri), güncel ilerlemesiyle. */
    fun allWordsFlow(): Flow<List<Word>> =
        words.allFlow().map { l -> l.map { it.toDomain() } }.flowOn(Dispatchers.Default)

    fun wordFlow(id: Int): Flow<Word?> = words.byIdFlow(id).map { it?.toDomain() }

    suspend fun setFavorite(id: Int, on: Boolean) {
        words.setFavorite(id, on)
        words.touchForSync(listOf(id), System.currentTimeMillis())
        onLocalMutation()
    }
    suspend fun setStuck(id: Int, on: Boolean) {
        words.setStuck(id, on)
        words.touchForSync(listOf(id), System.currentTimeMillis())
        onLocalMutation()
    }

    fun statsFlow(): Flow<Stats> = combine(
        words.learnedCountFlow(), words.studiedCountFlow(), state.flow(), words.reviewListFlow(),
        words.countFlow(),
    ) { learned, studied, st, review, total ->
        val s = st ?: AppStateEntity()
        Stats(learned, studied, s.completedStudies, s.totalAnswered, s.totalCorrect, review.size, total)
    }

    /** Günlük (7 gün) ve haftalık (6 hafta) ilerleme grafik serisi — Dispatchers.Default üzerinde hesaplanır. */
    fun statsTimelineFlow(): Flow<StatsTimeline> = combine(
        words.studiedTimestampsFlow(),
        grammarProgress.allFlow(),
        db.results().allFlow(),
        ydsExams.examsFlow(),
        grammarQuizResults.allFlow(),
    ) { wordTs, gramProg, quizRes, ydsRes, gramQuizRes ->
        val grammarTs = gramProg.mapNotNull { g ->
            if (!g.completed) null else (g.completedAt.takeIf { it > 0L } ?: g.updatedAt.takeIf { it > 0L })
        }
        val points = ArrayList<AccuracyPoint>(quizRes.size + ydsRes.size + gramQuizRes.size)
        for (q in quizRes) {
            val total = q.correct + q.wrong
            if (q.finishedAt > 0L && total > 0) points.add(AccuracyPoint(q.finishedAt, total, q.correct))
        }
        for (e in ydsRes) {
            if (e.createdAt > 0L && e.totalQuestions > 0) points.add(AccuracyPoint(e.createdAt, e.totalQuestions, e.correctCount))
        }
        for (g in gramQuizRes) {
            if (g.finishedAt > 0L && g.totalQuestions > 0) points.add(AccuracyPoint(g.finishedAt, g.totalQuestions, g.correctCount))
        }
        StatsChartCalculator.compute(
            wordTimestamps = wordTs,
            grammarTimestamps = grammarTs,
            accuracyPoints = points,
        )
    }.flowOn(Dispatchers.Default)

    // ---------------------------------------------------------------- oturum kelimeleri

    suspend fun nextStudyWords(): Pair<Int, List<Word>>? {
        alignGroups()
        val s = status()
        if (s.gate != StudyGate.OPEN) return null
        return s.progress.nextGroup to words.group(s.progress.nextGroup).map { it.toDomain() }
    }

    suspend fun nextUserStudyWords(studyId: Long): List<Word>? {
        if (status().userGate != StudyGate.OPEN) return null
        return studies.nextWords(studyId, studySize.first()).map { it.toDomain() }
    }

    /** Kullanıcı çalışmasında henüz çalışılmamış kelime sayısı. */
    suspend fun openInUserStudy(studyId: Long): Int = studies.openCount(studyId)

    /** Seçilen sözcük türündeki sıradaki çalışılmamış hazır kelimeler (sıklık sırasıyla, çalışma boyutu kadar). */
    suspend fun nextTypeStudyWords(type: WordType): List<Word>? {
        if (status().userGate != StudyGate.OPEN) return null
        val open = words.openByType(type.code)
        val byId = open.associateBy { it.id }
        return ContentSync.byFrequency(open).take(studySize.first()).mapNotNull { byId[it]?.toDomain() }
    }

    /** Belirli sözcük türündeki henüz çalışılmamış hazır kelime sayısı. */
    suspend fun openInType(type: WordType): Int = words.openCountByType(type.code)

    /** Ardışık sınavlarda yakın zamanda sorulmuş kelime kimlikleri. */
    suspend fun recentExamWordIds(): Set<Int> =
        settings?.recentExamWords?.first() ?: memoryRecentExam.value

    /** Sınavda sorulan kelimeleri kaydeder; tüm havuz tüketildiğinde döngüyü sıfırlar. */
    suspend fun recordExamWords(askedIds: Collection<Int>, poolIds: Collection<Int>) {
        val next = StudyRules.nextRecentExamWords(recentExamWordIds(), askedIds, poolIds)
        if (settings != null) settings.setRecentExamWords(next) else memoryRecentExam.value = next
    }

    suspend fun mandatoryReviewWords(): List<Word> {
        val p = status().progress
        return (words.groups(p.pendingGroups).map { it.toDomain() } + byIds(p.pendingUserWords)).distinctBy { it.id }
    }

    suspend fun studiedWordIds(): List<Int> = words.studiedIds()
    suspend fun studiedWords(): List<Word> = withContext(Dispatchers.IO) {
        words.studiedWords().map { it.toDomain() }
    }
    suspend fun reviewListIds(): Set<Int> = words.reviewListIds().toSet()

    /** Tamamlanmış hazır çalışma grupları ("Sınavlar" ekranı için). */
    fun completedGroupsFlow(): Flow<List<CompletedGroup>> = words.completedGroupsFlow()

    /** Belirli bir hazır çalışma grubunun çalışılmış kelimeleri (tekrar sınavı için). */
    suspend fun studyGroupWords(groupIndex: Int): List<Word> = withContext(Dispatchers.IO) {
        words.group(groupIndex).filter { it.studied }.map { it.toDomain() }
    }

    /** Belirli bir kullanıcı çalışmasının tamamlanmış kelimeleri (tekrar sınavı için). */
    suspend fun userStudyDoneWords(studyId: Long): List<Word> = withContext(Dispatchers.IO) {
        studies.doneWords(studyId).map { it.toDomain() }
    }

    /** Çevrimdışı bağımsız 5 şıklı YDS soru bankası; bir kez IO üzerinde okunup önbelleğe alınır. */
    suspend fun ydsBank(): YdsBank = ydsBankCache ?: withContext(Dispatchers.IO) {
        ydsBankCache ?: YdsExamImporter.parse(YdsExamImporter.readAsset(context)).also { ydsBankCache = it }
    }

    /** Çevrimdışı YDS Gramer özet kartları; bir kez IO üzerinde okunup önbelleğe alınır. */
    suspend fun grammarTopics(): List<GrammarTopic> = grammarTopicsCache ?: withContext(Dispatchers.IO) {
        grammarTopicsCache ?: GrammarImporter.parse(GrammarImporter.readAsset(context)).also { grammarTopicsCache = it }
    }

    /** Çevrimdışı 5 şıklı YDS Gramer ana başlık quiz soruları; IO üzerinde önbelleğe alınır. */
    suspend fun grammarQuizQuestions(): List<GrammarQuizQuestion> = grammarQuizCache ?: withContext(Dispatchers.IO) {
        grammarQuizCache ?: GrammarQuizImporter.parse(GrammarQuizImporter.readAsset(context)).also { grammarQuizCache = it }
    }

    /**
     * Kelime kartlarında eş anlamlıları O(1) sürede veritabanı kimliğine bağlamak için
     * önceden indekslenmiş ve IO üzerinde önbelleğe alınmış `normalize(kelime) -> wordId` haritası.
     */
    suspend fun wordIdIndex(): Map<String, Int> = wordIdIndexCache ?: withContext(Dispatchers.IO) {
        wordIdIndexCache ?: buildMap {
            for (e in words.all()) {
                val key = WordKeys.normalize(e.word)
                if (key.isNotEmpty() && !containsKey(key)) put(key, e.id)
                val stripped = WordKeys.normalize(e.word.replace(Regex("\\s*\\([^)]*\\)"), ""))
                if (stripped.isNotEmpty() && !containsKey(stripped)) put(stripped, e.id)
            }
        }.also { wordIdIndexCache = it }
    }

    /** Gramer kartlarının tamamlanma/tekrar ilerleme akışı (topicId -> kayıt). */
    fun grammarProgressFlow(): Flow<Map<String, GrammarProgressEntity>> =
        grammarProgress.allFlow().map { list -> list.associateBy { it.topicId } }.flowOn(Dispatchers.IO)

    /** Gramer kartını tamamlandı olarak işaretler (serbest tekrar hakkını kısıtlamaz). */
    suspend fun markGrammarTopicCompleted(topicId: String, category: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = grammarProgress.byId(topicId)
        val wasCompleted = prev?.completed == true
        grammarProgress.upsert(
            GrammarProgressEntity(
                topicId = topicId,
                category = category,
                completed = true,
                completedAt = if (wasCompleted && prev.completedAt > 0L) prev.completedAt else now,
                reviewCount = (prev?.reviewCount ?: 0) + 1,
                updatedAt = now,
                syncDirty = true,
            ),
        )
        if (!wasCompleted) onGuestUsage(GuestQuotaCategory.GRAMMAR_STUDY)
        onLocalMutation()
    }

    /** Gramer kartının serbest tekrar sayacını artırır. */
    suspend fun recordGrammarTopicReview(topicId: String, category: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = grammarProgress.byId(topicId)
        grammarProgress.upsert(
            GrammarProgressEntity(
                topicId = topicId,
                category = category,
                completed = prev?.completed ?: false,
                completedAt = prev?.completedAt ?: 0L,
                reviewCount = (prev?.reviewCount ?: 0) + 1,
                updatedAt = now,
                syncDirty = true,
            ),
        )
        onLocalMutation()
    }

    /** Tamamlanan 5 şıklı gramer ana başlık quiz sonuçları. */
    fun grammarQuizResultsFlow(): Flow<List<GrammarQuizResultEntity>> = grammarQuizResults.allFlow()

    suspend fun saveGrammarQuizResult(
        category: String,
        totalQuestions: Int,
        correctCount: Int,
        finishedAt: Long = System.currentTimeMillis(),
    ): Long = withContext(Dispatchers.IO) {
        val pct = YdsExamGenerator.scorePercent(correctCount, totalQuestions)
        val id = grammarQuizResults.insert(
            GrammarQuizResultEntity(
                category = category,
                finishedAt = finishedAt,
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                scorePercent = pct,
                clientId = "gqr_${finishedAt}_${UUID.randomUUID().toString().take(8)}",
                syncDirty = true,
            ),
        )
        onLocalMutation()
        id
    }

    /** Geçmiş YDS deneme sınavları (en yeniden eskiye). */
    fun ydsExamsFlow(): Flow<List<YdsExamEntity>> = ydsExams.examsFlow()

    /** Her bağımsız banka öğesinin geçmiş denemelerde görülme istatistiği (akış). */
    fun ydsUsageFlow(): Flow<Map<String, YdsItemUsage>> =
        ydsExams.usageStatsFlow().map { rows ->
            rows.associate { it.bankGroupId to YdsItemUsage(it.bankGroupId, it.seenCount, it.lastAskedAt) }
        }.flowOn(Dispatchers.IO)

    /** Her bağımsız banka öğesinin geçmiş denemelerde görülme istatistiği (IO üzerinde). */
    suspend fun ydsUsageMap(): Map<String, YdsItemUsage> = withContext(Dispatchers.IO) {
        ydsExams.usageStats().associate { it.bankGroupId to YdsItemUsage(it.bankGroupId, it.seenCount, it.lastAskedAt) }
    }

    /** Kayıtlı bir YDS deneme sınavını tüm soruları ve kullanıcı cevaplarıyla birlikte IO üzerinde okur. */
    suspend fun ydsExamRecord(examId: Long): YdsExamRecord? = withContext(Dispatchers.IO) {
        val exam = ydsExams.examById(examId) ?: return@withContext null
        val rows = ydsExams.questionsOf(examId)
        val answers = rows.map { row ->
            val parsedWordIds = row.wordIdsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
                .ifEmpty { listOfNotNull(row.wordId) }
            val parsedGrammarIds = row.grammarTopicIdsCsv.split(',').mapNotNull { it.trim().takeIf(String::isNotEmpty) }
            val q = YdsQuestion(
                id = row.itemId,
                section = YdsSection.fromName(row.section),
                prompt = row.prompt,
                options = YdsExamImporter.decodeOptions(row.optionsJson),
                correctIndex = row.correctIndex,
                explanation = row.explanation,
                passageTitle = row.passageTitle,
                passageText = row.passageText,
                wordId = row.wordId,
                bankGroupId = row.bankGroupId,
                sentenceTr = row.sentenceTr,
                tips = row.tips,
                grammarTopicIds = parsedGrammarIds,
                wordIds = parsedWordIds,
            )
            YdsAnswer(q, row.selectedIndex)
        }
        YdsExamRecord(exam, answers)
    }

    /**
     * Tamamlanan (veya kaydedilen) YDS deneme sınavını tüm soru ve kullanıcı cevaplarıyla birlikte
     * tek transaction içinde Room'a kaydeder; yeni çalışma kilit sayaçlarını değiştirmez.
     */
    suspend fun saveYdsExam(
        size: YdsExamSize,
        answers: List<YdsAnswer>,
        sourceExamId: Long? = null,
        createdAt: Long = System.currentTimeMillis(),
    ): Long = withContext(Dispatchers.IO) {
        val total = answers.size
        val correct = answers.count { it.correct }
        val wrong = answers.count { it.isWrong }
        val blank = answers.count { it.isBlank }
        val scorePct = YdsExamGenerator.scorePercent(correct, total)
        val wrongWordIds = answers.filter { it.isWrong }.mapNotNull { it.question.wordId }.distinct()

        val savedId = db.withTransaction {
            val examId = ydsExams.insertExam(
                YdsExamEntity(
                    createdAt = createdAt,
                    sizeName = size.name,
                    totalQuestions = total,
                    correctCount = correct,
                    wrongCount = wrong,
                    blankCount = blank,
                    scorePercent = scorePct,
                    sourceExamId = sourceExamId,
                    clientId = "yds_${createdAt}_${size.name}_${UUID.randomUUID().toString().take(6)}",
                    syncDirty = true,
                )
            )
            val questionRows = answers.mapIndexed { idx, ans ->
                val q = ans.question
                YdsExamQuestionEntity(
                    examId = examId,
                    position = idx,
                    itemId = q.id,
                    bankGroupId = q.bankGroupId,
                    section = q.section.name,
                    prompt = q.prompt,
                    optionsJson = YdsExamImporter.encodeOptions(q.options),
                    correctIndex = q.correctIndex,
                    selectedIndex = ans.selectedIndex,
                    explanation = q.explanation,
                    passageTitle = q.passageTitle,
                    passageText = q.passageText,
                    wordId = q.wordId,
                    askedAt = createdAt,
                    sentenceTr = q.sentenceTr,
                    tips = q.tips,
                    grammarTopicIdsCsv = q.grammarTopicIds.joinToString(","),
                    wordIdsCsv = q.wordIds.joinToString(","),
                )
            }
            ydsExams.insertQuestions(questionRows)
            val answeredCount = correct + wrong
            val st = state.get() ?: AppStateEntity()
            val updatedProgress = StudyRules.onMandatoryExamCompleted(st.toProgress(), size)
            state.put(
                st.withProgress(updatedProgress).copy(
                    totalAnswered = st.totalAnswered + answeredCount,
                    totalCorrect = st.totalCorrect + correct,
                    updatedAt = createdAt,
                    syncDirty = true,
                )
            )
            db.results().insert(
                QuizResultEntity(
                    kind = "YDS_MOCK_EXAM_${total}",
                    finishedAt = createdAt,
                    correct = correct,
                    wrong = wrong,
                    wrongWordIds = wrongWordIds.joinToString(","),
                    clientId = "qr_${createdAt}_${UUID.randomUUID().toString().take(6)}",
                    syncDirty = true,
                )
            )
            examId
        }
        onGuestUsage(GuestQuotaCategory.MINI_EXAM)
        onLocalMutation()
        savedId
    }

    suspend fun byIds(ids: List<Int>): List<Word> {
        val map = ids.chunked(500).flatMap { words.byIds(it) }.associateBy { it.id }
        return ids.mapNotNull { map[it]?.toDomain() }
    }

    /**
     * Quiz sonucunu kaydeder ve kurallara göre ilerlemeyi günceller. Tek transaction.
     * [studiedIds]: çalışmanın kelimeleri; verilmezse cevaplanan kelimelerdir. Grup numarasından okunmaz, çünkü
     * kelime sayısı ayarı çalışma sürerken değişmiş olabilir.
     */
    suspend fun finishQuiz(
        kind: QuizKind,
        group: Int?,
        answers: List<Answer>,
        wrongIds: List<Int>,
        userStudyId: Long? = null,
        studiedIds: List<Int> = answers.map { it.wordId }.distinct(),
    ) {
        val size = studySize.first()
        db.withTransaction {
            val st = state.get() ?: AppStateEntity()
            var progress = st.toProgress()
            var lastDaily = st.lastDailyReview
            val current = words.reviewListIds().toSet()

            val newList = if (kind.isStudy) StudyRules.reviewListAfterStudy(current, answers)
            else StudyRules.reviewListAfterReview(current, answers)
            when (kind) {
                QuizKind.STUDY -> {
                    words.markStudiedAs(requireNotNull(group), studiedIds)
                    progress = StudyRules.onStudyCompleted(progress, group)
                }
                QuizKind.USER_STUDY -> {
                    words.markStudied(studiedIds)
                    words.leaveGroups(progress.nextGroup, studiedIds)
                    studies.markDone(requireNotNull(userStudyId), studiedIds)
                    progress = StudyRules.onUserStudyCompleted(progress, studiedIds)
                }
                QuizKind.TYPE_STUDY -> {
                    words.markStudied(studiedIds)
                    words.leaveGroups(progress.nextGroup, studiedIds)
                    progress = StudyRules.onUserStudyCompleted(progress, studiedIds)
                }
                QuizKind.MANDATORY_REVIEW -> progress = StudyRules.onMandatoryReviewCompleted(progress)
                QuizKind.DAILY_REVIEW -> lastDaily = today()
                else -> Unit
            }
            val toRemove = (current - newList).toList()
            val toAdd = (newList - current).toList()
            toRemove.chunked(500).forEach { words.unmarkInReviewList(it) }
            toAdd.chunked(500).forEach { words.markInReviewList(it) }

            val correctByWord = HashMap<Int, Int>()
            val wrongByWord = HashMap<Int, Int>()
            answers.forEach { a ->
                if (a.correct) correctByWord[a.wordId] = (correctByWord[a.wordId] ?: 0) + 1
                else wrongByWord[a.wordId] = (wrongByWord[a.wordId] ?: 0) + 1
            }
            correctByWord.forEach { (id, delta) -> words.addCorrect(id, delta) }
            wrongByWord.forEach { (id, delta) -> words.addWrong(id, delta) }

            val nowMs = System.currentTimeMillis()
            val touched = (studiedIds + answers.map { it.wordId }).distinct()
            touched.chunked(500).forEach { words.touchForSync(it, nowMs) }

            val next = st.withProgress(progress).copy(
                totalAnswered = st.totalAnswered + answers.size,
                totalCorrect = st.totalCorrect + answers.count { it.correct },
                lastDailyReview = lastDaily,
                updatedAt = nowMs,
                syncDirty = true,
            )
            state.put(if (kind.isStudy) aligned(next, size) else next)
            db.results().insert(
                QuizResultEntity(
                    kind = kind.name,
                    finishedAt = nowMs,
                    correct = answers.count { it.correct },
                    wrong = answers.count { !it.correct },
                    wrongWordIds = wrongIds.joinToString(","),
                    clientId = "qr_${nowMs}_${UUID.randomUUID().toString().take(6)}",
                    syncDirty = true,
                )
            )
        }
        when (kind) {
            QuizKind.STUDY, QuizKind.USER_STUDY, QuizKind.TYPE_STUDY ->
                onGuestUsage(GuestQuotaCategory.WORD_STUDY)
            QuizKind.SENTENCE_COMPLETION ->
                onGuestUsage(GuestQuotaCategory.SENTENCE_COMPLETION)
            QuizKind.TYPING_EXAM ->
                onGuestUsage(GuestQuotaCategory.WRITING_LISTENING)
            else -> Unit
        }
        onLocalMutation()
    }

    /**
     * "Çalışmaları sıfırla": çalışmalar, quiz sonuçları, üç liste, istatistikler ve kilit sayaçları temizlenir.
     * Kelime havuzu kalır ve sıklık sırasıyla yeniden gruplanır. Kullanıcının kelimeleri ve çalışma sayfaları
     * yalnızca [deleteUserWords] true ise silinir; kalırlarsa sayfalar "çalışılmadı" durumuna döner.
     */
    suspend fun resetProgress(deleteUserWords: Boolean) {
        ensureInitialized()
        val size = studySize.first()
        val images = db.withTransaction {
            val mine = if (deleteUserWords) words.all().filter { it.isUser } else emptyList()
            words.clearProgress()
            db.results().deleteAll()
            ydsExams.deleteAllQuestions()
            ydsExams.deleteAllExams()
            grammarProgress.deleteAll()
            grammarQuizResults.deleteAll()
            studies.clearDone()
            if (deleteUserWords) {
                words.deleteAllUserWords()
                studies.deleteAllWords()
                studies.deleteAll()
            }
            state.put(
                aligned(AppStateEntity(contentVersion = WordImporter.CONTENT_VERSION, lastDailyReview = today()), size)
            )
            mine.mapNotNull { it.imageFile }
        }
        images.forEach { deleteImage(it) }
        memoryRecentExam.value = emptySet()
        poolCache = null
        wordIdIndexCache = null
    }

    // ---------------------------------------------------------------- kullanıcı kelimeleri

    fun userWordsFlow(): Flow<List<Word>> = words.userWordsFlow().map { l -> l.map { it.toDomain() } }

    /** [id] null ise yeni kelime ekler, değilse o kullanıcı kelimesini günceller. */
    suspend fun saveUserWord(
        id: Int?, word: String, turkish: String, example: String, imagePath: String?,
        pronunciation: String = "",
    ): SaveResult {
        val w = word.trim().replace(Regex("\\s+"), " ")
        val tr = TurkishMeaning.format(turkish)
        val ex = example.trim()
        if (w.isEmpty() || tr.isEmpty()) return SaveResult.MissingFields
        var oldImage: String? = null
        val result = db.withTransaction {
            val all = words.all()
            WordKeys.findDuplicate(w, all.map { it.toDomain() }, exceptId = id)
                ?.let { return@withTransaction SaveResult.Duplicate(it) }
            val old = id?.let { i -> all.firstOrNull { it.id == i && it.isUser } }
            val entity = (old ?: WordEntity(
                id = maxOf(WordEntity.FIRST_USER_ID, (words.maxUserId() ?: 0) + 1),
                word = w, turkish = tr, pronunciation = "", exampleEn = "", exampleTr = "", answerForm = "",
                imageFile = null, emoji = null, needsReview = false,
                groupIndex = WordEntity.NO_GROUP, position = 0, isUser = true,
            )).copy(
                word = w, turkish = tr, pronunciation = pronunciation.trim(), exampleEn = ex,
                answerForm = WordKeys.answerFormIn(ex, w), imageFile = imagePath,
            )
            if (old != null) {
                oldImage = old.imageFile.takeIf { it != imagePath }
                words.update(entity)
            } else {
                words.insert(entity)
            }
            SaveResult.Saved(entity.id)
        }
        oldImage?.let { deleteImage(it) }
        if (result is SaveResult.Saved) {
            poolCache = null
            wordIdIndexCache = null
        }
        return result
    }

    suspend fun deleteUserWord(id: Int) {
        val image = words.byIds(listOf(id)).firstOrNull { it.isUser }?.imageFile
        db.withTransaction {
            words.deleteUserWord(id)
            studies.removeWord(id)
            state.get()?.let { state.put(it.withProgress(StudyRules.onUserWordDeleted(it.toProgress(), id))) }
        }
        image?.let { deleteImage(it) }
        poolCache = null
        wordIdIndexCache = null
    }

    /** Galeriden seçilen görseli küçültüp uygulamanın kendi klasörüne kopyalar; okunamazsa null. */
    suspend fun importImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_PX) sample *= 2
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val bitmap = upright(decoded, uri)
            val file = File(imageDir().apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            file.absolutePath
        }.getOrNull()
    }

    /** Telefon fotoğraflarında yön bilgisi EXIF'te durur; kopyada kaybolmasın diye görsel döndürülür. */
    private fun upright(bitmap: Bitmap, uri: Uri): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** Kaydedilmeden vazgeçilen görsel kopyasını da temizler. Yalnızca kendi klasörümüzdeki dosya silinir. */
    fun deleteImage(path: String) {
        val file = File(path)
        if (file.parentFile == imageDir()) file.delete()
    }

    private fun imageDir() = File(context.filesDir, "user_images")

    fun recentQuizResultsFlow(): Flow<List<QuizResultEntity>> = db.results().allFlow()

    // ---------------------------------------------------------------- Benim Çalışmam

    fun userStudiesFlow(): Flow<List<UserStudySummary>> = studies.summaries()

    fun myStudyWordIdsFlow(): Flow<Set<Int>> = studies.allWordIdsFlow().map { it.toSet() }

    suspend fun createUserStudy(name: String, wordIds: List<Int>): Long? {
        val unique = wordIds.distinct()
        if (unique.isEmpty()) return null
        val limit = studySize.first()
        val capped = unique.take(limit)
        return db.withTransaction {
            val id = studies.insert(
                UserStudyEntity(name = name.trim().ifEmpty { "Benim Çalışmam" }, createdAt = System.currentTimeMillis()),
            )
            studies.insertWords(
                capped.shuffled().mapIndexed { i, w -> UserStudyWordEntity(id, w, position = i) },
            )
            id
        }
    }

    suspend fun renameUserStudy(id: Long, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        studies.rename(id, trimmed)
        onLocalMutation()
        return true
    }

    /**
     * Kelimeyi kullanıcının en güncel açık "Benim Çalışmam" sayfasına ekler (sayfa yoksa oluşturur).
     * Ayarlar'da seçili çalışma başına kelime sayısı ([studySize]) üst sınır olarak korunur.
     */
    suspend fun addWordToMyStudy(wordId: Int): AddToMyStudyResult {
        val limit = studySize.first()
        val result = db.withTransaction {
            val all = studies.allStudies().sortedByDescending { it.id }
            val target = all.firstOrNull() ?: run {
                val now = System.currentTimeMillis()
                val newId = studies.insert(UserStudyEntity(name = "Benim Çalışmam", createdAt = now))
                UserStudyEntity(id = newId, name = "Benim Çalışmam", createdAt = now)
            }
            val existingIds = studies.wordIdsOf(target.id)
            if (wordId in existingIds) {
                return@withTransaction AddToMyStudyResult.AlreadyInStudy(target.name)
            }
            if (existingIds.size >= limit) {
                return@withTransaction AddToMyStudyResult.LimitReached(target.name, limit)
            }
            val nextPos = (studies.maxPosition(target.id) ?: -1) + 1
            studies.insertWord(UserStudyWordEntity(studyId = target.id, wordId = wordId, position = nextPos, done = false))
            AddToMyStudyResult.Added(target.name, existingIds.size + 1, limit)
        }
        if (result is AddToMyStudyResult.Added) onLocalMutation()
        return result
    }

    suspend fun deleteUserStudy(id: Long) = db.withTransaction {
        studies.removeWordsOf(id)
        studies.delete(id)
    }

    // ---------------------------------------------------------------- Web / JSON Eşitleme

    /**
     * Web (Supabase) uygulamasına tek tıkla aktarılabilecek veya başka bir Android cihaza
     * yüklenebilecek tam JSON yedeği üretir (INTERNET izni gerektirmez).
     */
    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        ensureInitialized()
        val size = studySize.first()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        BackupCodec.encode(
            words = words.all(),
            state = state.get(),
            studies = studies.allStudies(),
            studyWords = studies.allStudyWords(),
            studySize = size,
            exportedAtIso = iso,
        )
    }

    /**
     * Web uygulamasından veya başka bir Android yedek dosyasından gelen JSON verisini
     * mevcut ilerlemeyi bozmadan (non-destructive merge) Room'a birleştirir.
     */
    suspend fun importBackupJson(json: String): BackupCodec.ImportSummary = withContext(Dispatchers.IO) {
        ensureInitialized()
        val snapshot = BackupCodec.decode(json)
        val size = studySize.first()
        var userWordsAdded = 0
        var progressMerged = 0
        var studiesAdded = 0

        db.withTransaction {
            val existing = words.all()
            val byId = existing.associateBy { it.id }.toMutableMap()
            val byNorm = existing.associateBy { WordKeys.normalize(it.word) }.toMutableMap()
            var nextUserId = maxOf(WordEntity.FIRST_USER_ID, (words.maxUserId() ?: 0) + 1)
            val legacyIdToLocalId = HashMap<Int, Int>()
            val updatedEntities = ArrayList<WordEntity>()

            for (rec in snapshot.words) {
                val norm = WordKeys.normalize(rec.word)
                val target = if (!rec.isUser && rec.id != null && byId.containsKey(rec.id)) {
                    byId[rec.id]
                } else {
                    byNorm[norm]
                }

                if (target != null) {
                    if (rec.id != null) legacyIdToLocalId[rec.id] = target.id
                    val merged = target.copy(
                        studied = target.studied || rec.studied,
                        inReviewList = if (rec.studied) rec.inReviewList else (target.inReviewList || rec.inReviewList),
                        isFavorite = target.isFavorite || rec.isFavorite,
                        isStuck = target.isStuck || rec.isStuck,
                        timesCorrect = maxOf(target.timesCorrect, rec.timesCorrect),
                        timesWrong = maxOf(target.timesWrong, rec.timesWrong),
                    )
                    if (merged != target) {
                        updatedEntities += merged
                        byId[merged.id] = merged
                        byNorm[norm] = merged
                        progressMerged++
                    }
                } else {
                    val assignedId = nextUserId++
                    val entity = WordEntity(
                        id = assignedId,
                        word = rec.word,
                        turkish = rec.turkish,
                        pronunciation = rec.pronunciation,
                        exampleEn = rec.exampleEn,
                        exampleTr = rec.exampleTr,
                        answerForm = WordKeys.answerFormIn(rec.exampleEn, rec.word).ifBlank { rec.answerForm },
                        imageFile = null,
                        emoji = rec.emoji ?: "📝",
                        needsReview = false,
                        groupIndex = WordEntity.NO_GROUP,
                        position = 0,
                        studied = rec.studied,
                        inReviewList = rec.inReviewList,
                        timesCorrect = rec.timesCorrect,
                        timesWrong = rec.timesWrong,
                        exampleGlosses = rec.exampleGlosses,
                        grammarNote = rec.grammarNote,
                        isFavorite = rec.isFavorite,
                        isStuck = rec.isStuck,
                        isUser = true,
                        frequencyRank = 0,
                        partOfSpeech = rec.partOfSpeech,
                        usageFunction = rec.usageFunction,
                        usageReason = rec.usageReason,
                    )
                    words.insert(entity)
                    byId[assignedId] = entity
                    byNorm[norm] = entity
                    if (rec.id != null) legacyIdToLocalId[rec.id] = assignedId
                    userWordsAdded++
                }
            }

            if (updatedEntities.isNotEmpty()) {
                updatedEntities.chunked(500).forEach { words.insertAll(it) }
            }

            if (snapshot.userStudies.isNotEmpty()) {
                val existingStudyNames = studies.allStudies().map { it.name.trim().lowercase(Locale.ROOT) }.toMutableSet()
                val legacyStudyMap = HashMap<Long, Long>()
                for (st in snapshot.userStudies) {
                    val key = st.name.trim().lowercase(Locale.ROOT)
                    if (key in existingStudyNames) continue
                    val newId = studies.insert(UserStudyEntity(name = st.name.trim(), createdAt = st.createdAt))
                    legacyStudyMap[st.id] = newId
                    existingStudyNames += key
                    studiesAdded++
                }
                val newLinks = snapshot.userStudyWords.mapNotNull { sw ->
                    val newStudyId = legacyStudyMap[sw.studyId] ?: return@mapNotNull null
                    val localWordId = legacyIdToLocalId[sw.wordId] ?: sw.wordId.takeIf { byId.containsKey(it) }
                        ?: return@mapNotNull null
                    UserStudyWordEntity(newStudyId, localWordId, sw.position, sw.done)
                }
                if (newLinks.isNotEmpty()) {
                    studies.insertWords(newLinks.distinctBy { it.studyId to it.wordId })
                }
            }

            snapshot.appState?.let { incoming ->
                val cur = state.get() ?: AppStateEntity()
                val mergedState = cur.copy(
                    completedStudies = maxOf(cur.completedStudies, incoming.completedStudies),
                    totalAnswered = maxOf(cur.totalAnswered, incoming.totalAnswered),
                    totalCorrect = maxOf(cur.totalCorrect, incoming.totalCorrect),
                    lastDailyReview = incoming.lastDailyReview ?: cur.lastDailyReview,
                )
                state.put(aligned(mergedState, size))
            } ?: run {
                state.get()?.let { state.put(aligned(it, size)) }
            }
        }

        poolCache = null
        wordIdIndexCache = null
        BackupCodec.ImportSummary(userWordsAdded, progressMerged, studiesAdded)
    }

    private companion object {
        const val MAX_IMAGE_PX = 800
    }
}
