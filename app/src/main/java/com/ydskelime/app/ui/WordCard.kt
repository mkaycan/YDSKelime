package com.ydskelime.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.TranslationViewMode
import com.ydskelime.app.domain.Glosses
import com.ydskelime.app.domain.GrammarMatcher
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.WordKeys
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalExtendedColors
import com.ydskelime.app.ui.theme.motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/** Ayarlar'dan seçilen cümle çeviri görünümü (İnterlineer / Normal); tüm kartlarda anında güncellenir. */
val LocalTranslationView = staticCompositionLocalOf { TranslationViewMode.INTERLINEAR }

/** Listelerden ve sonuç ekranından açılan tam kelime kartı. Geri tuşu gelinen ekrana döner. */
@Composable
fun WordCardScreen(
    repo: Repository,
    wordId: Int,
    onBack: () -> Unit,
    onOpenGrammar: ((String?) -> Unit)? = null,
    onOpenWord: ((Int) -> Unit)? = null,
) {
    val word by rememberWord(repo, wordId, null)
    var wordIdIndex by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(repo) { wordIdIndex = repo.wordIdIndex() }
    Scaffold(
        topBar = {
            TopBar("Kelime Kartı", onBack) {
                androidx.compose.material3.TextButton(onClick = onBack) {
                    Text("Geri Dön", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppCard(Modifier.weight(1f).fillMaxWidth()) {
                word?.let { w ->
                    CardSide(wordId) {
                        WordFace(repo, w)
                        Text(
                            w.turkish, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        StuckButton(repo, w)
                        WordDetails(w, wordIdIndex = wordIdIndex, onOpenGrammar = onOpenGrammar, onOpenWord = onOpenWord)
                    }
                }
            }
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("← Geri Dön")
            }
        }
    }
}

/** Çalışma kartı: önde kelime, arkada anlam ve örnek. Karta dokununca çevrilir. */
@Composable
fun FlipWordCard(
    repo: Repository,
    initial: Word,
    modifier: Modifier = Modifier,
    onOpenGrammar: ((String?) -> Unit)? = null,
    onOpenWord: ((Int) -> Unit)? = null,
) {
    val word by rememberWord(repo, initial.id, initial)
    val w = word ?: return
    var wordIdIndex by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(repo) { wordIdIndex = repo.wordIdIndex() }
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
                WordDetails(w, wordIdIndex = wordIdIndex, onOpenGrammar = onOpenGrammar, onOpenWord = onOpenWord)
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

/** Eş anlamlılar (havuzda olanlar tıklanabilir), örnek cümle, akıcı çeviri ve tıklanabilir Gramer notu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordDetails(
    w: Word,
    wordIdIndex: Map<String, Int> = emptyMap(),
    onOpenGrammar: ((String?) -> Unit)? = null,
    onOpenWord: ((Int) -> Unit)? = null,
) {
    val resolvedSynonyms = remember(w.id, w.synonyms, wordIdIndex) {
        w.synonymList.map { syn ->
            val targetId = wordIdIndex[WordKeys.normalize(syn)]?.takeIf { it != w.id }
            syn to targetId
        }
    }
    if (resolvedSynonyms.isNotEmpty()) {
        val hasLinks = resolvedSynonyms.any { it.second != null } && onOpenWord != null
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Eş Anlamlılar",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (hasLinks) {
                        Text(
                            "Altı çizili olana dokun →",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    resolvedSynonyms.forEach { (syn, targetId) ->
                        if (targetId != null && onOpenWord != null) {
                            Surface(
                                onClick = { onOpenWord(targetId) },
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    "$syn →",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    syn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (w.exampleEn.isNotBlank()) {
        val viewMode = LocalTranslationView.current
        HorizontalDivider()
        if (viewMode == TranslationViewMode.INTERLINEAR) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Satır Altı Bire Bir Dizilim (İnterlineer)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    SpeakButton(w.exampleEn, "Örnek cümleyi dinle")
                }
                InterlinearSentence(w, Modifier.fillMaxWidth())
            }
            if (w.exampleTr.isNotBlank()) Text(
                w.exampleTr, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Örnek Cümle",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    SpeakButton(w.exampleEn, "Örnek cümleyi dinle")
                }
                NormalExampleSentence(w, Modifier.fillMaxWidth())
                if (w.exampleTr.isNotBlank()) Text(
                    w.exampleTr,
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (w.grammarNote.isNotBlank()) {
        val matchedTopicId = remember(w.id, w.grammarNote, w.partOfSpeech, w.usageFunction) {
            GrammarMatcher.matchTopicId(w)
        }
        val clickable = onOpenGrammar != null
        Surface(
            onClick = { onOpenGrammar?.invoke(matchedTopicId) },
            enabled = clickable,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = MaterialTheme.shapes.small,
            border = if (clickable) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Gramer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            !clickable -> "Gramer bağlantısı bu ekranda kapalı"
                            matchedTopicId != null -> "Konu kartını aç →"
                            else -> "Gramer listesine git →"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(w.grammarNote, style = MaterialTheme.typography.bodyMedium)
            }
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

private val InterlinearChipShape = RoundedCornerShape(10.dp)

/**
 * Her İngilizce parçanın altında Türkçe karşılığı olan yuvarlatılmış kutucuklar. Satıra sığmayan
 * kutucuk bütün hâlinde alt satıra iner; hedef kelime tema odak vurgusuyla öne çıkarılır.
 * Karşılığı kayıtlı olmayan (kullanıcı) cümleler düz yazı olarak gösterilir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterlinearSentence(w: Word, modifier: Modifier) {
    val parts = remember(w.id, w.exampleEn, w.glosses, w.answerForm) { interlinear(w) }
    if (parts.isEmpty()) {
        Text(w.exampleEn, modifier, style = MaterialTheme.typography.bodyLarge)
        return
    }
    val ext = LocalExtendedColors.current
    val normalBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val normalBorder = MaterialTheme.colorScheme.outlineVariant
    val normalEn = MaterialTheme.colorScheme.onSurface
    val normalTr = MaterialTheme.colorScheme.onSurfaceVariant
    val targetBg = ext.targetWordBg
    val targetBorder = ext.targetWordBorder
    val targetText = ext.targetWordText

    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        parts.forEach { p ->
            val bg = if (p.target) targetBg else normalBg
            val borderColor = if (p.target) targetBorder else normalBorder
            val borderWidth = if (p.target) 1.5.dp else 1.dp
            Column(
                modifier = Modifier
                    .clip(InterlinearChipShape)
                    .background(bg)
                    .border(borderWidth, borderColor, InterlinearChipShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    p.english,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = if (p.target) targetText else normalEn,
                )
                Text(
                    p.turkish,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (p.target) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    color = if (p.target) targetText else normalTr,
                )
            }
        }
    }
}

/** Normal görünüm: hedef kelimeyi kalın ve belirgin renkle vurgulayan akıcı İngilizce örnek cümle. */
@Composable
private fun NormalExampleSentence(w: Word, modifier: Modifier) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val annotated = remember(w.id, w.exampleEn, w.answerForm, highlightColor) {
        val range = WordKeys.rangeOf(w.exampleEn, w.answerForm)
        buildAnnotatedString {
            if (range == null) {
                append(w.exampleEn)
            } else {
                append(w.exampleEn.substring(0, range.first))
                withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                    append(w.exampleEn.substring(range.first, range.last + 1))
                }
                append(w.exampleEn.substring(range.last + 1))
            }
        }
    }
    Text(annotated, modifier = modifier, style = MaterialTheme.typography.bodyLarge)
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
