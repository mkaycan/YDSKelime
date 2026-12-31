package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.ReviewLists
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.SyncUiState
import com.ydskelime.app.domain.ActivityRecord
import com.ydskelime.app.domain.DashboardMetrics
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StatsTimeRange
import com.ydskelime.app.ui.theme.correctGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * YDS Mind v6.0 — Profil & İstatistik Merkezi (Sekme 5):
 * Kullanıcı oturum/senkron durumu, zaman filtreli istatistikler (Bugün / 7G / 30G / Tümü),
 * ilerleme grafiği, son quiz & gramer oturumları, hızlı Karanlık Mod anahtarı,
 * Kelimelerim kısayolu ve Tüm Ayarlar bağlantısı.
 */
@Composable
fun ProfileHubScreen(
    repo: Repository,
    settings: SettingsStore,
    cloudSync: CloudSyncManager?,
    onOpenSettings: () -> Unit,
    onOpenReviewHub: () -> Unit,
    onOpenAuth: () -> Unit,
) {
    val stats by remember { repo.statsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val timeline by remember { repo.statsTimelineFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val lists by remember { repo.reviewListsFlow() }.collectAsState(ReviewLists(), Dispatchers.Main.immediate)
    val recentQuizzes by remember { repo.recentQuizResultsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val ydsExams by remember { repo.ydsExamsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val grammarProgress by remember { repo.grammarProgressFlow() }.collectAsState(emptyMap(), Dispatchers.Main.immediate)
    val grammarQuizzes by remember { repo.grammarQuizResultsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val syncState by (cloudSync?.uiState?.collectAsState(SyncUiState(), Dispatchers.Main.immediate)
        ?: remember { mutableStateOf(SyncUiState()) })
    val themeMode by remember { settings.theme }.collectAsState(ThemeMode.SYSTEM, Dispatchers.Main.immediate)
    val isDarkNow = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isGuest = cloudSync != null && syncState.isGuest
    val scope = rememberCoroutineScope()

    var selectedPeriod by remember { mutableStateOf(StatsTimeRange.DAYS_7) }
    val dateFmt = remember { SimpleDateFormat("dd.MM.yyyy", Locale("tr", "TR")) }
    val examTotalByTime = remember(ydsExams) { ydsExams.associate { it.createdAt to it.totalQuestions } }

    val activities = remember(recentQuizzes) {
        recentQuizzes.map { ActivityRecord(it.finishedAt, it.kind, it.correct + it.wrong, it.correct) }
    }
    val grammarDoneTimes = remember(grammarProgress) {
        grammarProgress.values.filter { it.completed && it.completedAt > 0L }.map { it.completedAt }
    }
    val examTimes = remember(ydsExams) { ydsExams.map { it.createdAt } }

    val periodStats = remember(selectedPeriod, activities, grammarDoneTimes, examTimes) {
        DashboardMetrics.computePeriodStats(selectedPeriod, activities, grammarDoneTimes, examTimes)
    }
    val streak = remember(activities, grammarDoneTimes, examTimes) {
        DashboardMetrics.computeStreak(activities.map { it.timestampMs } + grammarDoneTimes + examTimes)
    }

    Scaffold(
        topBar = {
            BrandTopBar {
                androidx.compose.material3.IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Ayarlar")
                }
            }
        },
    ) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Kullanıcı Profil & Bulut Kartı
                item(key = "profile_identity") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        when {
                                            isGuest -> "Misafir Kullanıcı"
                                            !syncState.displayName.isNullOrBlank() -> syncState.displayName!!
                                            !syncState.email.isNullOrBlank() -> syncState.email!!
                                            else -> "YDS Mind Öğrencisi"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        when {
                                            isGuest -> "Sınırlı misafir erişimi"
                                            syncState.signedIn -> syncState.email ?: "Bulut hesabı aktif"
                                            else -> "Çevrimdışı yerel profil"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        "${streak.currentStreak} gün seri",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (cloudSync != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (syncState.signedIn) {
                                        OutlinedButton(
                                            onClick = { scope.launch { cloudSync.syncNow() } },
                                            enabled = !syncState.syncing,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(if (syncState.syncing) "Eşitleniyor…" else "Şimdi Eşitle")
                                        }
                                    } else {
                                        Button(
                                            onClick = onOpenAuth,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Text("Giriş Yap / Kayıt Ol")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Filled.Settings, null, Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Tüm Ayarlar")
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Zaman Filtreli İstatistik Özeti (Bugün / Son 7 Gün / Son 30 Gün / Tümü)
                item(key = "period_filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Performans Özeti",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatsTimeRange.entries.forEach { p ->
                                FilterChip(
                                    selected = selectedPeriod == p,
                                    onClick = { selectedPeriod = p },
                                    label = { Text(p.label, fontWeight = FontWeight.SemiBold) },
                                )
                            }
                        }
                    }
                }

                item(key = "period_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MiniMetricCard(
                                label = "Çözülen Soru",
                                value = periodStats.totalAnswered.toString(),
                                sub = "${periodStats.completedSessions} oturum",
                                modifier = Modifier.weight(1f),
                            )
                            MiniMetricCard(
                                label = "Doğruluk Oranı",
                                value = if (periodStats.totalAnswered == 0) "—" else "%${periodStats.accuracyPercent}",
                                sub = "${periodStats.totalCorrect} doğru",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MiniMetricCard(
                                label = "Tamamlanan Gramer",
                                value = periodStats.completedGrammar.toString(),
                                sub = "${grammarProgress.values.count { it.completed }} / 42 toplam",
                                modifier = Modifier.weight(1f),
                            )
                            MiniMetricCard(
                                label = "YDS Deneme",
                                value = periodStats.completedExams.toString(),
                                sub = "Öğrenilen: ${stats?.learned ?: 0}",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 3. Hızlı Karanlık Mod & Kelimelerim
                item(key = "quick_theme_and_words") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Karanlık Mod", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                                        else if (themeMode == ThemeMode.SYSTEM) "Sistem temasını takip ediyor"
                                        else if (isDarkNow) "Karanlık tema aktif" else "Aydınlık tema aktif",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isGuest) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Switch(
                                        checked = isDarkNow,
                                        onCheckedChange = { dark ->
                                            scope.launch { settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
                                        },
                                    )
                                }
                            }
                        }

                        HubModuleRow(
                            icon = Icons.Filled.Star,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = "Kelimelerim",
                            subtitle = "Favori: ${lists.favorite.size} · Takılan: ${lists.stuck.size} · Yanlış: ${lists.wrong.size}",
                            onClick = onOpenReviewHub,
                        )
                    }
                }

                // 4. İlerleme Grafiği
                timeline?.let { t ->
                    item(key = "profile_progress_chart") {
                        ProgressChartSection(t)
                    }
                }

                // 5. Son Quiz Oturumları
                item(key = "profile_recent_quizzes") {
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
                                recentQuizzes.take(12).forEachIndexed { idx, r ->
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
                    item(key = "profile_grammar_quizzes") {
                        AppCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Gramer Konu Sınavları (${grammarQuizzes.size})",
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
                                            g.category,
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
private fun MiniMetricCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
