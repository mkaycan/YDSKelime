package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.GrammarEntry
import com.ydskelime.app.domain.GrammarExample
import com.ydskelime.app.domain.GrammarPattern
import com.ydskelime.app.domain.GrammarTopic
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val TacticLightBg = Color(0xFFFFF8E1)
private val TacticLightBorder = Color(0xFFE65100)
private val TacticLightHeader = Color(0xFFBF360C)
private val TacticLightText = Color(0xFF211A0E)
private val TacticLightBadgeBg = Color(0xFFFFE0B2)

private val TacticDarkBg = Color(0xFF2C2208)
private val TacticDarkBorder = Color(0xFFFFB300)
private val TacticDarkHeader = Color(0xFFFFD54F)
private val TacticDarkText = Color(0xFFFFF8E7)
private val TacticDarkBadgeBg = Color(0xFF4A380D)

private val TrapLightBg = Color(0xFFFFEBEE)
private val TrapLightBorder = Color(0xFFC62828)
private val TrapLightTitle = Color(0xFFB71C1C)
private val TrapLightText = Color(0xFF2A0909)

private val TrapDarkBg = Color(0xFF331114)
private val TrapDarkBorder = Color(0xFFEF9A9A)
private val TrapDarkTitle = Color(0xFFFFCDD2)
private val TrapDarkText = Color(0xFFFFEBEE)

private const val ALL_CATEGORIES = "Tümü"

