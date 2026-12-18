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
    val total: Int,
)

sealed interface YdsUi {
    data class Loading(val message: String = "YDS deneme sınavı hazırlanıyor…") : YdsUi
    data class Empty(val message: String) : YdsUi
    data class QuestionUi(
        val index: Int,
        val total: Int,
        val question: YdsQuestion,
        val selected: Int?,
    ) : YdsUi

    data class ResultUi(
        val answers: List<YdsAnswer>,
        val breakdown: List<SectionBreakdown>,
    ) : YdsUi {
        val correct: Int get() = answers.count { it.correct }
        val wrong: Int get() = answers.size - correct
    }
}

class YdsExamViewModel(
    private val repo: Repository,
    private val size: YdsExamSize,
) : ViewModel() {
    private val _ui = MutableStateFlow<YdsUi>(YdsUi.Loading())
    val ui: StateFlow<YdsUi> = _ui

    private var questions: List<YdsQuestion> = emptyList()
    private val answers = ArrayList<YdsAnswer>()
    private var currentIdx = 0
    private var allBankIds: Set<String> = emptySet()
    private var allStudiedWordIds: List<Int> = emptyList()

    init {
        startNewExam()
    }

    fun startNewExam() {
        _ui.value = YdsUi.Loading("YDS deneme sınavı hazırlanıyor…")
        viewModelScope.launch {
            val generated = withContext(Dispatchers.IO) {
                repo.ensureInitialized()
                val studied = repo.studiedWords()
                if (studied.size < YdsExamGenerator.MIN_STUDIED_WORDS) {
                    return@withContext null
                }
                val pool = repo.pool()
                val bank = repo.ydsBank()
                val recentBank = repo.recentYdsItemIds()
                val recentWords = repo.recentExamWordIds()
                allBankIds = bank.allBankIds()
                allStudiedWordIds = studied.map { it.id }
                withContext(Dispatchers.Default) {
                    YdsExamGenerator(pool, bank).generate(
                        studiedWords = studied,
                        size = size,
                        recentBankIds = recentBank,
                        recentWordIds = recentWords,
                    )
                }
            }
            if (generated.isNullOrEmpty()) {
                _ui.value = YdsUi.Empty(
                    "YDS Deneme Sınavı için en az ${YdsExamGenerator.MIN_STUDIED_WORDS} kelime çalışmış olmalısın.",
                )
                return@launch
            }
            questions = generated
            answers.clear()
            currentIdx = 0
            _ui.value = YdsUi.QuestionUi(0, questions.size, questions[0], selected = null)
        }
    }

    fun choose(optionIndex: Int) {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.selected != null) return
        answers += YdsAnswer(cur.question, optionIndex)
        _ui.value = cur.copy(selected = optionIndex)
    }

    fun next() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.selected == null) return
        val nextIdx = currentIdx + 1
        if (nextIdx < questions.size) {
            currentIdx = nextIdx
            _ui.value = YdsUi.QuestionUi(nextIdx, questions.size, questions[nextIdx], selected = null)
        } else {
            finishExam()
        }
    }

    private fun finishExam() {
        val snapshot = answers.toList()
        val breakdown = YdsSection.entries.mapNotNull { sec ->
            val list = snapshot.filter { it.question.section == sec }
            if (list.isEmpty()) null else SectionBreakdown(sec, list.count { it.correct }, list.size)
        }
        _ui.value = YdsUi.Loading("Sonuç kaydediliyor…")
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val correct = snapshot.count { it.correct }
                val wrong = snapshot.size - correct
                val wrongWordIds = snapshot.filter { !it.correct }.mapNotNull { it.question.wordId }
                repo.recordYdsExamResult(correct, wrong, wrongWordIds)
                val askedBankIds = snapshot.mapNotNull { it.question.bankItemId }
                if (askedBankIds.isNotEmpty()) repo.recordYdsItems(askedBankIds, allBankIds)
                val askedWordIds = snapshot.mapNotNull { it.question.wordId }
                if (askedWordIds.isNotEmpty() && allStudiedWordIds.isNotEmpty()) {
                    repo.recordExamWords(askedWordIds, allStudiedWordIds)
                }
            }
            _ui.value = YdsUi.ResultUi(snapshot, breakdown)
        }
    }
}

@Composable
fun YdsExamScreen(
    vm: YdsExamViewModel,
    onDone: () -> Unit,
    onOpenCard: (Int) -> Unit,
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
            text = { Text("Bu YDS deneme sınavının ilerlemesi kaydedilmeyecek.") },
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
                is YdsUi.QuestionUi -> YdsQuestionView(s, onChoose = vm::choose, onNext = vm::next)
                is YdsUi.ResultUi -> YdsResultView(
                    result = s,
                    onRestart = vm::startNewExam,
                    onDone = onDone,
                    onOpenCard = onOpenCard,
                )
            }
        }
    }
}

@Composable
private fun YdsQuestionView(
    state: YdsUi.QuestionUi,
    onChoose: (Int) -> Unit,
    onNext: () -> Unit,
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

        if (answered) {
            val ok = state.selected == q.correctIndex
            Surface(
                color = if (ok) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                contentColor = if (ok) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (ok) "Doğru cevap!" else "Yanlış cevap — Doğru şık: ${YdsExamGenerator.OPTION_LETTERS[q.correctIndex]}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(q.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (state.index + 1 < state.total) "Sonraki Soru" else "Sonucu Gör")
            }
        }
    }
}

@Composable
private fun YdsResultView(
    result: YdsUi.ResultUi,
    onRestart: () -> Unit,
    onDone: () -> Unit,
    onOpenCard: (Int) -> Unit,
) {
    val total = result.answers.size
    val pct = if (total == 0) 0 else (result.correct * 100) / total
    val wrongAnswers = remember(result) { result.answers.filter { !it.correct } }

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
                        "${result.correct} / $total (%$pct)",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "${result.correct} doğru • ${result.wrong} yanlış",
                        style = MaterialTheme.typography.bodyMedium,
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

        if (wrongAnswers.isNotEmpty()) {
            item(key = "wrong_header") {
                Text(
                    "Yanlış Yapılan Sorular (${wrongAnswers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(wrongAnswers, key = { "wrong_${it.question.id}" }) { ans ->
                val q = ans.question
                val chosenLetter = YdsExamGenerator.OPTION_LETTERS.getOrElse(ans.selectedIndex) { "?" }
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
                        Text(
                            "Senin cevabın: $chosenLetter) ${q.options[ans.selectedIndex]}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            "Doğru cevap: $correctLetter) ${q.options[q.correctIndex]}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            q.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        q.wordId?.let { wid ->
                            OutlinedButton(onClick = { onOpenCard(wid) }) {
                                Text("Kelime Kartını Aç")
                            }
                        }
                    }
                }
            }
        }

        item(key = "result_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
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
