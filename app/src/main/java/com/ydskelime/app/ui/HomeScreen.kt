package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.ReviewLists
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.Stats
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.ActivityRecord
import com.ydskelime.app.domain.DailyTasksSummary
import com.ydskelime.app.domain.DashboardMetrics
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.PeriodStatsSummary
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StatsTimeRange
import com.ydskelime.app.domain.StreakSummary
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.StudyProgress
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.TargetExamOption
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalExtendedColors
import com.ydskelime.app.ui.theme.correctGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUi(
    val ready: Boolean = false,
    val status: StudyStatus = StudyStatus(),
    val stats: Stats? = null,
    val lists: ReviewLists = ReviewLists(),
    val studySize: Int = Grouping.DEFAULT_SIZE,
    val nextGrammarTopicId: String? = null,
    val nextGrammarTitle: String? = null,
    val grammarDone: Int = 0,
    val grammarTotal: Int = 0,
    val targetExam: TargetExamOption = DashboardMetrics.DEFAULT_TARGET_EXAM,
    val daysRemaining: Int = 0,
    val targetScore: Int = DashboardMetrics.DEFAULT_TARGET_SCORE,
    val streak: StreakSummary = StreakSummary(0, false, null, emptyList()),
    val dailyTasks: DailyTasksSummary = DailyTasksSummary(emptyList(), 0, 3),
    val weeklyStats: PeriodStatsSummary = PeriodStatsSummary(StatsTimeRange.DAYS_7, 0, 0, 0, 0, 0, 0),
    val wordOfTheDay: Word? = null,
)