/** YDS Gramer konu listesi: arama, kategori filtresi ve özet kartlara geçiş (tamamen çevrimdışı). */
@Composable
fun GrammarListScreen(
    repo: Repository,
    onBack: () -> Unit,
    onOpenTopic: (String) -> Unit,
) {
    var topics by remember { mutableStateOf<List<GrammarTopic>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(ALL_CATEGORIES) }
    var filtered by remember { mutableStateOf<List<GrammarTopic>>(emptyList()) }

    LaunchedEffect(repo) {
        topics = repo.grammarTopics()
    }

    LaunchedEffect(topics, query, selectedCategory) {
        val list = topics ?: return@LaunchedEffect
        filtered = withContext(Dispatchers.Default) {
            val tr = Locale("tr", "TR")
            val q = query.trim().lowercase(tr)
            list.filter { t ->
                val catOk = selectedCategory == ALL_CATEGORIES || t.category == selectedCategory
                val qOk = q.isEmpty() ||
                    t.title.lowercase(tr).contains(q) ||
                    t.subtitle.lowercase(tr).contains(q) ||
                    t.category.lowercase(tr).contains(q) ||
                    t.summary.lowercase(tr).contains(q) ||
                    t.explanation.lowercase(tr).contains(q) ||
                    t.tactics.any { it.lowercase(tr).contains(q) } ||
                    t.entries.any { it.term.lowercase(tr).contains(q) || it.function.lowercase(tr).contains(q) }
                catOk && qOk
            }
        }
    }

    val categories = remember(topics) {
        val list = topics.orEmpty()
        listOf(ALL_CATEGORIES) + list.map { it.category }.distinct()
    }

    Scaffold(topBar = { TopBar("YDS Gramer", onBack) }) { pad ->
        if (topics == null) {
            Column(
                Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Gramer kartları hazırlanıyor…")
            }
            return@Scaffold
        }

        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "intro") {
                    AppCard(color = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Sınav Odaklı Gramer Kartları",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            val groupCount = (categories.size - 1).coerceAtLeast(0)
                            val entryCount = remember(topics) { topics.orEmpty().sumOf { it.entries.size } }
                            Text(
                                "${topics.orEmpty().size} alt başlıklı YDS gramer kartı ($groupCount ana başlık) · " +
                                    "Orta seviye ve YDS örnekleri, $entryCount tekil bağlaç/edat tanımı ve ÖSYM taktikleri.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Konu, bağlaç veya edat ara (ör. although, despite, passive)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Temizle")
                                }
                            }
                        },
                    )
                }
                item(key = "categories") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(categories, key = { "cat_$it" }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) },
                            )
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        AppCard {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Eşleşen gramer konusu bulunamadı.", fontWeight = FontWeight.Bold)
                                Text(
                                    "Arama metnini veya kategori filtresini temizleyerek tüm konuları görebilirsin.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { topic ->
                        GrammarTopicListCard(topic, onClick = { onOpenTopic(topic.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun GrammarTopicListCard(topic: GrammarTopic, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = ActionColor.GRAMMAR.container,
                    contentColor = ActionColor.GRAMMAR.content,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        String.format(Locale.US, "%02d", topic.order),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        topic.category,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Text(topic.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (topic.subtitle.isNotBlank()) {
                Text(
                    topic.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "${topic.totalExamples} örnek",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (topic.entries.isNotEmpty()) {
                    Text(
                        "${topic.entries.size} tekil tanım",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    "★ ${topic.tactics.size} taktik",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (LocalDarkTheme.current) TacticDarkHeader else TacticLightHeader,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Seçilen gramer konusunun 6 bölümlü detay kartı:
 *  1. Hafızada Kalıcı Özet
 *  2. Hızlı Formüller ve Kalıplar
 *  3. Detaylı Konu Anlatımı ve Önemli Vurgular (+ Bağlaç/Edat kartlarında tekil tanımlar)
 *  4. Orta Seviye Örnek Cümleler
 *  5. YDS Formatında Örnek Cümleler
 *  6. Taktikler ve ÖSYM Tuzakları
 */
@Composable
fun GrammarDetailScreen(
    repo: Repository,
    topicId: String,
    onBack: () -> Unit,
) {
    var topic by remember(topicId) { mutableStateOf<GrammarTopic?>(null) }
    var loaded by remember(topicId) { mutableStateOf(false) }

    LaunchedEffect(repo, topicId) {
        topic = repo.grammarTopics().firstOrNull { it.id == topicId }
        loaded = true
    }

    Scaffold(topBar = { TopBar(topic?.title ?: "Gramer Kartı", onBack) }) { pad ->
        if (!loaded) {
            Column(
                Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val t = topic
        if (t == null) {
            Column(
                Modifier.fillMaxSize().padding(pad).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Gramer konusu bulunamadı.", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "header") {
                    AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = ActionColor.GRAMMAR.container,
                                contentColor = ActionColor.GRAMMAR.content,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    "${String.format(Locale.US, "%02d", t.order)} · ${t.category}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Text(
                                t.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            if (t.subtitle.isNotBlank()) {
                                Text(
                                    t.subtitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }

                // 1. Hafızada Kalıcı Özet
                item(key = "section_1_summary") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Hafızada Kalıcı Özet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(t.summary, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                // 2. Hızlı Formüller ve Kalıplar (özetin hemen altında)
                item(key = "section_2_patterns") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Hızlı Formüller ve Kalıplar",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            t.keyPatterns.forEachIndexed { idx, p ->
                                if (idx > 0) HorizontalDivider()
                                GrammarPatternRow(p)
                            }
                        }
                    }
                }

                // 3. Detaylı Konu Anlatımı ve Önemli Vurgular
                item(key = "section_3_explanation") {
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Detaylı Konu Anlatımı ve Önemli Vurgular",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (t.explanation.isNotBlank()) {
                                Text(t.explanation, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (t.keyHighlights.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Önemli Vurgular",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        t.keyHighlights.forEach { h ->
                                            Text("• $h", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3b. Bağlaç / Edat kartlarında her bir bağlaç ve edatın tekil tanımı
                if (t.entries.isNotEmpty()) {
                    val entriesHeading = if (t.category == "Prepositions") {
                        "Tekil Edat Tanımları (${t.entries.size})"
                    } else {
                        "Tekil Bağlaç Tanımları (${t.entries.size})"
                    }
                    item(key = "section_3b_entries_header") {
                        Text(
                            entriesHeading,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    items(t.entries.indices.toList(), key = { idx -> "entry_$idx" }) { idx ->
                        GrammarEntryCard(idx + 1, t.entries[idx])
                    }
                }

                // 4. Orta Seviye Örnek Cümleler
                item(key = "section_4_intermediate_header") {
                    Text(
                        "Orta Seviye Örnek Cümleler",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                items(t.intermediateExamples.indices.toList(), key = { idx -> "inter_$idx" }) { idx ->
                    GrammarExampleCard(
                        index = idx + 1,
                        badge = "Orta Seviye",
                        ex = t.intermediateExamples[idx],
                    )
                }

                // 5. YDS Formatında Örnek Cümleler
                item(key = "section_5_yds_header") {
                    Text(
                        "YDS Formatında Örnek Cümleler",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                items(t.ydsExamples.indices.toList(), key = { idx -> "yds_$idx" }) { idx ->
                    GrammarExampleCard(
                        index = idx + 1,
                        badge = "YDS Formatı",
                        ex = t.ydsExamples[idx],
                    )
                }

                // 6. Taktikler ve ÖSYM Tuzakları
                item(key = "section_6_tactics_traps") {
                    TacticsAndOsymTrapsSection(t.tactics, t.commonTraps)
                }
            }
        }
    }
}

/**
 * 6. Bölüm: Taktikler ve ÖSYM Tuzakları — yüksek kontrastlı, açık ve koyu temaya uyumlu vurgu bloğu.
 */
@Composable
internal fun TacticsAndOsymTrapsSection(tactics: List<String>, traps: List<String>) {
    val dark = LocalDarkTheme.current
    val bg = if (dark) TacticDarkBg else TacticLightBg
    val border = if (dark) TacticDarkBorder else TacticLightBorder
    val headerColor = if (dark) TacticDarkHeader else TacticLightHeader
    val textColor = if (dark) TacticDarkText else TacticLightText
    val badgeBg = if (dark) TacticDarkBadgeBg else TacticLightBadgeBg

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = bg,
            contentColor = textColor,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, border),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = badgeBg,
                        contentColor = headerColor,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = headerColor,
                            modifier = Modifier.padding(6.dp).size(20.dp),
                        )
                    }
                    Text(
                        "Taktikler ve ÖSYM Tuzakları",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = headerColor,
                    )
                }
                HorizontalDivider(color = border.copy(alpha = 0.35f))
                tactics.forEachIndexed { idx, tip ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Surface(
                            color = badgeBg,
                            contentColor = headerColor,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            tip,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (traps.isNotEmpty()) {
            CommonTrapsBox(traps)
        }
    }
}

@Composable
private fun GrammarEntryCard(index: Int, entry: GrammarEntry) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        "$index. ${entry.term}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                SpeakButton(entry.exampleEn, "Örneği dinle")
            }
            Text(
                "Anlam / İşlev: ${entry.function}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Yapı: ${entry.structure}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Text(entry.exampleEn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                entry.exampleTr,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GrammarPatternRow(p: GrammarPattern) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                p.pattern,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Text(
            p.meaning,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GrammarExampleCard(index: Int, badge: String, ex: GrammarExample) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        "$badge · Örnek $index",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                SpeakButton(ex.en, "Örnek cümleyi dinle")
            }
            Text(ex.en, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                ex.tr,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ex.focus.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Odak: ${ex.focus}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommonTrapsBox(traps: List<String>) {
    val dark = LocalDarkTheme.current
    val bg = if (dark) TrapDarkBg else TrapLightBg
    val border = if (dark) TrapDarkBorder else TrapLightBorder
    val titleColor = if (dark) TrapDarkTitle else TrapLightTitle
    val textColor = if (dark) TrapDarkText else TrapLightText

    Surface(
        color = bg,
        contentColor = textColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = titleColor, modifier = Modifier.size(20.dp))
                Text(
                    "ÖSYM Tuzaklarına Dikkat",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                )
            }
            traps.forEach { trap ->
                Text("• $trap", style = MaterialTheme.typography.bodyMedium, color = textColor)
            }
        }
    }
}
