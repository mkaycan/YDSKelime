package com.ydskelime.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.Glosses
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.WordKeys
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/** Listelerden ve sonuç ekranından açılan tam kelime kartı. Geri tuşu gelinen ekrana döner. */
@Composable
fun WordCardScreen(repo: Repository, wordId: Int, onBack: () -> Unit) {
    val word by rememberWord(repo, wordId, null)
    Scaffold(topBar = { TopBar("Kelime Kartı", onBack) }) { pad ->
        AppCard(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            word?.let { w ->
                CardSide(wordId) {
                    WordFace(repo, w)
                    Text(
                        w.turkish, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    StuckButton(repo, w)
                    WordDetails(w)
                }
            }
        }
    }
}

/** Çalışma kartı: önde kelime, arkada anlam ve örnek. Karta dokununca çevrilir. */
@Composable
fun FlipWordCard(repo: Repository, initial: Word, modifier: Modifier = Modifier) {
    val word by rememberWord(repo, initial.id, initial)
    val w = word ?: return
    var flipped by rememberSaveable(initial.id) { mutableStateOf(false) }
    val angle by animateFloatAsState(if (flipped) 180f else 0f, motion(), label = "kart")
    val back = angle > 90f
    AppCard(modifier.graphicsLayer { rotationY = angle; cameraDistance = 14f * density }) {
        Box(
            Modifier.fillMaxSize()
                .clickable(onClickLabel = if (flipped) "Kelimeye dön" else "Anlamı göster") { flipped = !flipped }
                // Arka yüz, ters dönmüş kartın üstünde düz okunsun.
                .graphicsLayer { rotationY = if (back) 180f else 0f },
        ) {
            if (!back) CardSide(w.id, centered = true) {
                WordFace(repo, w)
                StuckButton(repo, w)
                FlipHint("Anlamı görmek için karta dokun")
            } else CardSide(w.id) {
                Text(w.word, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    w.turkish, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.secondary,
                )
                WordDetails(w)
                FlipHint("Kelimeye dönmek için karta dokun")
            }
        }
    }
}

@Composable
private fun rememberWord(repo: Repository, id: Int, initial: Word?) =
    remember(id) { repo.wordFlow(id) }.collectAsState(initial, Dispatchers.Main.immediate)

@Composable
private fun CardSide(key: Int, centered: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(remember(key) { ScrollState(0) }).padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = if (centered) Arrangement.spacedBy(16.dp, Alignment.CenterVertically) else Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
private fun FlipHint(text: String) = Text(
    text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

/** Görsel, favori yıldızı, kelime, ses düğmesi ve Türkçe okunuş. */
@Composable
private fun WordFace(repo: Repository, w: Word) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.Center)) { WordVisual(w) }
        IconButton(
            onClick = { scope.launch { repo.setFavorite(w.id, !w.isFavorite) } },
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            if (w.isFavorite) Icon(
                Icons.Filled.Star, contentDescription = "Favorilerden çıkar",
                tint = ActionColor.FAVORITE.container, modifier = Modifier.size(32.dp),
            ) else Icon(
                painterResource(R.drawable.ic_star_outline), contentDescription = "Favorilere ekle",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp),
            )
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                w.word, style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false),
            )
            SpeakButton(w.word, "Kelimeyi dinle")
        }
        if (w.pronunciation.isNotBlank()) Text(
            readingLabel(w.pronunciation), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        w.wordType?.let { type ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    type.label, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** PDF'deki okunuşlar büyük harfle başlar; ekranda hepsi küçük harfle gösterilir. */
internal fun readingLabel(reading: String) = "Okunuşu: " + reading.trim().lowercase(Locale("tr", "TR"))

@Composable
private fun StuckButton(repo: Repository, w: Word) {
    val scope = rememberCoroutineScope()
    val onClick: () -> Unit = { scope.launch { repo.setStuck(w.id, !w.isStuck) } }
    val icon = painterResource(R.drawable.ic_stuck)
    val label = if (w.isStuck) "Takılanlardan çıkar" else "Takıldım"
    if (w.isStuck) Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(ActionColor.STUCK.container, ActionColor.STUCK.content),
    ) { Icon(icon, null, Modifier.size(18.dp)); Text("  $label") }
    else OutlinedButton(onClick = onClick) { Icon(icon, null, Modifier.size(18.dp)); Text("  $label") }
}

/** Satır altı çevirili örnek cümle, akıcı çeviri ve dilbilgisi. Boş alanlar hiç gösterilmez. */
@Composable
private fun WordDetails(w: Word) {
    if (w.exampleEn.isNotBlank()) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            InterlinearSentence(w, Modifier.weight(1f).padding(top = 8.dp))
            SpeakButton(w.exampleEn, "Örnek cümleyi dinle")
        }
        if (w.exampleTr.isNotBlank()) Text(
            w.exampleTr, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (w.grammarNote.isNotBlank()) Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Dilbilgisi", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(w.grammarNote, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (w.usageFunction.isNotBlank() || w.usageReason.isNotBlank()) {
        val usageTitle = when {
            w.wordType == WordType.PREPOSITION ||
                (w.wordType != WordType.CONJUNCTION && w.usageFunction.contains("edat", ignoreCase = true)) ->
                "Edat Kullanımı"
            w.wordType == WordType.CONJUNCTION -> "Bağlaç Kullanımı"
            else -> "Bağlaç / Geçiş Kullanımı"
        }
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(usageTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (w.usageFunction.isNotBlank()) {
                    Text("Kullanım durumu", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(w.usageFunction, style = MaterialTheme.typography.bodyMedium)
                }
                if (w.usageReason.isNotBlank()) {
                    Text("Tercih edilme gerekçesi", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(w.usageReason, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Her İngilizce parçanın altında Türkçe karşılığı olan sütunlar. Satıra sığmayan sütun bütün hâlinde alt satıra iner.
 * Karşılığı kayıtlı olmayan (kullanıcı) cümleler düz yazı olarak gösterilir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterlinearSentence(w: Word, modifier: Modifier) {
    val parts = remember(w.exampleEn, w.glosses, w.answerForm) { interlinear(w) }
    if (parts.isEmpty()) {
        Text(w.exampleEn, modifier, style = MaterialTheme.typography.bodyLarge)
        return
    }
    FlowRow(
        modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        parts.forEach { p ->
            Column(
                Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    p.english, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    fontWeight = if (p.target) FontWeight.Bold else FontWeight.Normal,
                    color = if (p.target) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    p.turkish, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = if (p.target) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal data class GlossPart(val english: String, val turkish: String, val target: Boolean)

/** Cümle sütunları; [GlossPart.target] çalışılan kelimenin geçtiği sütunu işaretler. */
internal fun interlinear(w: Word): List<GlossPart> {
    val target = WordKeys.rangeOf(w.exampleEn, w.answerForm)
    var from = 0
    return Glosses.decode(w.glosses).map { (en, tr) ->
        val start = w.exampleEn.indexOf(en, from).takeIf { it >= 0 } ?: from
        from = start + en.length
        GlossPart(en, tr, target != null && start <= target.last && from > target.first)
    }
}
