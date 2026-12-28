package com.ydskelime.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsAvailability
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsQuestion
import com.ydskelime.app.domain.YdsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SectionBreakdown(
    val section: YdsSection,
    val correct: Int,
    val wrong: Int,
    val blank: Int,
    val total: Int,
)

sealed interface YdsUi {
    data class Loading(val message: String = "YDS deneme sınavı hazırlanıyor…") : YdsUi
    data class Empty(val message: String) : YdsUi
    data class Exhausted(val availability: YdsAvailability) : YdsUi
    data class QuestionUi(
        val index: Int,
        val total: Int,
        val question: YdsQuestion,
        /** null: henüz karar verilmedi; -1: boş bırakıldı; 0..4: seçilen şık. */
        val selected: Int?,
        val wordLabels: Map<Int, String> = emptyMap(),
        val grammarTitles: Map<String, String> = emptyMap(),
    ) : YdsUi

    data class ResultUi(
        val examId: Long,
        val answers: List<YdsAnswer>,
        val breakdown: List<SectionBreakdown>,
        val usedRecycledItems: Boolean,
        val wordLabels: Map<Int, String> = emptyMap(),
        val grammarTitles: Map<String, String> = emptyMap(),
    ) : YdsUi {
        val correct: Int get() = answers.count { it.correct }
        val wrong: Int get() = answers.count { it.isWrong }
        val blank: Int get() = answers.count { it.isBlank }
        val scorePercent: Int get() = YdsExamGenerator.scorePercent(correct, answers.size)
    }
}

