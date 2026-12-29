package com.ydskelime.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ydskelime.app.R
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.Question
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.TypingRules
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.WordType
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.LocalAnimationsOn
import com.ydskelime.app.ui.theme.MOTION_MS
import com.ydskelime.app.ui.theme.contentChange
import com.ydskelime.app.ui.theme.correctGreen
import com.ydskelime.app.ui.theme.motion
import kotlin.math.PI
import kotlin.math.sin

private fun titleFor(kind: QuizKind, wordType: WordType? = null) = when (kind) {
    QuizKind.STUDY -> "Çalışma"
    QuizKind.MANDATORY_REVIEW -> "Zorunlu Tekrar"
    QuizKind.REVIEW_LIST -> "Yanlış Cevap Tekrarları"
    QuizKind.GENERAL_REVIEW -> "Genel Tekrar"
    QuizKind.DAILY_REVIEW -> "Günlük Hızlı Tekrar"
    QuizKind.STUCK_LIST -> "Takılan Kelimeler"
    QuizKind.FAVORITE_LIST -> "Favori Kelimeler"
    QuizKind.TYPING_EXAM -> "Yazma Sınavı"
    QuizKind.USER_STUDY -> "Benim Çalışmam"
    QuizKind.TYPE_STUDY -> wordType?.label ?: "Türüne Göre Çalış"
    QuizKind.STUDY_RETAKE -> "Çalışma Sınavı Tekrarı"
    QuizKind.SENTENCE_COMPLETION -> "Cümle Tamamlama Sınavı"
}

@Composable
fun SessionScreen(
    repo: Repository,
    vm: SessionViewModel,
    onHome: () -> Unit,
    onStart: (QuizKind) -> Unit,
    onContinue: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: ((String?) -> Unit)? = null,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    val inProgress = ui is SessionUi.Cards || ui is SessionUi.Quiz
    val back: () -> Unit = { if (inProgress) confirmExit = true else onHome() }
    BackHandler(onBack = back)

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Çıkmak istiyor musun?") },
            text = { Text("Bu oturum tamamlanmadı; çıkarsan ilerleme kaydedilmez ve oturum baştan başlar.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; onHome() }) { Text("Çık") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Devam et") } },
        )
    }

    Scaffold(topBar = { TopBar(titleFor(vm.kind, vm.wordType), onBack = back) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(16.dp)) {
            when (val s = ui) {
                SessionUi.Loading -> Column(
                    Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Hazırlanıyor…")
                }
                is SessionUi.Empty -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text(s.message, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onHome) { Text("Ana Menü") }
                }
                is SessionUi.Cards -> CardsView(repo, s, vm::goToCard, vm::startStudyQuiz, onOpenGrammar, onOpenCard)
                is SessionUi.Quiz -> QuizView(s, vm)
                is SessionUi.Result -> ResultView(s, onHome, onStart, onContinue, onOpenCard, onStartMandatoryExam)
            }
        }
    }
}

