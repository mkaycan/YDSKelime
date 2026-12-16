package com.ydskelime.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.ReviewLists
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.Word
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers

/** Tekrar bölümünün sekmeleri. */
enum class ReviewTab(
    val label: String, val color: ActionColor, val quiz: QuizKind,
    val info: String, val emptyText: String,
) {
    STUCK(
        "Takılan", ActionColor.STUCK, QuizKind.STUCK_LIST,
        "Kartlarda \"Takıldım\" dediğin kelimeler. Karttan çıkarana kadar burada kalır.",
        "Takılan kelimen yok. Bir kelime kartında \"Takıldım\" düğmesine basınca buraya eklenir.",
    ),
    FAVORITE(
        "Favori", ActionColor.FAVORITE, QuizKind.FAVORITE_LIST,
        "Yıldızladığın kelimeler.",
        "Favori kelimen yok. Bir kelime kartındaki yıldıza basınca buraya eklenir.",
    ),
    WRONG(
        "Yanlış Cevap", ActionColor.WRONG, QuizKind.REVIEW_LIST,
        "Quizlerde yanlış yaptığın kelimeler. Bir tekrar quizinde doğru bilince listeden çıkar.",
        "Bu liste boş. Quizlerde yanlış yaptığın kelimeler burada birikir.",
    );

    fun words(lists: ReviewLists): List<Word> = when (this) {
        STUCK -> lists.stuck
        FAVORITE -> lists.favorite
        WRONG -> lists.wrong
    }

    @Composable
    fun icon(): Painter = when (this) {
        STUCK -> painterResource(R.drawable.ic_stuck)
        FAVORITE -> rememberVectorPainter(Icons.Filled.Star)
        WRONG -> rememberVectorPainter(Icons.Filled.Warning)
    }
}

/** Tüm tekrar seçeneklerini tek ekranda toplayan merkez ekran. */
@Composable
fun ReviewHubScreen(
    repo: Repository,
    onBack: () -> Unit,
    onStart: (QuizKind) -> Unit,
    onGeneralReview: () -> Unit,
    onReviewTab: (ReviewTab) -> Unit,
) {
    val lists by remember { repo.reviewListsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val status by remember { repo.statusFlow() }.collectAsState(StudyStatus(), Dispatchers.Main.immediate)
    Scaffold(topBar = { TopBar("Tekrar", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            val l = lists ?: return@ResponsiveBox
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (status.gate == StudyGate.DAILY_REVIEW || status.gate == StudyGate.MANDATORY_REVIEW) {
                    GateCard(status.gate, status.progress, onStart)
                }
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Genel Tekrar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Çalıştığın tüm kelimelerden karışık sorular gelir; önce yanlış yaptığın kelimeler sorulur.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        ActionButton(
                            ActionColor.GENERAL_REVIEW, "Genel Tekrarı Başlat",
                            rememberVectorPainter(Icons.Filled.Refresh), onGeneralReview,
                        )
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Tekrar Listeleri", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        listOf(ReviewTab.WRONG, ReviewTab.STUCK, ReviewTab.FAVORITE).forEach { tab ->
                            val count = tab.words(l).size
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ActionButton(tab.color, "${tab.label} ($count)", tab.icon(), { onReviewTab(tab) })
                                Text(
                                    tab.info, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
fun ReviewScreen(
    repo: Repository,
    initialTab: ReviewTab,
    onBack: () -> Unit,
    onStart: (QuizKind) -> Unit,
    onOpenCard: (Int) -> Unit,
) {
    val lists by remember { repo.reviewListsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    Scaffold(topBar = { TopBar("Tekrar", onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            val l = lists ?: return@Column
            TabRow(selectedTabIndex = tab.ordinal) {
                ReviewTab.entries.forEach { t ->
                    Tab(
                        selected = t == tab, onClick = { tab = t },
                        text = { Text("${t.label} (${t.words(l).size})", maxLines = 2) },
                        icon = { Icon(t.icon(), contentDescription = null) },
                    )
                }
            }
            val words = tab.words(l)
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (words.isEmpty()) {
                    Text(tab.emptyText)
                    return@Column
                }
                Text("${words.size} kelime. ${tab.info}")
                ActionButton(tab.color, "Bu listeyi çalış", tab.icon(), { onStart(tab.quiz) })
                LazyColumn(Modifier.weight(1f)) {
                    items(words, key = { it.id }) { w -> WordRow(w, onClick = { onOpenCard(w.id) }) }
                }
            }
        }
    }
}
