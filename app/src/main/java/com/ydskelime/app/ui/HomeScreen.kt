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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
    onFind: () -> Unit,
    onMyStudies: () -> Unit,
    onTypingExam: () -> Unit,
    onReview: (ReviewTab) -> Unit,
    onGeneralReview: () -> Unit,
    onAddWord: () -> Unit,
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
        val lists = ui.lists
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProgressCard(p)
            val locked = gate != StudyGate.OPEN
            ActionButton(
                ActionColor.NEW_STUDY, "Yeni Çalışma (${ui.studySize} kelime)",
                rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                { onStart(QuizKind.STUDY) }, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled = !locked,
            )
            GateCard(gate, p, onStart)
            SectionTitle("Çalış")
            TileRow {
                ActionTile(ActionColor.NEW_STUDY, "Benim Çalışmam", rememberVectorPainter(Icons.Filled.Person), onMyStudies, it)
                ActionTile(ActionColor.EXAM, "Yazma Sınavı", rememberVectorPainter(Icons.Filled.Create), onTypingExam, it)
            }
            SectionTitle("Tekrar et")
            TileRow {
                ActionTile(
                    ActionColor.REVIEW, "Tekrar", rememberVectorPainter(Icons.AutoMirrored.Filled.List),
                    { onReview(ReviewTab.STUCK) }, it,
                )
                ActionTile(
                    ActionColor.GENERAL_REVIEW, "Genel Tekrar", rememberVectorPainter(Icons.Filled.Refresh), onGeneralReview, it,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewTab.entries.forEach { tab ->
                    ActionButton(
                        tab.color, "${tab.label} (${tab.words(lists).size})", tab.icon(),
                        { onReview(tab) }, Modifier.weight(1f), compact = true,
                    )
                }
            }
            SectionTitle("Kelimelerim")
            TileRow {
                ActionTile(ActionColor.FIND, "Kelime Bul", rememberVectorPainter(Icons.Filled.Search), onFind, it)
                ActionTile(ActionColor.ADD_WORD, "Kelime Ekle", rememberVectorPainter(Icons.Filled.Add), onAddWord, it)
            }
            ActionButton(ActionColor.STATS, "İstatistik", painterResource(R.drawable.ic_stats), onStats)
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
        }
    }
}
/** Yeni çalışma kilitliyse nedenini ve kilidi açan düğmeyi gösterir. */
@Composable
fun GateCard(gate: StudyGate, p: StudyProgress, onStart: (QuizKind) -> Unit) {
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
                else -> Unit
            }
        }
    }
}
