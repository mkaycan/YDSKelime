package com.ydskelime.app.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.ReviewLists
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.StudyProgress
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HomeUi(
    val ready: Boolean = false,
    val status: StudyStatus = StudyStatus(),
    val lists: ReviewLists = ReviewLists(),
    val studySize: Int = Grouping.DEFAULT_SIZE,
)

class HomeViewModel(private val repo: Repository) : ViewModel() {
    private val _ui = MutableStateFlow(HomeUi())
    val ui: StateFlow<HomeUi> = _ui

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            combine(repo.statusFlow(), repo.reviewListsFlow(), repo.studySize) { s, l, n -> HomeUi(true, s, l, n) }
                .collect { _ui.value = it }
        }
    }

    /** Uygulama gece açık kaldıysa gün değişimini yakalar. */
    fun onResume() {
        viewModelScope.launch { repo.onAppOpened() }
    }
}

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onStart: (QuizKind) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
    onReviewHub: () -> Unit,
    onByType: () -> Unit,
    onMyStudies: () -> Unit,
    onExams: () -> Unit,
    onGrammar: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    Scaffold(topBar = {
        TopBar("YDS Kelime") {
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Ayarlar") }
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
                ProgressCard(p)
                val locked = gate != StudyGate.OPEN
                ActionButton(
                    ActionColor.NEW_STUDY, "Yeni Çalışma (${ui.studySize} kelime)",
                    rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                    { onStart(QuizKind.STUDY) }, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled = !locked,
                )
                GateCard(gate, p, onStart, onStartMandatoryExam)
                SectionTitle("Çalış ve Tekrar Et")
                TileRow {
                    ActionTile(ActionColor.REVIEW, "Tekrar", rememberVectorPainter(Icons.Filled.Refresh), onReviewHub, it)
                    ActionTile(
                        ActionColor.BY_TYPE, "Türüne Göre Çalış",
                        rememberVectorPainter(Icons.AutoMirrored.Filled.List), onByType, it,
                    )
                }
                TileRow {
                    ActionTile(ActionColor.NEW_STUDY, "Benim Çalışmam", rememberVectorPainter(Icons.Filled.Person), onMyStudies, it)
                    ActionTile(ActionColor.EXAM, "Sınavlar", rememberVectorPainter(Icons.Filled.Create), onExams, it)
                }
                TileRow {
                    ActionTile(ActionColor.GRAMMAR, "Gramer", rememberVectorPainter(Icons.Filled.Info), onGrammar, it)
                    ActionTile(ActionColor.STATS, "İstatistik", painterResource(R.drawable.ic_stats), onStats, it)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
)

/** Eşit boyda iki kare; biri iki satıra taşarsa öteki de uzar. */
@Composable
private fun TileRow(content: @Composable RowScope.(Modifier) -> Unit) = Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp),
) { content(Modifier.weight(1f).fillMaxHeight()) }

@Composable
private fun ProgressCard(p: StudyProgress) {
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val frac = if (p.groupCount == 0) 0f else p.nextGroup.toFloat() / p.groupCount
            Text("İlerleme", style = MaterialTheme.typography.titleMedium, color = on)
            Text("Çalışma ${p.nextGroup} / ${p.groupCount}", style = MaterialTheme.typography.headlineSmall, color = on)
            AppProgress(frac)
            Text(
                "Zorunlu tekrara kadar: ${p.studiesSinceReview} / ${StudyRules.STUDIES_BEFORE_REVIEW} çalışma",
                style = MaterialTheme.typography.bodyMedium, color = on,
            )
            val (nextExamSize, remainingForExam) = StudyRules.nextMandatoryExamInfo(p)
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