class YdsExamViewModel(
    private val repo: Repository,
    private val initialSize: YdsExamSize,
    private val initialAllowRecycle: Boolean = false,
    private val replayExamId: Long? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow<YdsUi>(YdsUi.Loading())
    val ui: StateFlow<YdsUi> = _ui

    private var activeSize: YdsExamSize = initialSize
    private var activeSourceExamId: Long? = replayExamId
    private var usedRecycledItems: Boolean = false
    private var questions: List<YdsQuestion> = emptyList()
    private var wordLabels: Map<Int, String> = emptyMap()
    private var grammarTitles: Map<String, String> = emptyMap()
    private val answersByIndex = HashMap<Int, YdsAnswer>()
    private var currentIdx = 0

    init {
        if (replayExamId != null) {
            startReplay(replayExamId)
        } else {
            startNewExam(allowRecycle = initialAllowRecycle)
        }
    }

    private fun startReplay(examId: Long) {
        _ui.value = YdsUi.Loading("Kayıtlı deneme sınavı yeniden hazırlanıyor…")
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repo.ensureInitialized()
                val rec = repo.ydsExamRecord(examId) ?: return@withContext null
                val bank = repo.ydsBank()
                val replayed = withContext(Dispatchers.Default) {
                    YdsExamGenerator(bank).prepareReplay(rec.answers.map { it.question })
                }
                YdsExamSize.fromName(rec.exam.sizeName) to replayed
            }
            if (loaded == null || loaded.second.isEmpty()) {
                _ui.value = YdsUi.Empty("Kayıtlı deneme sınavı bulunamadı.")
                return@launch
            }
            activeSize = loaded.first
            activeSourceExamId = examId
            usedRecycledItems = true
            questions = loaded.second
            preloadMetadata(questions)
            answersByIndex.clear()
            currentIdx = 0
            _ui.value = YdsUi.QuestionUi(0, questions.size, questions[0], selected = null, wordLabels, grammarTitles)
        }
    }

    private suspend fun preloadMetadata(qs: List<YdsQuestion>) = withContext(Dispatchers.IO) {
        val allWordIds = qs.flatMap { it.wordIds }.distinct()
        wordLabels = if (allWordIds.isEmpty()) emptyMap() else repo.byIds(allWordIds).associate { it.id to it.word }
        grammarTitles = repo.grammarTopics().associate { it.id to it.title }
    }

    fun startNewExam(allowRecycle: Boolean = false) {
        _ui.value = YdsUi.Loading("Bağımsız YDS deneme sınavı hazırlanıyor…")
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                repo.ensureInitialized()
                val studiedIds = repo.studiedWordIds().toSet()
                if (studiedIds.size < YdsExamGenerator.MIN_STUDIED_WORDS) {
                    return@withContext null
                }
                val bank = repo.ydsBank()
                val usage = repo.ydsUsageMap()
                withContext(Dispatchers.Default) {
                    val gen = YdsExamGenerator(bank)
                    val avail = gen.availability(activeSize, usage)
                    if (!allowRecycle && !avail.hasEnoughFresh) {
                        avail to null
                    } else {
                        avail to gen.generate(studiedIds, activeSize, usage, allowRecycle = allowRecycle)
                    }
                }
            }
            if (outcome == null) {
                _ui.value = YdsUi.Empty(
                    "YDS Deneme Sınavı için en az ${YdsExamGenerator.MIN_STUDIED_WORDS} kelime çalışmış olmalısın.",
                )
                return@launch
            }
            val (avail, generated) = outcome
            if (generated == null) {
                _ui.value = YdsUi.Exhausted(avail)
                return@launch
            }
            if (generated.questions.isEmpty()) {
                _ui.value = YdsUi.Empty("Bu ayarlarla üretilebilecek soru bulunamadı.")
                return@launch
            }
            activeSourceExamId = null
            usedRecycledItems = generated.usedRecycledItems
            questions = generated.questions
            preloadMetadata(questions)
            answersByIndex.clear()
            currentIdx = 0
            _ui.value = YdsUi.QuestionUi(0, questions.size, questions[0], selected = null, wordLabels, grammarTitles)
        }
    }

    fun choose(optionIndex: Int) {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.selected != null && cur.selected != YdsAnswer.BLANK_OPTION) return
        answersByIndex[cur.index] = YdsAnswer(cur.question, optionIndex)
        _ui.value = cur.copy(selected = optionIndex)
    }

    fun skipBlank() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.selected != null) return
        answersByIndex[cur.index] = YdsAnswer(cur.question, YdsAnswer.BLANK_OPTION)
        _ui.value = cur.copy(selected = YdsAnswer.BLANK_OPTION)
    }

    fun previous() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.index <= 0) return
        val prevIdx = cur.index - 1
        currentIdx = prevIdx
        _ui.value = YdsUi.QuestionUi(
            index = prevIdx,
            total = questions.size,
            question = questions[prevIdx],
            selected = answersByIndex[prevIdx]?.selectedIndex,
            wordLabels = wordLabels,
            grammarTitles = grammarTitles,
        )
    }

    fun next() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.selected == null) return
        val nextIdx = currentIdx + 1
        if (nextIdx < questions.size) {
            currentIdx = nextIdx
            _ui.value = YdsUi.QuestionUi(
                index = nextIdx,
                total = questions.size,
                question = questions[nextIdx],
                selected = answersByIndex[nextIdx]?.selectedIndex,
                wordLabels = wordLabels,
                grammarTitles = grammarTitles,
            )
        } else {
            finishExam()
        }
    }

    private fun finishExam() {
        val snapshot = questions.mapIndexed { idx, q ->
            answersByIndex[idx] ?: YdsAnswer(q, YdsAnswer.BLANK_OPTION)
        }
        val breakdown = YdsSection.entries.mapNotNull { sec ->
            val list = snapshot.filter { it.question.section == sec }
            if (list.isEmpty()) null else SectionBreakdown(
                section = sec,
                correct = list.count { it.correct },
                wrong = list.count { it.isWrong },
                blank = list.count { it.isBlank },
                total = list.size,
            )
        }
        _ui.value = YdsUi.Loading("Deneme sınavı kaydediliyor…")
        viewModelScope.launch {
            val savedId = repo.saveYdsExam(
                size = activeSize,
                answers = snapshot,
                sourceExamId = activeSourceExamId,
            )
            _ui.value = YdsUi.ResultUi(
                examId = savedId,
                answers = snapshot,
                breakdown = breakdown,
                usedRecycledItems = usedRecycledItems,
                wordLabels = wordLabels,
                grammarTitles = grammarTitles,
            )
        }
    }
}

