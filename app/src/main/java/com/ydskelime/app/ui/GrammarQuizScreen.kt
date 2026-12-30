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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.GrammarQuizAnswer
import com.ydskelime.app.domain.GrammarQuizGenerator
import com.ydskelime.app.domain.GrammarQuizQuestion
import com.ydskelime.app.domain.YdsExamGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface GrammarQuizUi {
    data object Loading : GrammarQuizUi
    data class Empty(val message: String) : GrammarQuizUi
    data class QuestionUi(
        val index: Int,
        val total: Int,
        val question: GrammarQuizQuestion,
        val selected: Int?,
        val topicTitle: String,
    ) : GrammarQuizUi

    data class ResultUi(
        val category: String,
        val answers: List<GrammarQuizAnswer>,
        val topicTitles: Map<String, String>,
    ) : GrammarQuizUi {
        val correct: Int get() = answers.count { it.correct }
        val scorePercent: Int get() = YdsExamGenerator.scorePercent(correct, answers.size)
    }
}

class GrammarQuizViewModel(
    private val repo: Repository,
    val category: String,
    val preferredTopicId: String? = null,
) : ViewModel() {
    private val _ui = MutableStateFlow<GrammarQuizUi>(GrammarQuizUi.Loading)
    val ui: StateFlow<GrammarQuizUi> = _ui

    private var questions: List<GrammarQuizQuestion> = emptyList()
    private var topicTitles: Map<String, String> = emptyMap()
    private val answers = ArrayList<GrammarQuizAnswer>()
    private var currentIdx = 0
    var activeTitle: String = category
        private set

    init {
        startQuiz()
    }

    fun startQuiz() {
        _ui.value = GrammarQuizUi.Loading
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val all = repo.grammarQuizQuestions()
                val titles = repo.grammarTopics().associate { it.id to it.title }
                val picked = withContext(Dispatchers.Default) {
                    GrammarQuizGenerator.generateForCategory(all, category, preferredTopicId = preferredTopicId)
                }
                picked to titles
            }
            questions = loaded.first
            topicTitles = loaded.second
            activeTitle = preferredTopicId?.let { topicTitles[it] } ?: category
            answers.clear()
            currentIdx = 0
            if (questions.isEmpty()) {
                _ui.value = GrammarQuizUi.Empty("$category başlığı için quiz sorusu bulunamadı.")
            } else {
                val first = questions[0]
                _ui.value = GrammarQuizUi.QuestionUi(
                    index = 0,
                    total = questions.size,
                    question = first,
                    selected = null,
                    topicTitle = topicTitles[first.grammarTopicId] ?: first.category,
                )
            }
        }
    }

    fun choose(optionIndex: Int) {
        val cur = _ui.value as? GrammarQuizUi.QuestionUi ?: return
        if (cur.selected != null) return
        answers.add(GrammarQuizAnswer(cur.question, optionIndex))
        _ui.value = cur.copy(selected = optionIndex)
    }

    fun next() {
        val cur = _ui.value as? GrammarQuizUi.QuestionUi ?: return
        if (cur.selected == null) return
        val nextIdx = currentIdx + 1
        if (nextIdx < questions.size) {
            currentIdx = nextIdx
            val q = questions[nextIdx]
            _ui.value = GrammarQuizUi.QuestionUi(
                index = nextIdx,
                total = questions.size,
                question = q,
                selected = null,
                topicTitle = topicTitles[q.grammarTopicId] ?: q.category,
            )
        } else {
            val snapshot = answers.toList()
            val correctCount = snapshot.count { it.correct }
            viewModelScope.launch {
                repo.saveGrammarQuizResult(activeTitle, snapshot.size, correctCount)
                _ui.value = GrammarQuizUi.ResultUi(activeTitle, snapshot, topicTitles)
            }
        }
    }
}

/** Gramer ana başlığı tamamlandığında çözülen 5 şıklı (A-E) YDS tarzı gramer quizi. */
@Composable
fun GrammarQuizScreen(
    vm: GrammarQuizViewModel,
    onDone: () -> Unit,
    onOpenTopic: (String) -> Unit,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    val inProgress = ui is GrammarQuizUi.QuestionUi
    val requestBack = { if (inProgress) confirmExit = true else onDone() }
    BackHandler(enabled = inProgress) { confirmExit = true }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Gramer quizinden çıkılsın mı?") },
            text = { Text("Quiz tamamlanmadan çıkarsan bu oturum kaydedilmez.") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onDone() }) { Text("Çık") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("Devam Et") }
            },
        )
    }

    Scaffold(topBar = { TopBar("${vm.activeTitle} Sınavı", requestBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            when (val s = ui) {
                GrammarQuizUi.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Konu sınavı ve paragraf soruları hazırlanıyor…")
                    }
                }
                is GrammarQuizUi.Empty -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.message, textAlign = TextAlign.Center)
                    Button(onClick = onDone) { Text("Gramer'e Dön") }
                }
                is GrammarQuizUi.QuestionUi -> GrammarQuizQuestionBody(
                    state = s,
                    onChoose = vm::choose,
                    onNext = vm::next,
                    onOpenTopic = onOpenTopic,
                )
                is GrammarQuizUi.ResultUi -> GrammarQuizResultBody(
                    result = s,
                    onRestart = vm::startQuiz,
                    onDone = onDone,
                    onOpenTopic = onOpenTopic,
                )
            }
        }
    }
}

