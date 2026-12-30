package com.ydskelime.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.ui.theme.correctGreen
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers
import java.util.Locale

/** Genel Tekrar, Cümle Tamamlama Sınavı ve Yazma Sınavı için soru sayısı seçimi. */
@Composable
fun CountPickerScreen(
    repo: Repository, title: String, intro: String, color: ActionColor,
    onBack: () -> Unit, onStart: (Int?) -> Unit,
    eligibleCount: (suspend () -> Int)? = null,
) {
    var studied by remember { mutableStateOf<Int?>(null) }
    var wrongCount by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        studied = eligibleCount?.invoke() ?: repo.studiedWordIds().size
        wrongCount = repo.reviewListIds().size
    }
    Scaffold(topBar = { TopBar(title, onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val n = studied ?: return@Column
            if (n == 0) {
                Text("Henüz çalışılmış kelime yok. Önce bir çalışma tamamla.")
                return@Column
            }
            Text(intro)
            Text("Çalışılmış kelime: $n. Önce Yanlış Cevap Tekrarları'ndaki $wrongCount kelimeden çalışılmış olanlar sorulur.")
            Text("Kaç soru olsun?", style = MaterialTheme.typography.titleMedium)
            val icon = rememberVectorPainter(Icons.Filled.PlayArrow)
            listOf(20, 50).filter { it < n }.forEach { c -> ActionButton(color, "$c soru", icon, { onStart(c) }) }
            ActionButton(color, "Tümü ($n soru)", icon, { onStart(null) })
        }
    }
}

@Composable
fun StatsScreen(repo: Repository, onBack: () -> Unit) {
    val stats by remember { repo.statsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val timeline by remember { repo.statsTimelineFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val recentQuizzes by remember { repo.recentQuizResultsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val ydsExams by remember { repo.ydsExamsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val grammarQuizzes by remember { repo.grammarQuizResultsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val examTotalByTime = remember(ydsExams) { ydsExams.associate { it.createdAt to it.totalQuestions } }
    val dateFmt = remember { SimpleDateFormat("dd.MM.yyyy", Locale("tr", "TR")) }
    Scaffold(topBar = { TopBar("İstatistik", onBack) }) { pad ->
        val s = stats ?: return@Scaffold
        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "stat_learned") {
                    StatCard(
                        "Öğrenilen kelime",
                        "${s.learned} / ${s.totalWords}",
                        "Çalışılmış ve Yanlış Cevap Tekrarları'nda olmayan kelimeler",
                    )
                }
                item(key = "stat_studies") {
                    StatCard("Tamamlanan çalışma", s.completedStudies.toString(), "Çalışılan kelime: ${s.studied}")
                }
                item(key = "stat_accuracy") {
                    StatCard(
                        "Doğruluk oranı",
                        if (s.totalAnswered == 0) "—" else String.format(Locale("tr"), "%%%.1f", s.accuracy * 100),
                        "${s.totalCorrect} doğru / ${s.totalAnswered} cevap",
                    )
                }
                item(key = "stat_review") {
                    StatCard("Yanlış Cevap Tekrarları", s.reviewListSize.toString(), "Henüz öğrenilmemiş kelimeler")
                }
                timeline?.let { t ->
                    item(key = "stat_progress_chart") {
                        ProgressChartSection(t)
                    }
                }
                item(key = "stat_recent_quizzes") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Son Quiz Oturumları (${recentQuizzes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (recentQuizzes.isEmpty()) {
                                Text(
                                    "Henüz tamamlanmış quiz oturumu yok.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                recentQuizzes.take(15).forEachIndexed { idx, r ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    val totalForLabel = examTotalByTime[r.finishedAt] ?: (r.correct + r.wrong)
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            "${QuizKind.displayLabel(r.kind, totalForLabel)} • ${dateFmt.format(Date(r.finishedAt))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "✓${r.correct}  ✗${r.wrong}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (r.wrong == 0) correctGreen else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (grammarQuizzes.isNotEmpty()) {
                    item(key = "stat_grammar_quizzes") {
                        AppCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Gramer Bölüm Sınavları (${grammarQuizzes.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                grammarQuizzes.take(10).forEachIndexed { idx, g ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            "Gramer Bölüm Sınavı • ${g.category}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "%${g.scorePercent} (${g.correctCount}/${g.totalQuestions})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, sub: String) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}