@Composable
fun YdsExamScreen(
    vm: YdsExamViewModel,
    onDone: () -> Unit,
    onReviewExam: (Long) -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit = {},
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    val inProgress = ui is YdsUi.QuestionUi
    val requestBack = { if (inProgress) confirmExit = true else onDone() }
    BackHandler(enabled = inProgress) { confirmExit = true }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Sınavdan çıkılsın mı?") },
            text = { Text("Bu YDS deneme sınavı tamamlanmadan çıkarsan kaydedilmeyecek.") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onDone() }) { Text("Çık") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("Devam Et") }
            },
        )
    }

    Scaffold(topBar = { TopBar("YDS Deneme Sınavı", requestBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            when (val s = ui) {
                is YdsUi.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(s.message)
                    }
                }
                is YdsUi.Empty -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = onDone) { Text("Sınavlara Dön") }
                }
                is YdsUi.Exhausted -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (s.availability.completelyExhausted) "Yeni Bağımsız Sorular Tükendi"
                        else "Seçilen Boyut İçin Yeni Sorular Yetersiz",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Kalan çözülmemiş bağımsız soru: ${s.availability.freshQuestions} / ${s.availability.totalQuestions}. " +
                            "En eski ve en az çözülen sorulardan dengeli seçimle yeni bir deneme başlatabilirsin.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { vm.startNewExam(allowRecycle = true) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("En Eski / En Az Çözülenlerden Devam Et")
                    }
                    OutlinedButton(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Sınavlara Dön")
                    }
                }
                is YdsUi.QuestionUi -> YdsQuestionView(
                    state = s,
                    onChoose = vm::choose,
                    onSkipBlank = vm::skipBlank,
                    onPrevious = vm::previous,
                    onNext = vm::next,
                    onOpenCard = onOpenCard,
                    onOpenGrammar = onOpenGrammar,
                )
                is YdsUi.ResultUi -> YdsResultView(
                    result = s,
                    onReviewExam = { onReviewExam(s.examId) },
                    onRestart = { vm.startNewExam(allowRecycle = false) },
                    onDone = onDone,
                    onOpenCard = onOpenCard,
                    onOpenGrammar = onOpenGrammar,
                )
            }
        }
    }
}

