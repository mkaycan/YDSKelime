package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.ReviewLists
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.LocalExtendedColors
import kotlinx.coroutines.Dispatchers

/**
 * YDS Mind v6.0 — Kelimeler Merkezi (Sekme 2):
 * Acil tekrar uyarısı, Kaldığın Yer kartı, Kelimelerim (Favori/Takılan/Yanlış),
 * Türüne Göre Çalış, Benim Çalışmam, Genel Tekrar, Kelime Bul ve Kelime Ekle tek çatıda.
 */
@Composable
fun WordsHubScreen(
    repo: Repository,
    onStartStudy: (QuizKind) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit,
    onOpenReviewHub: () -> Unit,
    onOpenByType: () -> Unit,
    onOpenMyStudies: () -> Unit,
    onOpenGeneralReview: () -> Unit,
    onOpenFind: () -> Unit,
    onOpenAddWord: () -> Unit,
    onOpenProfile: () -> Unit = {},
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    val status by remember { repo.statusFlow() }.collectAsState(StudyStatus(), Dispatchers.Main.immediate)
    val lists by remember { repo.reviewListsFlow() }.collectAsState(ReviewLists(), Dispatchers.Main.immediate)
    val studySize by repo.studySize.collectAsState(Grouping.DEFAULT_SIZE, Dispatchers.Main.immediate)
    val userStudies by remember { repo.userStudiesFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)

    val ext = LocalExtendedColors.current
    val p = status.progress
    val gate = status.gate
    val wordQuotaLocked = isGuest && guestQuota.isExhausted(GuestQuotaCategory.WORD_STUDY)
    val locked = gate != StudyGate.OPEN || wordQuotaLocked

    Scaffold(
        topBar = {
            BrandTopBar(navigationIcon = { ProfileTopBarButton(onOpenProfile) })
        },
    ) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "words_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Kelimeler",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            "YDS öncelikli 3.109 kelime havuzu ve kişisel çalışma listelerin",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Acil Tekrar Uyarı Bandı
                if (lists.wrong.isNotEmpty()) {
                    item(key = "urgent_review_banner") {
                        Surface(
                            onClick = onOpenReviewHub,
                            shape = RoundedCornerShape(18.dp),
                            color = ext.tacticBg,
                            border = BorderStroke(1.dp, ext.tacticBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ext.tacticBorder.copy(alpha = 0.2f),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = ext.tacticHeader,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${lists.wrong.size} kelime tekrar bekliyor",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.tacticHeader,
                                    )
                                    Text(
                                        "Yanlış bildiğin kelimeleri pekiştirerek kalıcı hâle getir",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.tacticText,
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = ext.tacticHeader,
                                )
                            }
                        }
                    }
                }

                // Vurgulu "Kaldığın Yer" Çalışma Kartı
                item(key = "continue_study_hero") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        "KALDIĞIN YER",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Text(
                                    "Çalışma ${p.completedStudies} / ${p.groupCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                )
                            }
                            Text(
                                "Yeni Kelime Çalışması ($studySize kelime)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                "Önce çift taraflı interlineer kartlar, ardından 30 soruluk akıllı quiz",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                            )
                            AppProgress(
                                if (p.groupCount == 0) 0f else p.completedStudies.toFloat() / p.groupCount,
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = {
                                    if (wordQuotaLocked) onOpenAuth()
                                    else onStartStudy(QuizKind.STUDY)
                                },
                                enabled = !locked || wordQuotaLocked,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    if (wordQuotaLocked) "Devam Etmek İçin Giriş Yap"
                                    else if (locked) "Önce Bekleyen Tekrarı Tamamla"
                                    else "Çalışmaya Başla",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                if (gate != StudyGate.OPEN) {
                    item(key = "words_gate_card") {
                        GateCard(gate, p, onStartStudy, onStartMandatoryExam)
                    }
                }

                item(key = "words_categories_title") {
                    Text(
                        "Kelime Modülleri",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }

                item(key = "mod_my_words") {
                    HubModuleRow(
                        icon = Icons.Filled.Star,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = "Kelimelerim",
                        subtitle = "Favori: ${lists.favorite.size} · Takılan: ${lists.stuck.size} · Yanlış: ${lists.wrong.size}",
                        onClick = onOpenReviewHub,
                    )
                }

                item(key = "mod_by_type") {
                    HubModuleRow(
                        icon = Icons.AutoMirrored.Filled.List,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        title = "Türüne Göre Çalış",
                        subtitle = "İsim, Fiil, Sıfat, Zarf, Edat, Bağlaç ve Deyim / Kalıp",
                        onClick = onOpenByType,
                    )
                }

                item(key = "mod_my_studies") {
                    HubModuleRow(
                        icon = Icons.Filled.Person,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        title = "Benim Çalışmam",
                        subtitle = if (userStudies.isEmpty()) "Kendi seçtiğin kelimelerden özel liste oluştur"
                        else "${userStudies.size} özel çalışma sayfası",
                        onClick = onOpenMyStudies,
                    )
                }

                item(key = "mod_general_review") {
                    HubModuleRow(
                        icon = Icons.Filled.Refresh,
                        iconBg = ext.tacticBg,
                        iconTint = ext.tacticHeader,
                        title = "Genel Tekrar",
                        subtitle = "Çalıştığın tüm kelimelerden karma hızlı test",
                        onClick = onOpenGeneralReview,
                    )
                }

                item(key = "mod_find") {
                    HubModuleRow(
                        icon = Icons.Filled.Search,
                        iconBg = MaterialTheme.colorScheme.surfaceContainerHigh,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Kelime Bul",
                        subtitle = "3.109 kelime içinde İngilizce veya Türkçe hızlı ara",
                        onClick = onOpenFind,
                    )
                }

                item(key = "mod_add_word") {
                    HubModuleRow(
                        icon = if (isGuest) Icons.Filled.Lock else Icons.Filled.Add,
                        iconBg = MaterialTheme.colorScheme.surfaceContainerHigh,
                        iconTint = if (isGuest) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                        title = "Kelime Ekle",
                        subtitle = if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                        else "Kendi kelimeni, örneğini ve görselini havuza ekle",
                        enabled = !isGuest,
                        onClick = onOpenAddWord,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HubModuleRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = iconBg,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
