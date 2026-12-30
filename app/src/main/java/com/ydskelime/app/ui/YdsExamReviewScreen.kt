package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.AddToMyStudyResult
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.YdsExamRecord
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsQuestion
import com.ydskelime.app.domain.YdsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ReviewFilter(val label: String) {
    ALL("Tümü"),
    WRONG("Yanlışlar"),
    BLANK("Boşlar"),
    CORRECT("Doğrular"),
}

sealed interface YdsReviewUi {
    data object Loading : YdsReviewUi
    data object NotFound : YdsReviewUi
    data class Ready(
        val record: YdsExamRecord,
        val breakdown: List<SectionBreakdown>,
        val wordLabels: Map<Int, String>,
        val grammarTitles: Map<String, String>,
    ) : YdsReviewUi
}

class YdsExamReviewViewModel(
    private val repo: Repository,
    private val examId: Long,
) : ViewModel() {
    private val _ui = MutableStateFlow<YdsReviewUi>(YdsReviewUi.Loading)
    val ui: StateFlow<YdsReviewUi> = _ui
    val myStudyWordIds = repo.myStudyWordIdsFlow()

    suspend fun addWordToMyStudy(wordId: Int): AddToMyStudyResult = repo.addWordToMyStudy(wordId)

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val rec = repo.ydsExamRecord(examId) ?: return@withContext null
                val allWordIds = rec.answers.flatMap { it.question.wordIds }.distinct()
                val wordsMap = if (allWordIds.isEmpty()) emptyMap()
                else repo.byIds(allWordIds).associate { it.id to it.word }
                val grammarMap = repo.grammarTopics().associate { it.id to it.title }
                Triple(rec, wordsMap, grammarMap)
            }
            if (loaded == null) {
                _ui.value = YdsReviewUi.NotFound
                return@launch
            }
            val (rec, wordsMap, grammarMap) = loaded
            val breakdown = YdsSection.entries.mapNotNull { sec ->
                val list = rec.answers.filter { it.question.section == sec }
                if (list.isEmpty()) null else SectionBreakdown(
                    section = sec,
                    correct = list.count { it.correct },
                    wrong = list.count { it.isWrong },
                    blank = list.count { it.isBlank },
                    total = list.size,
                )
            }
            _ui.value = YdsReviewUi.Ready(rec, breakdown, wordsMap, grammarMap)
        }
    }
}