// ------------------------------------------------------------------ Kart ekranı
@Composable
private fun CardsView(
    repo: Repository,
    s: SessionUi.Cards,
    goTo: (Int) -> Unit,
    startQuiz: () -> Unit,
    onOpenGrammar: ((String?) -> Unit)? = null,
    onOpenWord: ((Int) -> Unit)? = null,
) {
    val animate = LocalAnimationsOn.current
    Column(Modifier.fillMaxSize()) {
        Text("Kart ${s.index + 1} / ${s.words.size}", style = MaterialTheme.typography.labelLarge)
        AppProgress((s.index + 1f) / s.words.size, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        AnimatedContent(
            s.words[s.index], Modifier.fillMaxWidth().weight(1f), label = "kart",
            transitionSpec = { contentChange(animate) }, contentKey = { it.id },
        ) { w ->
            FlipWordCard(
                repo, w, Modifier.fillMaxSize().padding(4.dp),
                onOpenGrammar = onOpenGrammar, onOpenWord = onOpenWord,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { goTo(s.index - 1) }, enabled = s.index > 0, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) { Text("Önceki") }
            if (s.index < s.words.lastIndex) {
                Button(onClick = { goTo(s.index + 1) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Sonraki") }
            } else {
                ActionButton(
                    ActionColor.EXAM, "Quize Başla", rememberVectorPainter(Icons.Filled.Create), startQuiz,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Quiz ekranı
@Composable
private fun QuizView(s: SessionUi.Quiz, vm: SessionViewModel) {
    val animate = LocalAnimationsOn.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Soru ${s.number} / ${s.total}", style = MaterialTheme.typography.labelLarge)
            Text("Doğru: ${s.correctSoFar}", style = MaterialTheme.typography.labelLarge, color = correctGreen)
        }
        AppProgress(s.number.toFloat() / s.total, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        AnimatedContent(
            s, Modifier.fillMaxWidth().weight(1f), label = "soru",
            transitionSpec = { contentChange(animate) }, contentKey = { it.number },
        ) { QuestionView(it, vm) }
    }
}

private fun instruction(type: QuestionType) = when (type) {
    QuestionType.EN_TO_TR -> "Bu kelimenin Türkçe karşılığı nedir?"
    QuestionType.TR_TO_EN -> "Bu anlama gelen İngilizce kelime hangisidir?"
    QuestionType.FILL_BLANK -> "Boşluğa uygun kelimeyi seçin."
    QuestionType.TYPING -> "Bu anlama gelen İngilizce kelimeyi yazın."
    QuestionType.LISTENING -> "Dinle ve yaz: duyduğun İngilizce kelimeyi yaz."
}

@Composable
private fun QuestionView(s: SessionUi.Quiz, vm: SessionViewModel) {
    val q = s.question
    if (q.type.isTyped) QuestionSound(q, s.answered)
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            s.requeueInfo?.let {
                Text(it, color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                instruction(q.type), style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PromptCard(q)
            s.typing?.let { TypingAnswer(q, it, vm) }
            q.options.forEachIndexed { i, text -> OptionCard(i, text, q, s.selected) { vm.select(i) } }
            AnimatedVisibility(s.answered, enter = fadeIn(motion()) + expandVertically(motion())) { Feedback(s) }
        }
        if (s.answered) Button(
            onClick = vm::next, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp),
        ) { Text("Devam") }
    }
}

/**
 * Yazma sorularının kendiliğinden çalan sesi: "Dinle ve yaz"da soru açılınca, her iki türde de cevaptan sonra.
 * Normal yazma sorusunda ses cevabı ele vereceği için cevaptan önce kendiliğinden çalmaz.
 */
@Composable
private fun QuestionSound(q: Question, answered: Boolean) {
    val speaker = LocalSpeaker.current
    LaunchedEffect(answered) {
        if (answered || q.type == QuestionType.LISTENING) speaker?.speak(q.accepted.first(), auto = true)
    }
}

@Composable
internal fun PromptCard(q: Question) = AppCard {
    if (q.type == QuestionType.LISTENING) Column(
        Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val speaker = LocalSpeaker.current
        FilledIconButton(onClick = { speaker?.speak(q.accepted.first()) }, modifier = Modifier.size(80.dp)) {
            Icon(painterResource(R.drawable.ic_volume), contentDescription = "Kelimeyi tekrar dinle", Modifier.size(40.dp))
        }
        SpeechWarning()
        Text(
            "Anlamı: ${q.prompt}", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val sentence = q.type == QuestionType.FILL_BLANK
            Text(
                q.prompt, Modifier.weight(1f),
                style = if (sentence) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = if (sentence) FontWeight.Normal else FontWeight.Bold,
            )
            // Cevaptan önce kendiliğinden çalmaz (cevabı söylerdi); kullanıcı isterse basıp dinler.
            if (q.type == QuestionType.TYPING) SpeakButton(q.accepted.first(), "Kelimeyi dinle")
        }
        if (q.type == QuestionType.TYPING) SpeechWarning()
    }
}

/** Ses çalınamadıysa nedeni ve giderileceği yeri açan düğme. */
@Composable
private fun SpeechWarning() {
    val speaker = LocalSpeaker.current ?: return
    val p = speaker.problem ?: return
    val context = LocalContext.current
    Text(p.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    OutlinedButton(onClick = { speaker.openSettings(context) }) {
        Text(if (p == SpeechProblem.MUTED) "Ses düzeyini aç" else "Ses ayarlarını aç")
    }
}

/** Şık: cevaptan sonra doğru şık hafifçe büyür, seçilen yanlış şık sağa sola sallanır. */
@Composable
private fun OptionCard(index: Int, text: String, q: Question, selected: Int?, onClick: () -> Unit) {
    val answered = selected != null
    val right = answered && index == q.correctIndex
    val wrong = answered && index == selected && !right
    val plain = MaterialTheme.colorScheme.surfaceContainerLow
    val mark = when {
        right -> correctGreen
        wrong -> MaterialTheme.colorScheme.error
        else -> null
    }
    val container by animateColorAsState(mark?.copy(alpha = 0.2f)?.compositeOver(plain) ?: plain, motion(), label = "şık")
    val pulse = rememberPulse(right || wrong)
    Card(
        onClick = onClick, enabled = !answered, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            if (right) (1f + 0.04f * bump(pulse.value)).let { scaleX = it; scaleY = it }
            if (wrong) translationX = shake(pulse.value) * 8.dp.toPx()
        },
        colors = CardDefaults.cardColors(containerColor = container, disabledContainerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, disabledElevation = 1.dp),
        border = mark?.let { BorderStroke(2.dp, it) },
    ) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${'A' + index})  $text", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (mark != null) Icon(
                if (right) Icons.Filled.Check else Icons.Filled.Close, contentDescription = if (right) "Doğru şık" else "Yanlış şık",
                tint = mark,
            )
        }
    }
}

/** [start] true olunca 0'dan 1'e bir kez ilerler; animasyonlar kapalıysa 1'de durur. */
@Composable
private fun rememberPulse(start: Boolean): Animatable<Float, AnimationVector1D> {
    val animate = LocalAnimationsOn.current
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(start) {
        if (start && animate) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(MOTION_MS))
        }
    }
    return pulse
}

