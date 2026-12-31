package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.GrammarProgressEntity
import com.ydskelime.app.data.GrammarQuizResultEntity
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.GrammarEntry
import com.ydskelime.app.domain.GrammarExample
import com.ydskelime.app.domain.GrammarPattern
import com.ydskelime.app.domain.GrammarTopic
import com.ydskelime.app.domain.GuestQuotaCategory
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.domain.SentenceRole
import com.ydskelime.app.domain.SentenceSegment
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalExtendedColors
import com.ydskelime.app.ui.theme.correctGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Çevrimdışı YDS Gramer konu listesi ekranı:
 * - 12 ana başlık, 42 akıcı konu anlatım sayfası (hiçbiri kilitli değil — serbest tekrar hakkı)
 * - Her bölüm için 10 soruluk 3-türlü karma bölüm sınavı (Boşluk Doldurma · Cümle Tamamlama · Çeviri)
 */
@Composable
fun GrammarListScreen(
    repo: Repository,
    onBack: () -> Unit,
    onOpenTopic: (String) -> Unit,
    onStartCategoryQuiz: (String) -> Unit = {},
    onOpenProfile: (() -> Unit)? = null,
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    var topics by remember { mutableStateOf<List<GrammarTopic>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("Tümü") }
    var filtered by remember { mutableStateOf<List<GrammarTopic>>(emptyList()) }
    val progressMap by remember { repo.grammarProgressFlow() }.collectAsState(emptyMap(), Dispatchers.Main.immediate)
    val quizResults by remember { repo.grammarQuizResultsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)

    LaunchedEffect(repo) {
        topics = repo.grammarTopics()
    }

    val categories = remember(topics) {
        listOf("Tümü") + topics.orEmpty().map { it.category }.distinct()
    }

    LaunchedEffect(topics, query, selectedCategory) {
        val source = topics ?: return@LaunchedEffect
        filtered = withContext(Dispatchers.Default) {
            val q = query.trim().lowercase(Locale("tr", "TR"))
            source.filter { t ->
                val catMatch = selectedCategory == "Tümü" || t.category == selectedCategory
                if (!catMatch) return@filter false
                if (q.isEmpty()) return@filter true
                t.title.lowercase(Locale("tr", "TR")).contains(q) ||
                    t.subtitle.lowercase(Locale("tr", "TR")).contains(q) ||
                    t.category.lowercase(Locale("tr", "TR")).contains(q) ||
                    t.summary.lowercase(Locale("tr", "TR")).contains(q) ||
                    t.explanation.lowercase(Locale("tr", "TR")).contains(q) ||
                    t.entries.any { e ->
                        e.term.lowercase(Locale("tr", "TR")).contains(q) ||
                            e.function.lowercase(Locale("tr", "TR")).contains(q)
                    }
            }
        }
    }

    Scaffold(topBar = {
        if (onOpenProfile != null) RootTabTopBar("YDS Gramer", onOpenProfile)
        else TopBar("YDS Gramer", onBack)
    }) { pad ->
        if (topics == null) {
            Column(
                Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Gramer konuları hazırlanıyor…")
            }
            return@Scaffold
        }

        val allTopics = topics.orEmpty()
        val completedCount = remember(allTopics, progressMap) {
            allTopics.count { progressMap[it.id]?.completed == true }
        }
        val latestQuizByCat = remember(quizResults) {
            quizResults.groupBy { it.category }.mapValues { it.value.first() }
        }

        ResponsiveBox(Modifier.padding(pad)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isGuest && guestQuota.isExhausted(GuestQuotaCategory.GRAMMAR_STUDY)) {
                    item(key = "guest_grammar_limit") {
                        GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                    }
                }
                item(key = "intro") {
                    AppCard(color = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Sınav Odaklı Gramer Konuları",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            val groupCount = (categories.size - 1).coerceAtLeast(0)
                            val entryCount = remember(allTopics) { allTopics.sumOf { it.entries.size } }
                            Text(
                                "${allTopics.size} akıcı YDS konu anlatım sayfası ($groupCount ana başlık) · " +
                                    "$entryCount tekil bağlaç/edat tanımı ve her bölüm sonunda 10 soruluk karma sınav.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                if (isGuest) {
                                    "İlerleme: $completedCount / ${allTopics.size} konu tamamlandı • Misafir ${guestQuota.remainingBadge(GuestQuotaCategory.GRAMMAR_STUDY)}"
                                } else {
                                    "İlerleme: $completedCount / ${allTopics.size} konu tamamlandı • Dilediğin konuyu kısıtlamasız tekrar edebilirsin."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            if (allTopics.isNotEmpty()) {
                                AppProgress(completedCount.toFloat() / allTopics.size)
                            }
                            val nextUnfinished = remember(allTopics, progressMap) {
                                allTopics.firstOrNull { progressMap[it.id]?.completed != true }
                            }
                            if (nextUnfinished != null && !(isGuest && guestQuota.isExhausted(GuestQuotaCategory.GRAMMAR_STUDY))) {
                                Button(
                                    onClick = { onOpenTopic(nextUnfinished.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "Kaldığın Yerden Devam Et: ${nextUnfinished.title}",
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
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
                            val badge = if (cat == "Tümü") {
                                cat
                            } else {
                                val catTopics = allTopics.filter { it.category == cat }
                                val catDone = catTopics.count { progressMap[it.id]?.completed == true }
                                "$cat ($catDone/${catTopics.size})"
                            }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(badge) },
                            )
                        }
                    }
                }

                if (selectedCategory != "Tümü") {
                    item(key = "category_quiz_card_$selectedCategory") {
                        val catTopics = remember(allTopics, selectedCategory) {
                            allTopics.filter { it.category == selectedCategory }
                        }
                        val catDone = catTopics.count { progressMap[it.id]?.completed == true }
                        CategoryQuizProgressCard(
                            category = selectedCategory,
                            done = catDone,
                            total = catTopics.size,
                            latestResult = latestQuizByCat[selectedCategory],
                            onStartQuiz = { onStartCategoryQuiz(selectedCategory) },
                        )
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
                        GrammarTopicListCard(
                            topic = topic,
                            progress = progressMap[topic.id],
                            onClick = { onOpenTopic(topic.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryQuizProgressCard(
    category: String,
    done: Int,
    total: Int,
    latestResult: GrammarQuizResultEntity?,
    onStartQuiz: () -> Unit,
) {
    val ready = done > 0
    AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$category • Bölüm Sınavı (10 Soru)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "$done / $total konu",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (total > 0) AppProgress(done.toFloat() / total)
            Text(
                "Karma sınav: Boşluk Doldurma · Cümle Tamamlama · Çeviri (5 şıklı, 10 soru)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (latestResult != null) {
                Text(
                    "Son sınav sonucu: %${latestResult.scorePercent} (${latestResult.correctCount} / ${latestResult.totalQuestions})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            ActionButton(
                color = ActionColor.GRAMMAR,
                text = "Bölüm Sınavına Başla (10 Soru)",
                icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                onClick = onStartQuiz,
                enabled = ready,
            )
            if (!ready) {
                Text(
                    "$category 10 soruluk bölüm sınavını açmak için bu başlıktan en az 1 konuyu tamamla (tüm konular serbestçe açılabilir).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun GrammarTopicListCard(
    topic: GrammarTopic,
    progress: GrammarProgressEntity?,
    onClick: () -> Unit,
) {
    val completed = progress?.completed == true
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            if (completed) 1.5.dp else 1.dp,
            if (completed) correctGreen.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    if (completed) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                "✓ Tamamlandı",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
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
                    color = LocalExtendedColors.current.tacticHeader,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Akıcı, bölünmemiş Gramer konu anlatım sayfası (çift yüzlü kart yerine tek okuma akışı):
 *  1. Hafızada Kalıcı Özet
 *  2. Hızlı Formüller ve Kalıplar
 *  3. Örnek Cümleler (önce altı çizili öge gösterimli Orta Düzey, ardından YDS Formatında)
 *  4. Detaylı Konu Anlatımı ve Önemli Vurgular (+ tekil bağlaç/edat tanımları)
 *  5. Taktikler ve ÖSYM Tuzakları
 * Konu tamamlandığında doğrudan 10 soruluk 3-türlü bölüm sınavına geçiş sunulur.
 */
@Composable
fun GrammarDetailScreen(
    repo: Repository,
    topicId: String,
    onBack: () -> Unit,
    onOpenTopic: (String) -> Unit = {},
    onStartCategoryQuiz: (String) -> Unit = {},
    onStartSectionQuiz: (category: String, topicId: String) -> Unit = { cat, _ -> onStartCategoryQuiz(cat) },
    isGuest: Boolean = false,
    guestQuota: GuestQuotaState = GuestQuotaState(),
    onOpenAuth: () -> Unit = {},
) {
    var allTopics by remember { mutableStateOf<List<GrammarTopic>?>(null) }
    var showSectionQuizPrompt by remember(topicId) { mutableStateOf(false) }
    val progressMap by remember { repo.grammarProgressFlow() }.collectAsState(emptyMap(), Dispatchers.Main.immediate)
    val scope = rememberCoroutineScope()

    LaunchedEffect(repo) {
        allTopics = repo.grammarTopics()
    }

    val topic = remember(allTopics, topicId) { allTopics?.firstOrNull { it.id == topicId } }
    val loaded = allTopics != null

    Scaffold(topBar = { TopBar(topic?.title ?: "Gramer Konusu", onBack) }) { pad ->
        if (!loaded) {
            Column(
                Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Konu yükleniyor…")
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

        val catTopics = remember(allTopics, t.category) {
            allTopics.orEmpty().filter { it.category == t.category }
        }
        val catIdx = remember(catTopics, t.id) { catTopics.indexOfFirst { it.id == t.id } }
        val prevTopic = catTopics.getOrNull(catIdx - 1)
        val nextTopic = catTopics.getOrNull(catIdx + 1)
        val isCompleted = progressMap[t.id]?.completed == true
        val catDoneCount = catTopics.count { progressMap[it.id]?.completed == true }

        if (showSectionQuizPrompt) {
            AlertDialog(
                onDismissRequest = { showSectionQuizPrompt = false },
                title = { Text("Konu Tamamlandı — Konu Sınavı") },
                text = {
                    Text(
                        "${t.title} konusunu tamamladın! Yalnızca bu konuya özel kolay paragraf boşluk doldurma ve konu sorularından oluşan sınava geçmek ister misin?",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showSectionQuizPrompt = false
                            onStartSectionQuiz(t.category, t.id)
                        },
                    ) { Text("Bölüm Sınavına Başla") }
                },
                dismissButton = {
                    TextButton(onClick = { showSectionQuizPrompt = false }) { Text("Sonra") }
                },
            )
        }

        ResponsiveBox(Modifier.padding(pad)) {
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "header") {
                        AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                            "${String.format(Locale.US, "%02d", t.order)} · ${t.category}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (isCompleted) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text(
                                                "✓ Tamamlandı",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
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

                    // 2. Hızlı Formüller ve Kalıplar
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

                    // 3. Örnek Cümleler (Formüllerin hemen altında: önce Orta Düzey [altı çizili ögeler], sonra YDS)
                    item(key = "section_3a_intermediate_header") {
                        Column(
                            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Orta Seviye Örnek Cümleler",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            SentenceRoleLegend()
                        }
                    }
                    items(t.intermediateExamples.indices.toList(), key = { idx -> "inter_$idx" }) { idx ->
                        GrammarExampleCard(
                            index = idx + 1,
                            badge = "Orta Seviye",
                            ex = t.intermediateExamples[idx],
                            showUnderlinedStructure = true,
                        )
                    }

                    item(key = "section_3b_yds_header") {
                        Text(
                            "YDS Formatında Örnek Cümleler",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    items(t.ydsExamples.indices.toList(), key = { idx -> "yds_$idx" }) { idx ->
                        GrammarExampleCard(
                            index = idx + 1,
                            badge = "YDS Formatı",
                            ex = t.ydsExamples[idx],
                            showUnderlinedStructure = false,
                        )
                    }

                    // 4. Detaylı Konu Anlatımı ve Önemli Vurgular
                    item(key = "section_4_explanation") {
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

                    // 4b. Bağlaç / Edat konularında tekil tanımlar
                    if (t.entries.isNotEmpty()) {
                        val entriesHeading = if (t.category == "Prepositions") {
                            "Tekil Edat Tanımları (${t.entries.size})"
                        } else {
                            "Tekil Bağlaç Tanımları (${t.entries.size})"
                        }
                        item(key = "section_4b_entries_header") {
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

                    // 5. Taktikler ve ÖSYM Tuzakları
                    item(key = "section_5_tactics_traps") {
                        TacticsAndOsymTrapsSection(t.tactics, t.commonTraps)
                    }

                    // Konuya Özel Paragraf + Tekil Sınav Geçiş Kartı
                    item(key = "section_quiz_cta") {
                        AppCard(color = MaterialTheme.colorScheme.secondaryContainer) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "${t.title} — Konu Sınavı",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    "Yalnızca bu konuya özel kolay paragraf boşluk doldurma ve konu sorularıyla öğrendiklerini hemen pekiştir.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                ActionButton(
                                    color = ActionColor.GRAMMAR,
                                    text = "Bölüm Sınavına Başla",
                                    icon = rememberVectorPainter(Icons.Filled.PlayArrow),
                                    onClick = { onStartSectionQuiz(t.category, t.id) },
                                )
                            }
                        }
                    }
                }

                // Alt İlerleme & Gezinme Çubuğu
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${t.category}: $catDoneCount / ${catTopics.size} konu tamamlandı",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = { onStartSectionQuiz(t.category, t.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Konu Sınavı →", fontWeight = FontWeight.Bold)
                            }
                        }

                        val guestGrammarBlocked = isGuest && !isCompleted && guestQuota.isExhausted(GuestQuotaCategory.GRAMMAR_STUDY)
                        if (guestGrammarBlocked) {
                            GuestQuotaLimitCard(onOpenAuth = onOpenAuth)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { prevTopic?.let { onOpenTopic(it.id) } },
                                enabled = prevTopic != null,
                                modifier = Modifier.weight(0.8f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text("Önceki", maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        if (isCompleted) {
                                            repo.recordGrammarTopicReview(t.id, t.category)
                                        } else {
                                            repo.markGrammarTopicCompleted(t.id, t.category)
                                            showSectionQuizPrompt = true
                                        }
                                    }
                                },
                                enabled = !guestGrammarBlocked,
                                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    if (isCompleted) Icons.Filled.Refresh else Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    if (isCompleted) "Tekrar Ettim ✓" else "Tamamladım ✓",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            OutlinedButton(
                                onClick = { nextTopic?.let { onOpenTopic(it.id) } },
                                enabled = nextTopic != null,
                                modifier = Modifier.weight(0.8f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text("Sonraki", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun roleColor(role: SentenceRole): Color {
    val ext = LocalExtendedColors.current
    return when (role) {
        SentenceRole.SUBJECT -> ext.roleSubject
        SentenceRole.VERB -> ext.roleVerb
        SentenceRole.CONNECTOR -> ext.roleConnector
        SentenceRole.OBJECT -> ext.roleObject
        SentenceRole.COMPLEMENT -> ext.roleComplement
        SentenceRole.PLAIN -> MaterialTheme.colorScheme.outline
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SentenceRoleLegend() {
    val items = listOf(
        SentenceRole.SUBJECT to "Özne",
        SentenceRole.VERB to "Yüklem",
        SentenceRole.CONNECTOR to "Bağlaç/Edat",
        SentenceRole.OBJECT to "Nesne",
        SentenceRole.COMPLEMENT to "Tümleç",
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (role, name) ->
            val c = roleColor(role)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(8.dp).background(c, CircleShape))
                Text(
                    name,
                    style = MaterialTheme.typography.labelSmall,
                    color = c,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Orta düzey örnek cümlelerde yapılandırılmış öge (Özne, Yüklem, Zaman Bağlacı, Nesne, Tümleç)
 * alt çizgili ve renk etiketli gösterimi. Recomposition'da `remember` ile önbelleğe alınır.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnderlinedSentenceView(en: String, segments: List<SentenceSegment>) {
    val cachedSegments = remember(en, segments) { segments }
    if (cachedSegments.isEmpty()) {
        Text(en, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        return
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        cachedSegments.forEach { seg ->
            if (seg.role == SentenceRole.PLAIN || seg.label.isBlank()) {
                Text(
                    text = seg.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                val accent = roleColor(seg.role)
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = seg.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .drawBehind {
                                val strokePx = 2.5.dp.toPx()
                                val y = size.height - strokePx / 2f
                                drawLine(
                                    color = accent,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokePx,
                                )
                            }
                            .padding(bottom = 3.dp),
                    )
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        contentColor = accent,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Taktikler ve ÖSYM Tuzakları — açık ve koyu temada yüksek kontrastlı vurgu bloğu. */
@Composable
internal fun TacticsAndOsymTrapsSection(tactics: List<String>, traps: List<String>) {
    val ext = LocalExtendedColors.current
    val bg = ext.tacticBg
    val border = ext.tacticBorder
    val headerColor = ext.tacticHeader
    val textColor = ext.tacticText
    val badgeBg = ext.tacticBadgeBg

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = bg,
            contentColor = textColor,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(2.dp, border),
            shadowElevation = 2.dp,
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
                HorizontalDivider(color = border.copy(alpha = 0.45f))
                tactics.forEachIndexed { idx, item ->
                    Row(
                        Modifier.fillMaxWidth(),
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
                            item,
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
            Surface(
                color = ext.trapBg,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, ext.trapBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            "ÖSYM Tuzaklarına Dikkat",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    traps.forEach { trap ->
                        Text("• $trap", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun GrammarPatternRow(p: GrammarPattern) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                p.pattern,
                style = MaterialTheme.typography.labelLarge,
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
private fun GrammarEntryCard(index: Int, entry: GrammarEntry) {
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        "$index. ${entry.term}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (entry.exampleEn.isNotBlank()) {
                    SpeakButton(entry.exampleEn, "Örnek cümleyi dinle")
                }
            }
            Text(
                "Anlam / İşlev: ${entry.function}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (entry.structure.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Yapı: ${entry.structure}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            if (entry.exampleEn.isNotBlank()) {
                Text(entry.exampleEn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            if (entry.exampleTr.isNotBlank()) {
                Text(
                    entry.exampleTr,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GrammarExampleCard(
    index: Int,
    badge: String,
    ex: GrammarExample,
    showUnderlinedStructure: Boolean = false,
) {
    val ext = LocalExtendedColors.current
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                SpeakButton(ex.en, "Örnek cümleyi dinle")
            }
            if (showUnderlinedStructure && ex.segments.isNotEmpty()) {
                UnderlinedSentenceView(ex.en, ex.segments)
            } else {
                Text(ex.en, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(
                ex.tr,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ex.focus.isNotBlank()) {
                Surface(
                    color = ext.tacticBadgeBg,
                    contentColor = ext.tacticText,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Odak: ${ex.focus}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