/** Kayıtlı geçmiş bir YDS deneme sınavının tüm soru, kullanıcı cevabı, tam çeviri ve kart bağlantılı inceleme ekranı. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YdsExamReviewScreen(
    vm: YdsExamReviewViewModel,
    onBack: () -> Unit,
    onReplay: (Long) -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit = {},
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val myStudyWordIds by vm.myStudyWordIds.collectAsState(emptySet(), Dispatchers.Main.immediate)
    var filter by rememberSaveable { mutableStateOf(ReviewFilter.ALL) }
    var studyNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(topBar = { TopBar("Deneme İncelemesi", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            when (val s = ui) {
                YdsReviewUi.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Deneme kaydı yükleniyor…")
                    }
                }
                YdsReviewUi.NotFound -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Bu deneme sınavı kaydı bulunamadı.", textAlign = TextAlign.Center)
                    Button(onClick = onBack) { Text("Geri Dön") }
                }
                is YdsReviewUi.Ready -> {
                    val exam = s.record.exam
                    val indexed = remember(s.record) { s.record.answers.mapIndexed { i, a -> i to a } }
                    val filtered = remember(indexed, filter) {
                        when (filter) {
                            ReviewFilter.ALL -> indexed
                            ReviewFilter.WRONG -> indexed.filter { it.second.isWrong }
                            ReviewFilter.BLANK -> indexed.filter { it.second.isBlank }
                            ReviewFilter.CORRECT -> indexed.filter { it.second.correct }
                        }
                    }
                    val dateText = remember(exam.createdAt) { formatExamDate(exam.createdAt) }
                    val sizeLabel = remember(exam.sizeName) { YdsExamSize.fromName(exam.sizeName).label }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "review_summary") {
                            AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        "$sizeLabel • $dateText",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "%${exam.scorePercent} (${exam.correctCount} / ${exam.totalQuestions})",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "${exam.correctCount} Doğru • ${exam.wrongCount} Yanlış • ${exam.blankCount} Boş",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        item(key = "review_replay_btn") {
                            Button(
                                onClick = { onReplay(exam.id) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Bu Sınavı Yeniden Çöz")
                            }
                        }

                        item(key = "review_breakdown") {
                            AppCard {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Bölüm Dağılımı", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    s.breakdown.forEach { b ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(b.section.label, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                "${b.correct}D / ${b.wrong}Y / ${b.blank}B",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "review_filters") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val counts = mapOf(
                                    ReviewFilter.ALL to exam.totalQuestions,
                                    ReviewFilter.WRONG to exam.wrongCount,
                                    ReviewFilter.BLANK to exam.blankCount,
                                    ReviewFilter.CORRECT to exam.correctCount,
                                )
                                ReviewFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = filter == f,
                                        onClick = { filter = f },
                                        label = { Text("${f.label} (${counts[f] ?: 0})") },
                                    )
                                }
                            }
                        }

                        studyNotice?.let { (msg, isErr) ->
                            item(key = "review_study_notice") {
                                Surface(
                                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item(key = "review_filtered_empty") {
                                AppCard {
                                    Text(
                                        "Bu filtreye uyan soru bulunmuyor.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        } else {
                            items(filtered, key = { (pos, _) -> "rev_q_$pos" }) { (pos, ans) ->
                                ReviewQuestionCard(
                                    number = pos + 1,
                                    answer = ans,
                                    wordLabels = s.wordLabels,
                                    grammarTitles = s.grammarTitles,
                                    myStudyWordIds = myStudyWordIds,
                                    onOpenCard = onOpenCard,
                                    onOpenGrammar = onOpenGrammar,
                                    onAddToStudyList = { wid ->
                                        val wordLabel = s.wordLabels[wid] ?: "Kelime"
                                        scope.launch {
                                            studyNotice = when (val res = vm.addWordToMyStudy(wid)) {
                                                is AddToMyStudyResult.Added ->
                                                    "\"$wordLabel\" → ${res.studyName} (${res.currentCount}/${res.limit}) eklendi." to false
                                                is AddToMyStudyResult.AlreadyInStudy ->
                                                    "\"$wordLabel\" zaten ${res.studyName} listesinde." to false
                                                is AddToMyStudyResult.LimitReached ->
                                                    "Ayarlarda belirlenen kelime sınırına (${res.limit}) ulaştınız. Sınırı Ayarlar'dan değiştirebilirsiniz." to true
                                            }
                                        }
                                    },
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
private fun ReviewQuestionCard(
    number: Int,
    answer: YdsAnswer,
    wordLabels: Map<Int, String>,
    grammarTitles: Map<String, String>,
    myStudyWordIds: Set<Int> = emptySet(),
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit,
    onAddToStudyList: ((Int) -> Unit)? = null,
) {
    val q = answer.question
    val statusText = when {
        answer.correct -> "Doğru"
        answer.isBlank -> "Boş"
        else -> "Yanlış"
    }
    val statusBg = when {
        answer.correct -> MaterialTheme.colorScheme.secondaryContainer
        answer.isBlank -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val statusFg = when {
        answer.correct -> MaterialTheme.colorScheme.onSecondaryContainer
        answer.isBlank -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    AppCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Soru $number • ${q.section.shortLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(color = statusBg, contentColor = statusFg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }

            if (!q.passageText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!q.passageTitle.isNullOrBlank()) {
                            Text(q.passageTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(q.passageText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Text(q.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)

            q.options.forEachIndexed { idx, opt ->
                val letter = YdsExamGenerator.OPTION_LETTERS.getOrElse(idx) { "${idx + 1}" }
                val isCorrect = idx == q.correctIndex
                val isChosen = idx == answer.selectedIndex
                val bg = when {
                    isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                    isChosen -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                }
                val fg = when {
                    isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                    isChosen -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val border = when {
                    isCorrect -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                    isChosen -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
                    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                }
                val suffix = when {
                    isCorrect && isChosen -> " (Senin cevabın • Doğru)"
                    isCorrect -> " (Doğru cevap)"
                    isChosen -> " (Senin cevabın)"
                    else -> ""
                }
                Surface(
                    color = bg,
                    contentColor = fg,
                    border = border,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "$letter) $opt$suffix",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCorrect || isChosen) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            YdsQuestionSolutionBox(
                question = q,
                wordLabels = wordLabels,
                grammarTitles = grammarTitles,
                myStudyWordIds = myStudyWordIds,
                onOpenCard = onOpenCard,
                onOpenGrammar = onOpenGrammar,
                onAddToStudyList = onAddToStudyList,
            )
        }
    }
}

/**
 * Deneme sorusunun zengin açıklamalı çözüm bloğu:
 * - Tam Türkçe çeviri
 * - Açıklama + bölüme özgü Püf Noktaları / Paragraf Anahtar İpuçları
 * - Tıklanabilir Kelime Kartları ve Gramer Kartları çipleri
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YdsQuestionSolutionBox(
    question: YdsQuestion,
    wordLabels: Map<Int, String>,
    grammarTitles: Map<String, String>,
    myStudyWordIds: Set<Int> = emptySet(),
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit,
    onAddToStudyList: ((Int) -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (question.sentenceTr.isNotBlank()) {
            val trHeading = if (question.section == YdsSection.PASSAGE || question.section == YdsSection.CLOZE_TEST) {
                "Paragrafın Türkçe Çevirisi"
            } else {
                "Tam Türkçe Çeviri"
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        trHeading,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        question.sentenceTr,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                    )
                }
            }
        }

        Text(
            "Açıklama: ${question.explanation}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (question.tips.isNotBlank()) {
            val tipHeading = when (question.section) {
                YdsSection.PASSAGE -> "Paragraf Anahtar İpuçları ve Önemli Vurgular"
                YdsSection.TRANSLATION, YdsSection.RESTATEMENT -> "Çözüm Püf Noktaları"
                else -> "Önemli Vurgu / İpucu"
            }
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(tipHeading, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(question.tips, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val wordIds = question.wordIds.distinct()
        val grammarIds = question.grammarTopicIds.distinct()
        if (wordIds.isNotEmpty() || grammarIds.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                wordIds.forEach { wid ->
                    val label = wordLabels[wid]?.let { "Kelime: $it →" } ?: "Kelime Kartı →"
                    val inList = wid in myStudyWordIds
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { onOpenCard(wid) },
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        if (onAddToStudyList != null) {
                            Surface(
                                onClick = { if (!inList) onAddToStudyList(wid) },
                                enabled = !inList,
                                color = if (inList) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (inList) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                                border = BorderStroke(
                                    1.dp,
                                    if (inList) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                ),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    if (inList) "✓ Çalışma Listesinde" else "+ Çalışma Listesine Ekle",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                grammarIds.forEach { gid ->
                    val title = grammarTitles[gid]?.let { "Gramer: $it →" } ?: "Gramer Kartı →"
                    Surface(
                        onClick = { onOpenGrammar(gid) },
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
