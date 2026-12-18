package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.YdsExamRecord
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private enum class ReviewFilter(val label: String) {
    ALL("Tümü"),
    WRONG("Yanlışlar"),
    BLANK("Boşlar"),
    CORRECT("Doğrular"),
}

sealed interface YdsReviewUi {
    data object Loading : YdsReviewUi
    data object NotFound : YdsReviewUi
    data class Ready(
        val record: YdsExamRecord,
        val breakdown: List<SectionBreakdown>,
    ) : YdsReviewUi
}

class YdsExamReviewViewModel(
    private val repo: Repository,
    private val examId: Long,
) : ViewModel() {
    private val _ui = MutableStateFlow<YdsReviewUi>(YdsReviewUi.Loading)
    val ui: StateFlow<YdsReviewUi> = _ui

    init {
        viewModelScope.launch {
            val rec = repo.ydsExamRecord(examId)
            if (rec == null) {
                _ui.value = YdsReviewUi.NotFound
                return@launch
            }
            val breakdown = YdsSection.entries.mapNotNull { sec ->
                val list = rec.answers.filter { it.question.section == sec }
                if (list.isEmpty()) null else SectionBreakdown(
                    section = sec,
                    correct = list.count { it.correct },
                    wrong = list.count { it.isWrong },
                    blank = list.count { it.isBlank },
                    total = list.size,
                )
            }
            _ui.value = YdsReviewUi.Ready(rec, breakdown)
        }
    }
}

/** Kayıtlı geçmiş bir YDS deneme sınavının tüm soru, kullanıcı cevabı ve doğru cevap inceleme ekranı. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YdsExamReviewScreen(
    vm: YdsExamReviewViewModel,
    onBack: () -> Unit,
    onReplay: (Long) -> Unit,
    onOpenCard: (Int) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(ReviewFilter.ALL) }

    Scaffold(topBar = { TopBar("Deneme İncelemesi", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            when (val s = ui) {
                YdsReviewUi.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Deneme kaydı yükleniyor…")
                    }
                }
                YdsReviewUi.NotFound -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Bu deneme sınavı kaydı bulunamadı.", textAlign = TextAlign.Center)
                    Button(onClick = onBack) { Text("Geri Dön") }
                }
                is YdsReviewUi.Ready -> {
                    val exam = s.record.exam
                    val indexed = remember(s.record) { s.record.answers.mapIndexed { i, a -> i to a } }
                    val filtered = remember(indexed, filter) {
                        when (filter) {
                            ReviewFilter.ALL -> indexed
                            ReviewFilter.WRONG -> indexed.filter { it.second.isWrong }
                            ReviewFilter.BLANK -> indexed.filter { it.second.isBlank }
                            ReviewFilter.CORRECT -> indexed.filter { it.second.correct }
                        }
                    }
                    val dateText = remember(exam.createdAt) { formatExamDate(exam.createdAt) }
                    val sizeLabel = remember(exam.sizeName) { YdsExamSize.fromName(exam.sizeName).label }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "review_summary") {
                            AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        "$sizeLabel • $dateText",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "%${exam.scorePercent} (${exam.correctCount} / ${exam.totalQuestions})",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "${exam.correctCount} Doğru • ${exam.wrongCount} Yanlış • ${exam.blankCount} Boş",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        item(key = "review_replay_btn") {
                            Button(
                                onClick = { onReplay(exam.id) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Bu Sınavı Yeniden Çöz")
                            }
                        }

                        item(key = "review_breakdown") {
                            AppCard {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Bölüm Dağılımı", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    s.breakdown.forEach { b ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(b.section.label, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                "${b.correct}D / ${b.wrong}Y / ${b.blank}B",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "review_filters") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val counts = mapOf(
                                    ReviewFilter.ALL to exam.totalQuestions,
                                    ReviewFilter.WRONG to exam.wrongCount,
                                    ReviewFilter.BLANK to exam.blankCount,
                                    ReviewFilter.CORRECT to exam.correctCount,
                                )
                                ReviewFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = filter == f,
                                        onClick = { filter = f },
                                        label = { Text("${f.label} (${counts[f] ?: 0})") },
                                    )
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item(key = "review_filtered_empty") {
                                AppCard {
                                    Text(
                                        "Bu filtreye uyan soru bulunmuyor.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        } else {
                            items(filtered, key = { (pos, _) -> "rev_q_$pos" }) { (pos, ans) ->
                                ReviewQuestionCard(
                                    number = pos + 1,
                                    answer = ans,
                                    onOpenCard = onOpenCard,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewQuestionCard(
    number: Int,
    answer: YdsAnswer,
    onOpenCard: (Int) -> Unit,
) {
    val q = answer.question
    val statusText = when {
        answer.correct -> "Doğru"
        answer.isBlank -> "Boş"
        else -> "Yanlış"
    }
    val statusBg = when {
        answer.correct -> MaterialTheme.colorScheme.secondaryContainer
        answer.isBlank -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val statusFg = when {
        answer.correct -> MaterialTheme.colorScheme.onSecondaryContainer
        answer.isBlank -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    AppCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Soru $number • ${q.section.shortLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(color = statusBg, contentColor = statusFg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }

            if (!q.passageText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!q.passageTitle.isNullOrBlank()) {
                            Text(q.passageTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(q.passageText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Text(q.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)

            q.options.forEachIndexed { idx, opt ->
                val letter = YdsExamGenerator.OPTION_LETTERS.getOrElse(idx) { "${idx + 1}" }
                val isCorrect = idx == q.correctIndex
                val isChosen = idx == answer.selectedIndex
                val bg = when {
                    isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                    isChosen -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                }
                val fg = when {
                    isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                    isChosen -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val border = when {
                    isCorrect -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                    isChosen -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
                    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                }
                val suffix = when {
                    isCorrect && isChosen -> " (Senin cevabın • Doğru)"
                    isCorrect -> " (Doğru cevap)"
                    isChosen -> " (Senin cevabın)"
                    else -> ""
                }
                Surface(
                    color = bg,
                    contentColor = fg,
                    border = border,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "$letter) $opt$suffix",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCorrect || isChosen) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            Text(
                "Açıklama: ${q.explanation}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            q.wordId?.let { wid ->
                OutlinedButton(onClick = { onOpenCard(wid) }) {
                    Text("Kelime Kartını Aç")
                }
            }
        }
    }
}
