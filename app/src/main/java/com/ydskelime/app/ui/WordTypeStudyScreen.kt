package com.ydskelime.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers

private enum class TypeFilter(val label: String) {
    ALL("Tümü"),
    UNSTUDIED("Çalışılmadı"),
    STUDIED("Çalışıldı"),
}

/** "Türüne Göre Çalış": sözcük türüne göre filtreleme, inceleme ve çalışma başlatma. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordTypeStudyScreen(
    repo: Repository,
    onBack: () -> Unit,
    onStartType: (WordType) -> Unit,
    onStartGate: (QuizKind) -> Unit,
    onOpenCard: (Int) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    val allWords by remember { repo.allWordsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val status by remember { repo.statusFlow() }.collectAsState(StudyStatus(), Dispatchers.Main.immediate)
    val size by repo.studySize.collectAsState(Grouping.DEFAULT_SIZE, Dispatchers.Main.immediate)
    var selected by rememberSaveable { mutableStateOf(WordType.NOUN) }
    var filter by rememberSaveable { mutableStateOf(TypeFilter.UNSTUDIED) }

    Scaffold(topBar = { TopBar("Türüne Göre Çalış", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            val pool = allWords ?: return@ResponsiveBox
            val byType = remember(pool) {
                WordType.entries.associateWith { t ->
                    pool.filter { !it.isUser && it.partOfSpeech == t.code }.sortedBy { it.word.lowercase() }
                }
            }
            val typeWords = byType[selected].orEmpty()
            val studiedCount = remember(typeWords) { typeWords.count { it.studied } }
            val unstudiedCount = typeWords.size - studiedCount
            val visible = remember(typeWords, filter) {
                when (filter) {
                    TypeFilter.ALL -> typeWords
                    TypeFilter.UNSTUDIED -> typeWords.filter { !it.studied }
                    TypeFilter.STUDIED -> typeWords.filter { it.studied }
                }
            }
            val wordQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.WORD_STUDY)
            val locked = status.userGate != StudyGate.OPEN || wordQuotaLocked

            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Sözcük türü seç", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WordType.entries.forEach { t ->
                        val count = byType[t]?.size ?: 0
                        FilterChip(
                            selected = t == selected,
                            onClick = { selected = t },
                            label = { Text("${t.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ActionColor.BY_TYPE.container,
                                selectedLabelColor = ActionColor.BY_TYPE.content,
                            ),
                        )
                    }
                }
                AppCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${selected.label} — $studiedCount / ${typeWords.size} kelime çalışıldı",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        AppProgress(if (typeWords.isEmpty()) 0f else studiedCount.toFloat() / typeWords.size)
                        val batch = minOf(size, unstudiedCount)
                        val disabledReason = when {
                            wordQuotaLocked -> GuestQuotaState.LIMIT_REACHED_MESSAGE
                            locked && status.userGate == StudyGate.DAILY_REVIEW ->
                                "Çalışma kilitli: önce günlük hızlı tekrarı bitir."
                            locked && status.userGate == StudyGate.MANDATORY_EXAM ->
                                "Çalışma kilitli: önce zorunlu YDS denemesini bitir."
                            locked ->
                                "Çalışma kilitli: önce zorunlu tekrarı bitir."
                            unstudiedCount == 0 ->
                                "Bu türdeki tüm kelimeleri çalıştın."
                            else -> null
                        }
                        if (isGuest && !wordQuotaLocked) {
                            Text(
                                guestQuota.remainingBadge(GuestQuotaCategory.WORD_STUDY),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (disabledReason != null && !wordQuotaLocked) {
                            Text(
                                disabledReason, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ActionButton(
                            ActionColor.BY_TYPE,
                            if (batch > 0) "${selected.label} çalış ($batch kelime)" else "${selected.label} tamamlandı",
                            rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                            { onStartType(selected) },
                            enabled = !locked && unstudiedCount > 0,
                        )
                        if (wordQuotaLocked) {
                            GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                        }
                    }
                }
                if (locked) GateCard(status.userGate, status.progress, onStartGate, onStartMandatoryExam)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TypeFilter.entries.forEach { f ->
                        FilterChip(
                            selected = f == filter,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                        )
                    }
                }
                if (visible.isEmpty()) {
                    Text(
                        when (filter) {
                            TypeFilter.UNSTUDIED -> "Bu türde çalışılmamış kelime kalmadı."
                            TypeFilter.STUDIED -> "Bu türde henüz çalışılmış kelime yok."
                            TypeFilter.ALL -> "Bu türde kelime bulunamadı."
                        },
                        Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text("${visible.size} kelime", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(Modifier.weight(1f)) {
                        items(visible, key = { it.id }) { w ->
                            WordRow(w, onClick = { onOpenCard(w.id) })
                        }
                    }
                }
            }
        }
    }
}
