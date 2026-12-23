package com.ydskelime.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
    Scaffold(topBar = { TopBar("İstatistik", onBack) }) { pad ->
        val s = stats ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Öğrenilen kelime", "${s.learned} / ${s.totalWords}",
                "Çalışılmış ve Yanlış Cevap Tekrarları'nda olmayan kelimeler")
            StatCard("Tamamlanan çalışma", s.completedStudies.toString(), "Çalışılan kelime: ${s.studied}")
            StatCard(
                "Doğruluk oranı",
                if (s.totalAnswered == 0) "—" else String.format(Locale("tr"), "%%%.1f", s.accuracy * 100),
                "${s.totalCorrect} doğru / ${s.totalAnswered} cevap",
            )
            StatCard("Yanlış Cevap Tekrarları", s.reviewListSize.toString(), "Henüz öğrenilmemiş kelimeler")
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
