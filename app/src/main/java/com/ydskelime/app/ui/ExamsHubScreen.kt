package com.ydskelime.app.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers

/**
 * Sınavlar merkez ekranı:
 *  1. 5 şıklı çevrimdışı YDS Deneme Sınavı (çalışılan kelimelerden)
 *  2. Yazma Sınavı (yazma + dinle ve yaz)
 *  3. Tamamlanmış çalışma sınavlarını tekrar çözme listesi
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamsHubScreen(
    repo: Repository,
    onBack: () -> Unit,
    onStartYdsExam: (YdsExamSize) -> Unit,
    onTypingExam: () -> Unit,
    onRetakeGroup: (Int) -> Unit,
    onRetakeUserStudy: (Long) -> Unit,
) {
    val stats by remember { repo.statsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val completedGroups by remember { repo.completedGroupsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val userStudies by remember { repo.userStudiesFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    var selectedSize by rememberSaveable { mutableStateOf(YdsExamSize.MINI) }

    Scaffold(topBar = { TopBar("Sınavlar", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            val st = stats
            val groups = completedGroups
            val uStudies = userStudies
            if (st == null || groups == null || uStudies == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Sınavlar yükleniyor…")
                    }
                }
                return@ResponsiveBox
            }
            val doneUserStudies = remember(uStudies) { uStudies.filter { it.done > 0 } }
            val ydsReady = st.studied >= YdsExamGenerator.MIN_STUDIED_WORDS

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "yds_exam_card") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "YDS Deneme Sınavı (5 Şıklı)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Çalıştığın kelimelerden çevrimdışı 5 şıklı (A-E) YDS denemesi: " +
                                    "boşluk doldurma, edat/bağlaç, çeviri, yakın anlam ve paragraf anlama.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "Çalışılmış kelime: ${st.studied}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                YdsExamSize.entries.forEach { size ->
                                    FilterChip(
                                        selected = selectedSize == size,
                                        onClick = { selectedSize = size },
                                        enabled = ydsReady,
                                        label = { Text("${size.label} (${size.approxTotal})") },
                                    )
                                }
                            }
                            ActionButton(
                                color = ActionColor.EXAM,
                                text = "YDS Denemesini Başlat",
                                icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                onClick = { onStartYdsExam(selectedSize) },
                                enabled = ydsReady,
                            )
                            if (!ydsReady) {
                                Text(
                                    "YDS Deneme Sınavı için en az ${YdsExamGenerator.MIN_STUDIED_WORDS} kelime çalışmış olmalısın (şu an ${st.studied}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item(key = "typing_exam_card") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Yazma ve Dinleme Sınavı",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Çalıştığın kelimeleri klavyeyle yazarak veya dinleyip yazarak pekiştir.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            ActionButton(
                                color = ActionColor.BY_TYPE,
                                text = "Yazma Sınavı",
                                icon = rememberVectorPainter(Icons.Filled.Create),
                                onClick = onTypingExam,
                            )
                        }
                    }
                }

                item(key = "retake_header") {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Tamamlanan Çalışma Sınavları",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Önceden tamamladığın çalışma sınavlarını istediğin zaman tekrar çözebilirsin. " +
                                "Tekrar çözmek yeni çalışma kilit sayacını değiştirmez.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (groups.isEmpty() && doneUserStudies.isEmpty()) {
                    item(key = "retake_empty") {
                        AppCard {
                            Text(
                                "Henüz tamamladığın bir çalışma sınavı yok. Ana ekrandan yeni bir çalışma tamamladığında burada listelenir.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(groups, key = { "group_${it.groupIndex}" }) { g ->
                        RetakeRowCard(
                            title = "Çalışma ${g.groupIndex + 1}",
                            subtitle = "${g.wordCount} kelime • Hazır çalışma sınavı",
                            onRetake = { onRetakeGroup(g.groupIndex) },
                        )
                    }
                    items(doneUserStudies, key = { "ustudy_${it.id}" }) { s ->
                        RetakeRowCard(
                            title = s.name,
                            subtitle = "${s.done} / ${s.total} kelime çalışıldı • Benim Çalışmam",
                            onRetake = { onRetakeUserStudy(s.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RetakeRowCard(title: String, subtitle: String, onRetake: () -> Unit) {
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onRetake) {
                Text("Tekrar Çöz")
            }
        }
    }
}