private fun bump(t: Float) = sin(t * PI.toFloat())
private fun shake(t: Float) = sin(t * 4 * PI.toFloat()) * (1 - t)

@Composable
private fun Feedback(s: SessionUi.Quiz) {
    val q = s.question
    val typed = s.typing?.outcome
    val ok = typed?.learned ?: (s.selected == q.correctIndex)
    val color = if (ok) correctGreen else MaterialTheme.colorScheme.error
    val pulse = rememberPulse(true)
    Surface(
        color = color.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surface),
        contentColor = MaterialTheme.colorScheme.onSurface, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            if (q.type.isTyped) {
                if (ok) (1f + 0.03f * bump(pulse.value)).let { scaleX = it; scaleY = it }
                else translationX = shake(pulse.value) * 8.dp.toPx()
            }
        },
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (ok) Icons.Filled.Check else Icons.Filled.Close, contentDescription = null, tint = color)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when {
                        ok -> "Doğru!"
                        typed?.hintExhausted == true ->
                            "3 ipucu hakkı doldu, soru yanlış sayıldı. Doğru cevap: ${q.accepted.firstOrNull()}"
                        typed?.spelledCorrectly == true ->
                            "Yazım doğru, ama ${s.typing.hints} ipucu kullandın: kelime öğrenilmedi sayıldı."
                        else -> "Yanlış. Doğru cevap: ${q.accepted.firstOrNull() ?: q.options[q.correctIndex]}"
                    },
                    fontWeight = FontWeight.Bold,
                )
                Text("${s.word.word} = ${s.word.turkish}", style = MaterialTheme.typography.bodyMedium)
                if (q.type == QuestionType.FILL_BLANK && q.note != null) Text(
                    q.note, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Satır içi (inline) yazma sorusu: ayrı bir alt metin kutusu açmadan doğrudan boşluk / ipucu
 * çizgilerinin üstüne gerçek zamanlı yazma deneyimi ve 3 haklı ipucu kuralı.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun TypingAnswer(q: Question, t: SessionUi.Typing, vm: SessionViewModel) {
    val target = q.accepted.first()
    val letters = remember(target) { TypingRules.letterCount(target) }
    val slotModel = remember(target, t.text, t.revealedIndices) {
        TypingRules.buildInlineSlots(target, t.text, t.revealedIndices)
    }
    // Çok kelimeli ifadelerde kelime bütünlüğünü korumak için boşluklardan grupla
    val wordGroups = remember(slotModel) {
        val groups = ArrayList<List<TypingRules.InlineSlot>>()
        var current = ArrayList<TypingRules.InlineSlot>()
        for (slot in slotModel.slots) {
            if (!slot.isLetter && slot.fixedChar == ' ') {
                if (current.isNotEmpty()) {
                    groups.add(current)
                    current = ArrayList()
                }
            } else {
                current.add(slot)
            }
        }
        if (current.isNotEmpty()) groups.add(current)
        groups
    }
    val open = t.outcome == null
    val remaining = (TypingRules.MAX_HINTS - t.hints).coerceAtLeast(0)
    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(target, open) {
        if (open) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$letters harf", style = MaterialTheme.typography.labelLarge)
            if (open) {
                Text(
                    "Çizgilerin üstüne dokunup yaz",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Doğrudan boşluk çizgilerinin üzerine yazılan satır içi (inline) girdi alanı
        val borderColor = when {
            !open && t.outcome?.learned == true -> correctGreen
            !open -> MaterialTheme.colorScheme.error
            focused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(if (focused && open) 2.dp else 1.2.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = open) {
                    runCatching { focusRequester.requestFocus() }
                    scope.launch { bringIntoView.bringIntoView() }
                },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
            ) {
                BasicTextField(
                    value = t.text,
                    onValueChange = { if (open) vm.onType(it) },
                    enabled = open,
                    singleLine = true,
                    cursorBrush = SolidColor(Color.Transparent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { vm.submitTyped() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { st ->
                            focused = st.isFocused
                            if (st.isFocused) {
                                scope.launch { bringIntoView.bringIntoView() }
                            }
                        }
                        .semantics { contentDescription = "İngilizce kelime" },
                    decorationBox = { innerTextField ->
                        Box(Modifier.fillMaxWidth()) {
                            // Görünmez yerel girdi (IME / klavye ve test düğümü doğrudan bağlı kalır)
                            Box(Modifier.size(1.dp).alpha(0f)) { innerTextField() }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                wordGroups.forEach { group ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        group.forEach { slot ->
                                            if (!slot.isLetter) {
                                                Text(
                                                    text = slot.fixedChar?.toString().orEmpty(),
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 1.dp, vertical = 4.dp),
                                                )
                                            } else {
                                                val displayChar = slot.typedChar ?: slot.hintChar
                                                val isTyped = slot.typedChar != null
                                                val isHintOnly = !isTyped && slot.hintChar != null
                                                val activeCursor = open && focused && slot.isCursor
                                                val underlineColor = when {
                                                    !open && t.outcome?.learned == true -> correctGreen
                                                    !open -> MaterialTheme.colorScheme.error
                                                    activeCursor -> MaterialTheme.colorScheme.primary
                                                    isTyped -> MaterialTheme.colorScheme.onSurface
                                                    isHintOnly -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                }
                                                val charColor = when {
                                                    isTyped -> MaterialTheme.colorScheme.onSurface
                                                    isHintOnly -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                                    else -> Color.Transparent
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .widthIn(min = 24.dp)
                                                        .background(
                                                            color = if (activeCursor) {
                                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                            } else {
                                                                Color.Transparent
                                                            },
                                                            shape = RoundedCornerShape(6.dp),
                                                        )
                                                        .padding(horizontal = 2.dp, vertical = 2.dp),
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier.height(30.dp),
                                                    ) {
                                                        if (displayChar != null) {
                                                            Text(
                                                                text = displayChar.toString(),
                                                                style = MaterialTheme.typography.titleLarge,
                                                                fontFamily = FontFamily.Monospace,
                                                                fontWeight = if (isTyped) FontWeight.Bold else FontWeight.Medium,
                                                                fontStyle = if (isHintOnly) FontStyle.Italic else FontStyle.Normal,
                                                                color = charColor,
                                                            )
                                                        } else if (activeCursor) {
                                                            Box(
                                                                Modifier
                                                                    .width(2.dp)
                                                                    .height(22.dp)
                                                                    .background(MaterialTheme.colorScheme.primary),
                                                            )
                                                        }
                                                    }
                                                    Box(
                                                        Modifier
                                                            .width(22.dp)
                                                            .height(if (activeCursor) 3.dp else 2.dp)
                                                            .background(underlineColor, RoundedCornerShape(2.dp)),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (slotModel.overflow.isNotEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "+${slotModel.overflow}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }

        if (open) {
            OutlinedButton(
                onClick = vm::hint, enabled = true, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Info, contentDescription = null)
                Text("  İpucu (${t.hints}/${TypingRules.MAX_HINTS})")
            }
            Text(
                if (remaining > 0) {
                    "1. ipucu ilk harfi, 2. ve 3. ipucu rastgele harf açar. Kalan ipucu hakkı: $remaining"
                } else {
                    "3 ipucu hakkı doldu. Tekrar ipucu istersen soru otomatik yanlış sayılır."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { vm.submitTyped(giveUp = true) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Bilmiyorum") }
                Button(
                    onClick = { vm.submitTyped() }, enabled = t.text.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Cevapla") }
            }
        }
    }
}

// ------------------------------------------------------------------ Sonuç ekranı
@Composable
private fun ResultView(
    s: SessionUi.Result,
    onHome: () -> Unit,
    onStart: (QuizKind) -> Unit,
    onContinue: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sonuç", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatBox("Doğru", s.correct.toString(), correctGreen, Modifier.weight(1f))
            StatBox("Yanlış", s.wrong.toString(), MaterialTheme.colorScheme.error, Modifier.weight(1f))
        }
        s.typing?.let { t ->
            AppCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Yazma soruları: ${t.correct} / ${t.total} doğru", fontWeight = FontWeight.Bold)
                    if (t.tooManyHints > 0) Text(
                        "${t.tooManyHints} soru ${TypingRules.MAX_HINTS} ipucu hakkı dolduğu için yanlış sayıldı.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        when (s.kind) {
            QuizKind.STUDY, QuizKind.USER_STUDY, QuizKind.TYPE_STUDY -> if (s.wrongWords.isNotEmpty())
                Text("Öğrenilmeyen ${s.wrongWords.size} kelime Yanlış Cevap Tekrarları'na eklendi.")
            QuizKind.MANDATORY_REVIEW -> Text("Zorunlu tekrar tamamlandı.", color = correctGreen)
            QuizKind.DAILY_REVIEW -> Text("Bugünkü hızlı tekrar tamamlandı.", color = correctGreen)
            QuizKind.STUDY_RETAKE -> Text(
                "Çalışma sınavı tekrarı tamamlandı. Doğru bildiklerin tekrar listesinden çıkarıldı, yanlışlar eklendi.",
            )
            else -> Text("Doğru bildiğin kelimeler Yanlış Cevap Tekrarları'ndan çıkarıldı, yanlışlar eklendi.")
        }
        if (s.wrongWords.isNotEmpty()) {
            Text("Yanlış yapılan kelimeler", style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.weight(1f)) {
                items(s.wrongWords, key = { it.id }) { w -> WordRow(w, onClick = { onOpenCard(w.id) }, openLabel = "Kartı Aç") }
            }
        } else {
            Text("Hiç yanlış yok, tebrikler! 🎉", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
        }
        if (s.remaining > 0) {
            if (s.status.userGate == StudyGate.OPEN) ActionButton(
                ActionColor.NEW_STUDY, "Sıradaki gruba geç (${s.remaining} kelime kaldı)",
                rememberVectorPainter(Icons.Filled.PlayArrow), onContinue,
            ) else Text(
                if (s.kind == QuizKind.TYPE_STUDY)
                    "Bu türden ${s.remaining} kelime kaldı. Tekrardan sonra Türüne Göre Çalış'tan devam et."
                else "Seçtiğin kelimelerden ${s.remaining} tanesi kaldı. Tekrardan sonra Benim Çalışmam'dan devam et."
            )
        }
        when (s.status.gate) {
            StudyGate.OPEN -> ActionButton(
                ActionColor.NEW_STUDY, "Yeni Çalışma", rememberVectorPainter(Icons.Filled.PlayArrow),
                { onStart(QuizKind.STUDY) },
            )
            StudyGate.DAILY_REVIEW -> ActionButton(
                ActionColor.REVIEW, "Günlük Hızlı Tekrara Geç", rememberVectorPainter(Icons.Filled.Refresh),
                { onStart(QuizKind.DAILY_REVIEW) },
            )
            StudyGate.MANDATORY_REVIEW -> ActionButton(
                ActionColor.REVIEW, "Zorunlu Tekrara Geç", rememberVectorPainter(Icons.Filled.Refresh),
                { onStart(QuizKind.MANDATORY_REVIEW) },
            )
            StudyGate.MANDATORY_EXAM -> {
                val reqSize = StudyRules.pendingMandatoryExamSize(s.status.progress) ?: YdsExamSize.MINI
                ActionButton(
                    ActionColor.EXAM,
                    "Zorunlu ${reqSize.label} (${reqSize.approxTotal} Soru)",
                    rememberVectorPainter(Icons.Filled.Create),
                    { onStartMandatoryExam(reqSize) },
                )
            }
            StudyGate.ALL_STUDIED -> Unit
        }
        OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Ana Menü") }
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier) {
    AppCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineLarge, color = color, fontWeight = FontWeight.Bold)
            Text(label)
        }
    }
}

/** Liste satırı; dokununca kelimenin tam kartı açılır. */
@Composable
fun WordRow(w: Word, onClick: () -> Unit, openLabel: String? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Kartı aç", onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WordVisual(w, size = 44.dp)
        Spacer(Modifier.padding(6.dp))
        Column(Modifier.weight(1f)) {
            Text(w.word, fontWeight = FontWeight.Bold)
            Text(w.turkish, style = MaterialTheme.typography.bodySmall)
        }
        if (openLabel != null) TextButton(onClick = onClick) { Text(openLabel) }
    }
    HorizontalDivider()
}