class HomeViewModel(
    private val repo: Repository,
    private val settings: SettingsStore? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow(HomeUi())
    val ui: StateFlow<HomeUi> = _ui

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            val topics = repo.grammarTopics()
            val pool = withContext(Dispatchers.IO) { repo.pool() }

            val coreFlow = combine(
                repo.statusFlow(),
                repo.statsFlow(),
                repo.reviewListsFlow(),
                repo.studySize,
                repo.grammarProgressFlow(),
            ) { s, st, l, n, gProg ->
                CoreHomeBundle(s, st, l, n, gProg)
            }

            val activityFlow = combine(
                repo.recentQuizResultsFlow(),
                repo.ydsExamsFlow(),
                settings?.targetExamId ?: flowOf(DashboardMetrics.DEFAULT_TARGET_EXAM.id),
                settings?.targetScore ?: flowOf(DashboardMetrics.DEFAULT_TARGET_SCORE),
            ) { quizzes, exams, examId, targetScore ->
                ActivityHomeBundle(quizzes, exams, examId, targetScore)
            }

            combine(coreFlow, activityFlow) { core, act ->
                val todayIso = repo.todayDateIso()
                val done = topics.count { core.gProg[it.id]?.completed == true }
                val nextTopic = topics.firstOrNull { core.gProg[it.id]?.completed != true } ?: topics.firstOrNull()
                val targetExam = DashboardMetrics.findExamOption(act.examId)
                val daysLeft = DashboardMetrics.daysUntilExam(targetExam.dateIso, todayIso)

                val quizActs = act.quizzes.map {
                    ActivityRecord(it.finishedAt, it.kind, it.correct + it.wrong, it.correct)
                }
                val gramTimes = core.gProg.values.filter { it.completed && it.completedAt > 0L }.map { it.completedAt }
                val examTimes = act.exams.map { it.createdAt }

                val streak = DashboardMetrics.computeStreak(quizActs.map { it.timestampMs } + gramTimes + examTimes)
                val dailyTasks = DashboardMetrics.computeDailyTasks(quizActs, gramTimes)
                val weekly = DashboardMetrics.computePeriodStats(StatsTimeRange.DAYS_7, quizActs, gramTimes, examTimes)
                val wotd = DashboardMetrics.wordOfTheDay(pool, todayIso)

                HomeUi(
                    ready = true,
                    status = core.status,
                    stats = core.stats,
                    lists = core.lists,
                    studySize = core.studySize,
                    nextGrammarTopicId = nextTopic?.id,
                    nextGrammarTitle = nextTopic?.title,
                    grammarDone = done,
                    grammarTotal = topics.size,
                    targetExam = targetExam,
                    daysRemaining = daysLeft,
                    targetScore = act.targetScore,
                    streak = streak,
                    dailyTasks = dailyTasks,
                    weeklyStats = weekly,
                    wordOfTheDay = wotd,
                )
            }.collect { _ui.value = it }
        }
    }

    fun setTargetExam(examId: String) {
        viewModelScope.launch { settings?.setTargetExamId(examId) }
    }

    fun setTargetScore(score: Int) {
        viewModelScope.launch { settings?.setTargetScore(score) }
    }

    /** Uygulama gece açık kaldıysa gün değişimini yakalar. */
    fun onResume() {
        viewModelScope.launch { repo.onAppOpened() }
    }

    private data class CoreHomeBundle(
        val status: StudyStatus,
        val stats: Stats,
        val lists: ReviewLists,
        val studySize: Int,
        val gProg: Map<String, com.ydskelime.app.data.GrammarProgressEntity>,
    )

    private data class ActivityHomeBundle(
        val quizzes: List<com.ydskelime.app.data.QuizResultEntity>,
        val exams: List<com.ydskelime.app.data.YdsExamEntity>,
        val examId: String,
        val targetScore: Int,
    )
}

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onStart: (QuizKind) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
    onStartGrammarStudy: (String?) -> Unit = {},
    onOpenWord: (Int) -> Unit = {},
    onReviewHub: () -> Unit,
    onByType: () -> Unit,
    onMyStudies: () -> Unit,
    onExams: () -> Unit,
    onGrammar: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit = {},
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showTargetDialog by remember { mutableStateOf(false) }
    var dailyCardTab by remember { mutableIntStateOf(0) } // 0 = Bugünkü Görevler, 1 = Günün Kelimesi
    val speaker = LocalSpeaker.current

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }

    if (showTargetDialog) {
        TargetGoalDialog(
            currentExamId = ui.targetExam.id,
            currentScore = ui.targetScore,
            onPickExam = { vm.setTargetExam(it) },
            onPickScore = { vm.setTargetScore(it) },
            onDismiss = { showTargetDialog = false },
        )
    }

    Scaffold(topBar = {
        BrandTopBar(
            navigationIcon = { ProfileTopBarButton(onProfile) },
        ) {
            if (ui.ready) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(
                        "${ui.streak.currentStreak} gün",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }) { pad ->
        if (!ui.ready) {
            Column(Modifier.fillMaxSize().padding(pad), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Kelimeler hazırlanıyor…")
            }
            return@Scaffold
        }
        val p = ui.status.progress
        val gate = ui.status.gate
        ResponsiveBox(Modifier.padding(pad)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. YDS Mind Odak Hero Kartı (Haftalık Başarı + Hedef Sınav Geri Sayımı + İlerleme)
                FocusHeroCard(
                    progress = p,
                    weekly = ui.weeklyStats,
                    targetExam = ui.targetExam,
                    daysRemaining = ui.daysRemaining,
                    targetScore = ui.targetScore,
                    onEditTarget = { showTargetDialog = true },
                )

                if (isGuest) {
                    AppCard(color = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Misafir Modu (Sınırlı Erişim)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                TextButton(onClick = onOpenAuth) { Text("Giriş Yap →") }
                            }
                            Text(
                                "Kelime: ${guestQuota.remaining(GuestQuotaCategory.WORD_STUDY)}/3 · " +
                                    "Gramer: ${guestQuota.remaining(GuestQuotaCategory.GRAMMAR_STUDY)}/3 · " +
                                    "Mini Deneme: ${guestQuota.remaining(GuestQuotaCategory.MINI_EXAM)}/1",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                // 2. Birincil Çalışma CTA'ları (Yeni Kelime Çalışması + Yeni Gramer Çalışması)
                val wordQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.WORD_STUDY)
                val grammarQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.GRAMMAR_STUDY)
                val locked = gate != StudyGate.OPEN || wordQuotaLocked
                val wordButtonLabel = if (isGuest) {
                    "Yeni Kelime Çalışması (${ui.studySize} kelime · ${guestQuota.remainingBadge(GuestQuotaCategory.WORD_STUDY)})"
                } else {
                    "Yeni Kelime Çalışması (${ui.studySize} kelime)"
                }
                ActionButton(
                    ActionColor.NEW_STUDY,
                    wordButtonLabel,
                    rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                    { onStart(QuizKind.STUDY) },
                    Modifier.fillMaxWidth().heightIn(min = 58.dp),
                    enabled = !locked,
                )
                if (wordQuotaLocked) {
                    GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                }
                val grammarButtonLabel = if (isGuest) {
                    "Yeni Gramer Çalışması (${guestQuota.remainingBadge(GuestQuotaCategory.GRAMMAR_STUDY)})"
                } else {
                    "Yeni Gramer Çalışması"
                }
                ActionButton(
                    ActionColor.GRAMMAR,
                    grammarButtonLabel,
                    rememberVectorPainter(if (grammarQuotaLocked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                    { onStartGrammarStudy(ui.nextGrammarTopicId) },
                    Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    enabled = !grammarQuotaLocked,
                )
                if (grammarQuotaLocked && !wordQuotaLocked) {
                    GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                }
                if (ui.grammarTotal > 0 && ui.nextGrammarTitle != null) {
                    Text(
                        "Sıradaki gramer kartı (${ui.grammarDone}/${ui.grammarTotal}): ${ui.nextGrammarTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                GateCard(gate, p, onStart, onStartMandatoryExam)

                // 3. Günlük Seri & Rozet Çizelgesi
                StreakTimelineCard(ui.streak)

                // 4. Sekmeli Kart: Bugünkü Görevler | Günün Kelimesi
                DailyPlanAndWordCard(
                    activeTab = dailyCardTab,
                    onTabChange = { dailyCardTab = it },
                    dailyTasks = ui.dailyTasks,
                    wordOfTheDay = ui.wordOfTheDay,
                    onSpeak = { speaker?.speak(it) },
                    onOpenWord = onOpenWord,
                )

                // 5. 2x2 Kelime İstatistikleri Izgarası
                SectionTitle("Kelime İstatistikleri")
                val st = ui.stats
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatGridBox(
                        value = (st?.studied ?: 0).toString(),
                        label = "Çalışılan",
                        onClick = onStats,
                        modifier = Modifier.weight(1f),
                    )
                    StatGridBox(
                        value = (st?.learned ?: 0).toString(),
                        label = "Öğrenilen",
                        onClick = onStats,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatGridBox(
                        value = (ui.lists.wrong.size + ui.lists.stuck.size).toString(),
                        label = "Zorlanılan",
                        onClick = onReviewHub,
                        modifier = Modifier.weight(1f),
                    )
                    StatGridBox(
                        value = ui.lists.favorite.size.toString(),
                        label = "Favori",
                        onClick = onReviewHub,
                        modifier = Modifier.weight(1f),
                    )
                }

                // 6. Hızlı Çalışma Modülleri (İnce tek sütunlu kompakt kutucuklar)
                SectionTitle("Çalış ve Tekrar Et")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactActionStrip(
                        color = ActionColor.FAVORITE,
                        title = "Kelimelerim",
                        badge = "${ui.lists.favorite.size + ui.lists.stuck.size + ui.lists.wrong.size}",
                        icon = rememberVectorPainter(Icons.Filled.Star),
                        onClick = onReviewHub,
                    )
                    CompactActionStrip(
                        color = ActionColor.REVIEW,
                        title = "Tekrar",
                        badge = if (ui.lists.wrong.isNotEmpty()) "${ui.lists.wrong.size} yanlış" else null,
                        icon = rememberVectorPainter(Icons.Filled.Refresh),
                        onClick = onReviewHub,
                    )
                    CompactActionStrip(
                        color = ActionColor.BY_TYPE,
                        title = "Türüne Göre Çalış",
                        icon = rememberVectorPainter(Icons.AutoMirrored.Filled.List),
                        onClick = onByType,
                    )
                    CompactActionStrip(
                        color = ActionColor.NEW_STUDY,
                        title = "Benim Çalışmam",
                        icon = rememberVectorPainter(Icons.Filled.Person),
                        onClick = onMyStudies,
                    )
                    CompactActionStrip(
                        color = ActionColor.EXAM,
                        title = "Sınavlar",
                        icon = rememberVectorPainter(Icons.Filled.Create),
                        onClick = onExams,
                    )
                    CompactActionStrip(
                        color = ActionColor.GRAMMAR,
                        title = "Gramer",
                        badge = if (ui.grammarTotal > 0) "${ui.grammarDone}/${ui.grammarTotal}" else null,
                        icon = rememberVectorPainter(Icons.Filled.Info),
                        onClick = onGrammar,
                    )
                    CompactActionStrip(
                        color = ActionColor.STATS,
                        title = "İstatistik",
                        icon = painterResource(R.drawable.ic_stats),
                        onClick = onStats,
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusHeroCard(
    progress: StudyProgress,
    weekly: PeriodStatsSummary,
    targetExam: TargetExamOption,
    daysRemaining: Int,
    targetScore: Int,
    onEditTarget: () -> Unit,
) {
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "Son 7 Günlük Başarı",
                        style = MaterialTheme.typography.labelMedium,
                        color = on.copy(alpha = 0.85f),
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "%${weekly.accuracyPercent}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = on,
                        )
                        Text(
                            "${weekly.totalAnswered} soru çözüldü",
                            style = MaterialTheme.typography.bodySmall,
                            color = on.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
                Surface(
                    onClick = onEditTarget,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        "Hedef $targetScore+",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Hedef Sınav Geri Sayım Şeridi
            Surface(
                onClick = onEditTarget,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                targetExam.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "Sınav tarihini değiştirmek için dokun",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "$daysRemaining gün",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            val frac = if (progress.groupCount == 0) 0f else progress.nextGroup.toFloat() / progress.groupCount
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Çalışma ${progress.nextGroup} / ${progress.groupCount}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = on,
                )
                Text(
                    "Tekrar: ${progress.studiesSinceReview}/${StudyRules.STUDIES_BEFORE_REVIEW}",
                    style = MaterialTheme.typography.labelMedium,
                    color = on.copy(alpha = 0.9f),
                )
            }
            AppProgress(frac)
            val (nextExamSize, remainingForExam) = StudyRules.nextMandatoryExamInfo(progress)
            Text(
                if (remainingForExam == 0) {
                    "Zorunlu ${nextExamSize.label} (${nextExamSize.approxTotal} soru) seni bekliyor."
                } else {
                    "Sıradaki zorunlu deneme (${nextExamSize.label} • ${nextExamSize.approxTotal} soru): $remainingForExam çalışma kaldı"
                },
                style = MaterialTheme.typography.bodySmall,
                color = on.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun StreakTimelineCard(streak: StreakSummary) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Günlük Seri: ${streak.currentStreak} gün",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                val next = streak.nextMilestone
                Text(
                    if (next != null) "${(next.days - streak.currentStreak).coerceAtLeast(1)} gün sonra ${next.title}"
                    else "Tüm seri hedefleri tamam!",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (streak.currentStreak == 0) {
                Text(
                    "Serini başlat: Bugün 1 kelime çalışması yap veya 1 gramer konusu tamamla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                streak.milestones.forEach { m ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(
                                    if (m.reached) correctGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (m.reached) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(
                                    "${m.days}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            m.title,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (m.reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (m.reached) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyPlanAndWordCard(
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    dailyTasks: DailyTasksSummary,
    wordOfTheDay: Word?,
    onSpeak: (String) -> Unit,
    onOpenWord: (Int) -> Unit,
) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = activeTab == 0,
                    onClick = { onTabChange(0) },
                    label = { Text("Bugünkü Görevler (${dailyTasks.completedCount}/${dailyTasks.totalCount})") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = activeTab == 1,
                    onClick = { onTabChange(1) },
                    label = { Text("Günün Kelimesi") },
                    modifier = Modifier.weight(1f),
                )
            }

            if (activeTab == 0) {
                AppProgress(dailyTasks.progress)
                dailyTasks.tasks.forEach { task ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(
                                    if (task.done) correctGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (task.done) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                task.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (wordOfTheDay != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                wordOfTheDay.word,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (wordOfTheDay.pronunciation.isNotBlank()) {
                                Text(
                                    "Okunuşu: ${wordOfTheDay.pronunciation}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(onClick = { onSpeak(wordOfTheDay.word) }) {
                            Text("Dinle")
                        }
                    }
                    Text(
                        wordOfTheDay.turkish,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (wordOfTheDay.exampleEn.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(wordOfTheDay.exampleEn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                if (wordOfTheDay.exampleTr.isNotBlank()) {
                                    Text(
                                        wordOfTheDay.exampleTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = { onOpenWord(wordOfTheDay.id) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Kelime Kartını Aç →", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatGridBox(
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TargetGoalDialog(
    currentExamId: String,
    currentScore: Int,
    onPickExam: (String) -> Unit,
    onPickScore: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hedef Sınav ve Puan", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Hazırlandığın sınavı seç:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                DashboardMetrics.DEFAULT_TARGET_EXAMS.forEach { exam ->
                    val selected = exam.id == currentExamId
                    Surface(
                        onClick = { onPickExam(exam.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(exam.label, fontWeight = FontWeight.Bold)
                            Text(exam.dateIso, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Hedef puanın:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(70, 80, 85, 90).forEach { sc ->
                        FilterChip(
                            selected = sc == currentScore,
                            onClick = { onPickScore(sc) },
                            label = { Text("$sc+") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tamam") }
        },
    )
}

@Composable
private fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
)

/** Ana ekranda daha az yer kaplayan ince, tek sütunlu çalışma satırı. */
@Composable
private fun CompactActionStrip(
    color: ActionColor,
    title: String,
    icon: Painter,
    onClick: () -> Unit,
    badge: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = color.container,
                modifier = Modifier.size(30.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = color.content, modifier = Modifier.size(17.dp))
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!badge.isNullOrBlank()) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Eşit boyda iki kare; biri iki satıra taşarsa öteki de uzar. */
@Composable
private fun TileRow(content: @Composable RowScope.(Modifier) -> Unit) = Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp),
) { content(Modifier.weight(1f).fillMaxHeight()) }

/** Yeni çalışma kilitliyse nedenini ve kilidi açan düğmeyi gösterir. */
@Composable
fun GateCard(
    gate: StudyGate,
    p: StudyProgress,
    onStart: (QuizKind) -> Unit,
    onStartMandatoryExam: ((YdsExamSize) -> Unit)? = null,
) {
    val reason = StudyRules.gateReason(gate, p) ?: return
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (gate == StudyGate.ALL_STUDIED) Icons.Filled.Star else Icons.Filled.Lock,
                    contentDescription = null,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    if (gate == StudyGate.ALL_STUDIED) "Tüm kelimeler çalışıldı" else "Yeni çalışma kilitli",
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(reason)
            when (gate) {
                StudyGate.DAILY_REVIEW -> ActionButton(
                    ActionColor.REVIEW, "Günlük Hızlı Tekrarı Başlat", rememberVectorPainter(Icons.Filled.Refresh),
                    { onStart(QuizKind.DAILY_REVIEW) },
                )
                StudyGate.MANDATORY_REVIEW -> ActionButton(
                    ActionColor.REVIEW, "Zorunlu Tekrarı Başlat", rememberVectorPainter(Icons.Filled.Refresh),
                    { onStart(QuizKind.MANDATORY_REVIEW) },
                )
                StudyGate.MANDATORY_EXAM -> {
                    val reqSize = StudyRules.pendingMandatoryExamSize(p) ?: YdsExamSize.MINI
                    ActionButton(
                        ActionColor.EXAM,
                        "Zorunlu ${reqSize.label} (${reqSize.approxTotal} soru)",
                        rememberVectorPainter(Icons.Filled.Create),
                        { onStartMandatoryExam?.invoke(reqSize) },
                        enabled = onStartMandatoryExam != null,
                    )
                }
                else -> Unit
            }
        }
    }
}