@Composable
private fun GrammarQuizQuestionBody(
    state: GrammarQuizUi.QuestionUi,
    onChoose: (Int) -> Unit,
    onNext: () -> Unit,
    onOpenTopic: (String) -> Unit,
) {
    val q = state.question
    val answered = state.selected != null
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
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
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    q.questionType.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        AppProgress((state.index + 1f) / state.total.coerceAtLeast(1))

        if (q.passageText.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.passageTitle.isNotBlank()) {
                        Text(
                            q.passageTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(q.passageText, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        AppCard {
            Text(q.prompt, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        }

        q.options.forEachIndexed { idx, opt ->
            val letter = YdsExamGenerator.OPTION_LETTERS.getOrElse(idx) { "${idx + 1}" }
            val isCorrect = idx == q.correctIndex
            val isChosen = idx == state.selected
            val bg = when {
                !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                isChosen -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val fg = when {
                !answered -> MaterialTheme.colorScheme.onSurface
                isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                isChosen -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val borderColor = when {
                !answered -> MaterialTheme.colorScheme.outlineVariant
                isCorrect -> MaterialTheme.colorScheme.secondary
                isChosen -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            OutlinedButton(
                onClick = { onChoose(idx) },
                enabled = !answered,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (answered && (isCorrect || isChosen)) 2.dp else 1.dp, borderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bg,
                    contentColor = fg,
                    disabledContainerColor = bg,
                    disabledContentColor = fg,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("$letter)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(opt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (ok) "Doğru cevap!" else "Yanlış — Doğru şık: ${YdsExamGenerator.OPTION_LETTERS[q.correctIndex]}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (q.sentenceTr.isNotBlank()) {
                        Text(
                            "Tam Türkçe Çeviri: ${q.sentenceTr}",
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                        )
                    }
                    Text(q.explanation, style = MaterialTheme.typography.bodySmall)
                    if (q.tips.isNotBlank()) {
                        Text(q.tips, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { onOpenTopic(q.grammarTopicId) }) {
                        Text("Konu Anlatımı: ${state.topicTitle} →")
                    }
                }
            }
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(if (state.index + 1 < state.total) "Sonraki Soru" else "Sınavı Bitir")
            }
        }
    }
}

@Composable
private fun GrammarQuizResultBody(
    result: GrammarQuizUi.ResultUi,
    onRestart: () -> Unit,
    onDone: () -> Unit,
    onOpenTopic: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "gq_res_summary") {
            AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "${result.category} Bölüm Sınavı Sonucu",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "${result.correct} Doğru · ${result.answers.size - result.correct} Yanlış (%${result.scorePercent})",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "Sonuç kaydedildi. Tüm gramer konularını dilediğin zaman tekrar edebilirsin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        itemsIndexed(result.answers, key = { idx, a -> "gq_ans_${idx}_${a.question.id}" }) { idx, ans ->
            val q = ans.question
            val correctLetter = YdsExamGenerator.OPTION_LETTERS[q.correctIndex]
            val title = result.topicTitles[q.grammarTopicId] ?: q.category
            AppCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Soru ${idx + 1} · ${q.questionType.label}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (ans.correct) "Doğru" else "Yanlış",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (ans.correct) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                    if (q.passageText.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (q.passageTitle.isNotBlank()) {
                                    Text(
                                        q.passageTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(q.passageText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text(q.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Doğru cevap: $correctLetter) ${q.options[q.correctIndex]}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (q.sentenceTr.isNotBlank()) {
                        Text(q.sentenceTr, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                    }
                    Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (q.tips.isNotBlank()) {
                        Text(q.tips, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { onOpenTopic(q.grammarTopicId) }) {
                        Text("Konu Anlatımı: $title →")
                    }
                }
            }
        }

        item(key = "gq_res_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRestart, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text("Bölüm Sınavını Tekrar Çöz")
                }
                OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text("Gramer Bölümüne Dön")
                }
            }
        }
    }
}
