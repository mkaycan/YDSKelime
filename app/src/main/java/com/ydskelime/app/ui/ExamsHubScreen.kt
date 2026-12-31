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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.YdsExamEntity
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.YdsBank
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sınavlar merkez ekranı:
 *  1. Bağımsız 5 şıklı çevrimdışı YDS Deneme Sınavı (tekrarsız yeni soru üretimi + tükenme bildirimi)
 *  2. Geçmiş Deneme Sınavları arşivi (inceleme ve yeniden çözme)
 *  3. Yazma Sınavı (yazma + dinle ve yaz)
 *  4. Tamamlanmış çalışma sınavlarını tekrar çözme listesi
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamsHubScreen(
    repo: Repository,
    onBack: () -> Unit,
    onStartYdsExam: (YdsExamSize, Boolean) -> Unit,
    onResumeYdsDraft: () -> Unit = {},
    onReviewYdsExam: (Long) -> Unit,
    onReplayYdsExam: (Long) -> Unit,
    onSentenceCompletion: () -> Unit,
    onTypingExam: () -> Unit,
    onRetakeGroup: (Int) -> Unit,
    onRetakeUserStudy: (Long) -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    val stats by remember { repo.statsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val studyStatus by remember { repo.statusFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val completedGroups by remember { repo.completedGroupsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val userStudies by remember { repo.userStudiesFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val pastYdsExams by remember { repo.ydsExamsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val usageMap by remember { repo.ydsUsageFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val activeDraft by remember { repo.ydsDraftFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val scope = rememberCoroutineScope()
    var ydsBank by remember { mutableStateOf<YdsBank?>(null) }
    var selectedSize by rememberSaveable { mutableStateOf(YdsExamSize.MINI) }

    LaunchedEffect(repo) {
        ydsBank = repo.ydsBank()
    }

    Scaffold(topBar = {
        if (onOpenProfile != null) RootTabTopBar("Sınavlar", onOpenProfile)
        else TopBar("Sınavlar", onBack)
    }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            val st = stats
            val groups = completedGroups
            val uStudies = userStudies
            val pastExams = pastYdsExams
            val usage = usageMap
            val bank = ydsBank
            if (st == null || groups == null || uStudies == null || pastExams == null || usage == null || bank == null) {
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
            val effectiveSize = if (isGuest) YdsExamSize.MINI else selectedSize
            val availability = remember(bank, effectiveSize, usage) {
                YdsExamGenerator(bank).availability(effectiveSize, usage)
            }
            val miniQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.MINI_EXAM)
            val sentenceQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.SENTENCE_COMPLETION)
            val writingQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.WRITING_LISTENING)
            val progress = studyStatus?.progress
            val mandatoryExamSize = progress?.let { StudyRules.pendingMandatoryExamSize(it) }
            val nextExamInfo = progress?.let { StudyRules.nextMandatoryExamInfo(it) }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                activeDraft?.let { draft ->
                    item(key = "resume_draft_card") {
                        AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Kaldığın Yerden Devam Et",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "${draft.size.label} (${draft.totalQuestions} soru) • Soru ${draft.currentIndex + 1}/${draft.totalQuestions} • %${draft.progressPercent}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                AppProgress(draft.progressPercent / 100f)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    androidx.compose.material3.Button(
                                        onClick = onResumeYdsDraft,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Denemeye Devam Et", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { scope.launch { repo.saveYdsDraft(null) } },
                                    ) {
                                        Text("Temizle")
                                    }
                                }
                            }
                        }
                    }
                }
                if (mandatoryExamSize != null && ydsReady) {
                    item(key = "mandatory_exam_banner") {
                        AppCard(color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Zorunlu Deneme Sınavı Zamanı!",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    "${StudyRules.pendingMandatoryExamMilestone(progress)} çalışma eşiğine ulaştın. " +
                                        "Yeni çalışmaya geçmek için ${mandatoryExamSize.label} (${mandatoryExamSize.approxTotal} soru) sınavını tamamla.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                ActionButton(
                                    color = ActionColor.EXAM,
                                    text = "Zorunlu ${mandatoryExamSize.label} Başlat (${mandatoryExamSize.approxTotal})",
                                    icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                    onClick = { onStartYdsExam(mandatoryExamSize, true) },
                                )
                            }
                        }
                    }
                }
                item(key = "yds_exam_card") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "YDS Deneme Sınavı (5 Şıklı)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Kart ve quiz cümlelerinden tamamen bağımsız, 6 bölümlü ve 5 şıklı (A-E) YDS denemesi: " +
                                    "boşluk doldurma, edat/bağlaç, Cloze Test (paragraf boşluk), çeviri, yakın anlam ve paragraf anlama.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "Çalışılmış kelime: ${st.studied} • Yeni bağımsız soru: ${availability.freshQuestions} / ${availability.totalQuestions}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (nextExamInfo != null && mandatoryExamSize == null) {
                                Text(
                                    "Zorunlu döngü (7/14/28 çalışma): Sıradaki ${nextExamInfo.first.label} (${nextExamInfo.first.approxTotal} soru) için ${nextExamInfo.second} çalışma kaldı.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                YdsExamSize.entries.forEach { size ->
                                    val sizeAllowed = !isGuest || size == YdsExamSize.MINI
                                    FilterChip(
                                        selected = effectiveSize == size,
                                        onClick = { if (sizeAllowed) selectedSize = size },
                                        enabled = ydsReady && sizeAllowed,
                                        label = {
                                            Text(
                                                if (!sizeAllowed) "${size.label} (${size.approxTotal}) 🔒"
                                                else "${size.label} (${size.approxTotal})",
                                            )
                                        },
                                    )
                                }
                            }
                            if (isGuest) {
                                Text(
                                    "${guestQuota.remainingBadge(GuestQuotaCategory.MINI_EXAM)} • ${GuestQuotaState.GUEST_EXAM_SIZE_LOCKED_MESSAGE}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (miniQuotaLocked) {
                                ActionButton(
                                    color = ActionColor.EXAM,
                                    text = "YDS Denemesini Başlat",
                                    icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                    onClick = {},
                                    enabled = false,
                                )
                                GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                            } else if (!ydsReady) {
                                ActionButton(
                                    color = ActionColor.EXAM,
                                    text = "YDS Denemesini Başlat",
                                    icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                    onClick = {},
                                    enabled = false,
                                )
                                Text(
                                    "YDS Deneme Sınavı için en az ${YdsExamGenerator.MIN_STUDIED_WORDS} kelime çalışmış olmalısın (şu an ${st.studied}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (availability.hasEnoughFresh) {
                                ActionButton(
                                    color = ActionColor.EXAM,
                                    text = "YDS Denemesini Başlat",
                                    icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                    onClick = { onStartYdsExam(effectiveSize, false) },
                                )
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (availability.completelyExhausted) {
                                            "Tüm bağımsız deneme soruları çözüldü. En eski ve en az çözülen sorulardan dengeli yeni bir deneme ile devam edebilirsin."
                                        } else {
                                            "Seçilen boyut için yeni bağımsız sorular tükendi veya yetersiz (kalan yeni soru: ${availability.freshQuestions}). En eski ve en az çözülen sorulardan dengeli devam edebilirsin."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                                ActionButton(
                                    color = ActionColor.EXAM,
                                    text = "En Eski / En Az Çözülenlerden Devam Et",
                                    icon = rememberVectorPainter(Icons.Filled.Refresh),
                                    onClick = { onStartYdsExam(effectiveSize, true) },
                                )
                            }
                        }
                    }
                }

                item(key = "yds_history_header") {
                    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Geçmiş Deneme Sınavları (${pastExams.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Tamamladığın YDS deneme sınavlarını tarih, puan ve cevaplarınla inceleyebilir veya aynı sınavı yeniden çözebilirsin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (pastExams.isEmpty()) {
                    item(key = "yds_history_empty") {
                        AppCard {
                            Text(
                                "Henüz kayıtlı bir YDS deneme sınavın yok. İlk denemeni tamamladığında burada listelenir.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(pastExams, key = { "yds_hist_${it.id}" }) { exam ->
                        PastYdsExamCard(
                            exam = exam,
                            onReview = { onReviewYdsExam(exam.id) },
                            onReplay = { onReplayYdsExam(exam.id) },
                            replayEnabled = !miniQuotaLocked,
                        )
                    }
                }

                item(key = "sentence_completion_card") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Cümle Tamamlama (Boşluk Doldurma)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Çalıştığın kelimelerin örnek cümlelerindeki boşlukları doğru kelimeyle tamamlayarak bağlam içinde pekiştir.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (isGuest) {
                                Text(
                                    guestQuota.remainingBadge(GuestQuotaCategory.SENTENCE_COMPLETION),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ActionButton(
                                color = ActionColor.GENERAL_REVIEW,
                                text = "Cümle Tamamlama Sınavı",
                                icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                onClick = onSentenceCompletion,
                                enabled = !sentenceQuotaLocked,
                            )
                            if (sentenceQuotaLocked) {
                                GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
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
                            if (isGuest) {
                                Text(
                                    guestQuota.remainingBadge(GuestQuotaCategory.WRITING_LISTENING),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ActionButton(
                                color = ActionColor.BY_TYPE,
                                text = "Yazma Sınavı",
                                icon = rememberVectorPainter(Icons.Filled.Create),
                                onClick = onTypingExam,
                                enabled = !writingQuotaLocked,
                            )
                            if (writingQuotaLocked) {
                                GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                            }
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

internal fun formatExamDate(epochMs: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date(epochMs))

@Composable
private fun PastYdsExamCard(
    exam: YdsExamEntity,
    onReview: () -> Unit,
    onReplay: () -> Unit,
    replayEnabled: Boolean = true,
) {
    val sizeLabel = remember(exam.sizeName) { YdsExamSize.fromName(exam.sizeName).label }
    val dateText = remember(exam.createdAt) { formatExamDate(exam.createdAt) }
    val tag = if (exam.sourceExamId != null) " • Yeniden Çözüm" else ""

    AppCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$sizeLabel$tag",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        "%${exam.scorePercent}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(
                "$dateText • ${exam.totalQuestions} soru • ${exam.correctCount} Doğru / ${exam.wrongCount} Yanlış / ${exam.blankCount} Boş",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReview, modifier = Modifier.weight(1f)) {
                    Text("İncele")
                }
                OutlinedButton(onClick = onReplay, enabled = replayEnabled, modifier = Modifier.weight(1f)) {
                    Text("Yeniden Çöz")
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