@Composable
private fun YdsQuestionView(
    state: YdsUi.QuestionUi,
    onChoose: (Int) -> Unit,
    onSkipBlank: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit,
) {
    val q = state.question
    val answered = state.selected != null
    val scroll = rememberScrollState()

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Soru ${state.index + 1} / ${state.total}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    q.section.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        AppProgress((state.index + 1).toFloat() / state.total.coerceAtLeast(1))

        if (!q.passageText.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!q.passageTitle.isNullOrBlank()) {
                        Text(
                            q.passageTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(q.passageText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        AppCard {
            Text(
                q.prompt,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp),
            )
        }

        q.options.forEachIndexed { idx, opt ->
            val letter = YdsExamGenerator.OPTION_LETTERS.getOrElse(idx) { "${idx + 1}" }
            val isCorrectOpt = idx == q.correctIndex
            val isSelected = idx == state.selected
            val bg = when {
                !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                isCorrectOpt -> MaterialTheme.colorScheme.secondaryContainer
                isSelected -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val fg = when {
                !answered -> MaterialTheme.colorScheme.onSurface
                isCorrectOpt -> MaterialTheme.colorScheme.onSecondaryContainer
                isSelected -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val borderColor = when {
                !answered -> MaterialTheme.colorScheme.outlineVariant
                isCorrectOpt -> MaterialTheme.colorScheme.secondary
                isSelected -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            OutlinedButton(
                onClick = { onChoose(idx) },
                enabled = !answered,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (answered && (isCorrectOpt || isSelected)) 2.dp else 1.dp, borderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bg,
                    contentColor = fg,
                    disabledContainerColor = bg,
                    disabledContentColor = fg,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        "$letter)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        opt,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (!answered) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.index > 0) {
                    TextButton(onClick = onPrevious) { Text("← Önceki") }
                } else {
                    Spacer(Modifier.size(1.dp))
                }
                TextButton(onClick = onSkipBlank) { Text("Boş Bırak") }
            }
        } else {
            val isBlank = state.selected == YdsAnswer.BLANK_OPTION
            val ok = !isBlank && state.selected == q.correctIndex
            val bannerBg = when {
                ok -> MaterialTheme.colorScheme.secondaryContainer
                isBlank -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.errorContainer
            }
            val bannerFg = when {
                ok -> MaterialTheme.colorScheme.onSecondaryContainer
                isBlank -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onErrorContainer
            }
            val heading = when {
                ok -> "Doğru cevap!"
                isBlank -> "Boş bırakıldı — Doğru şık: ${YdsExamGenerator.OPTION_LETTERS[q.correctIndex]}"
                else -> "Yanlış cevap — Doğru şık: ${YdsExamGenerator.OPTION_LETTERS[q.correctIndex]}"
            }
            Surface(
                color = bannerBg,
                contentColor = bannerFg,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(heading, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    YdsQuestionSolutionBox(
                        question = q,
                        wordLabels = state.wordLabels,
                        grammarTitles = state.grammarTitles,
                        onOpenCard = onOpenCard,
                        onOpenGrammar = onOpenGrammar,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.index > 0) {
                    OutlinedButton(
                        onClick = onPrevious,
                        modifier = Modifier.weight(0.45f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("← Önceki")
                    }
                }
                Button(
                    onClick = onNext,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (state.index + 1 < state.total) "Sonraki Soru" else "Sınavı Bitir ve Kaydet")
                }
            }
        }
    }
}

@Composable
private fun YdsResultView(
    result: YdsUi.ResultUi,
    onReviewExam: () -> Unit,
    onRestart: () -> Unit,
    onDone: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit,
) {
    val total = result.answers.size
    val missedAnswers = remember(result) { result.answers.filter { !it.correct } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "score_summary") {
            AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "YDS Deneme Sonucu",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "${result.correct} / $total (%${result.scorePercent})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "${result.correct} doğru • ${result.wrong} yanlış • ${result.blank} boş",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "Sınav geçmişe kaydedildi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        item(key = "section_breakdown") {
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bölüm Dağılımı", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    result.breakdown.forEach { b ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(b.section.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${b.correct} / ${b.total}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        if (missedAnswers.isNotEmpty()) {
            item(key = "missed_header") {
                Text(
                    "Yanlış ve Boş Sorular (${missedAnswers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(missedAnswers, key = { "missed_${it.question.id}" }) { ans ->
                val q = ans.question
                val correctLetter = YdsExamGenerator.OPTION_LETTERS[q.correctIndex]
                AppCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            q.section.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(q.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        if (ans.isBlank) {
                            Text(
                                "Senin cevabın: Boş bırakıldı",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        } else {
                            val chosenLetter = YdsExamGenerator.OPTION_LETTERS.getOrElse(ans.selectedIndex) { "?" }
                            Text(
                                "Senin cevabın: $chosenLetter) ${q.options[ans.selectedIndex]}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(
                            "Doğru cevap: $correctLetter) ${q.options[q.correctIndex]}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        YdsQuestionSolutionBox(
                            question = q,
                            wordLabels = result.wordLabels,
                            grammarTitles = result.grammarTitles,
                            onOpenCard = onOpenCard,
                            onOpenGrammar = onOpenGrammar,
                        )
                    }
                }
            }
        }

        item(key = "result_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onReviewExam,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Tüm Soruları İncele")
                }
                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Yeni YDS Denemesi")
                }
                OutlinedButton(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Sınavlara Dön")
                }
            }
        }
    }
}
