package com.ydskelime.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.AddToMyStudyResult
import com.ydskelime.app.data.Repository
import com.ydskelime.app.domain.YdsAnswer
import com.ydskelime.app.domain.YdsAvailability
import com.ydskelime.app.domain.YdsExamDraft
import com.ydskelime.app.domain.YdsExamGenerator
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.domain.YdsQuestion
import com.ydskelime.app.domain.YdsSection
import com.ydskelime.app.ui.theme.ActionColor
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

data class PreviewSectionItem(
    val section: YdsSection,
    val count: Int,
    val detail: String = "",
)

sealed interface YdsUi {
    data class Loading(val message: String = "YDS deneme sınavı hazırlanıyor…") : YdsUi
    data class Empty(val message: String) : YdsUi
    data class Exhausted(val availability: YdsAvailability) : YdsUi

    /** Sınav başlamadan önce konu ve soru sayısı dağılımını gösteren önizleme ekranı. */
    data class PreviewUi(
        val size: YdsExamSize,
        val totalQuestions: Int,
        val sections: List<PreviewSectionItem>,
        val isReplay: Boolean,
        val usedRecycledItems: Boolean,
    ) : YdsUi

    /** Gerçek sınav deneyimi: soru çözülürken doğru/yanlış veya çözüm gösterilmez. */
    data class QuestionUi(
        val index: Int,
        val total: Int,
        val question: YdsQuestion,
        /** null: henüz karar verilmedi; -1: boş bırakıldı; 0..4: seçilen şık. */
        val selected: Int?,
        val answeredCount: Int,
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
    private val resumeDraft: Boolean = false,
) : ViewModel() {
    private val _ui = MutableStateFlow<YdsUi>(YdsUi.Loading())
    val ui: StateFlow<YdsUi> = _ui
    val myStudyWordIds = repo.myStudyWordIdsFlow()

    suspend fun addWordToMyStudy(wordId: Int): AddToMyStudyResult = repo.addWordToMyStudy(wordId)

    private var activeSize: YdsExamSize = initialSize
    private var activeSourceExamId: Long? = replayExamId
    private var usedRecycledItems: Boolean = false
    private var questions: List<YdsQuestion> = emptyList()
    private var wordLabels: Map<Int, String> = emptyMap()
    private var grammarTitles: Map<String, String> = emptyMap()
    private val answersByIndex = HashMap<Int, YdsAnswer>()
    private var currentIdx = 0

    init {
        when {
            resumeDraft -> startFromDraft()
            replayExamId != null -> startReplay(replayExamId)
            else -> startNewExam(allowRecycle = initialAllowRecycle)
        }
    }

    private fun startFromDraft() {
        _ui.value = YdsUi.Loading("Yarım kalan deneme sınavı yükleniyor…")
        viewModelScope.launch {
            val draft = withContext(Dispatchers.IO) {
                repo.ensureInitialized()
                repo.currentYdsDraft()
            }
            if (draft == null || draft.questions.isEmpty()) {
                startNewExam(allowRecycle = initialAllowRecycle)
                return@launch
            }
            activeSize = draft.size
            activeSourceExamId = draft.sourceExamId
            usedRecycledItems = draft.usedRecycledItems
            questions = draft.questions
            preloadMetadata(questions)
            answersByIndex.clear()
            draft.selectedByIndex.forEach { (idx, sel) ->
                questions.getOrNull(idx)?.let { q -> answersByIndex[idx] = YdsAnswer(q, sel) }
            }
            currentIdx = draft.currentIndex.coerceIn(0, questions.lastIndex)
            emitQuestion(currentIdx)
        }
    }

    private fun persistDraftAsync() {
        if (questions.isEmpty()) return
        val draft = YdsExamDraft(
            size = activeSize,
            currentIndex = currentIdx,
            usedRecycledItems = usedRecycledItems,
            sourceExamId = activeSourceExamId,
            questions = questions,
            selectedByIndex = answersByIndex.mapValues { it.value.selectedIndex },
            updatedAt = System.currentTimeMillis(),
        )
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveYdsDraft(draft)
        }
    }

    private fun buildPreviewSections(qs: List<YdsQuestion>): List<PreviewSectionItem> =
        YdsSection.entries.mapNotNull { sec ->
            val list = qs.filter { it.section == sec }
            if (list.isEmpty()) return@mapNotNull null
            val detail = when (sec) {
                YdsSection.CLOZE_TEST -> {
                    val groups = list.map { it.bankGroupId }.distinct().size
                    val perPassage = if (groups > 0) list.size / groups else list.size
                    "$groups paragraf × $perPassage boşluk"
                }
                YdsSection.PASSAGE -> {
                    val groups = list.map { it.bankGroupId }.distinct().size
                    "$groups okuma paragrafı"
                }
                else -> ""
            }
            PreviewSectionItem(sec, list.size, detail)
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
            val sections = withContext(Dispatchers.Default) { buildPreviewSections(questions) }
            _ui.value = YdsUi.PreviewUi(
                size = activeSize,
                totalQuestions = questions.size,
                sections = sections,
                isReplay = true,
                usedRecycledItems = true,
            )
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
            val sections = withContext(Dispatchers.Default) { buildPreviewSections(questions) }
            _ui.value = YdsUi.PreviewUi(
                size = activeSize,
                totalQuestions = questions.size,
                sections = sections,
                isReplay = false,
                usedRecycledItems = generated.usedRecycledItems,
            )
        }
    }

    /** Önizleme ekranından gerçek sınava geçiş. */
    fun beginExam() {
        if (questions.isEmpty()) return
        currentIdx = 0
        emitQuestion(0)
        persistDraftAsync()
    }

    private fun answeredOptionCount(): Int =
        answersByIndex.values.count { !it.isBlank }

    private fun emitQuestion(index: Int) {
        _ui.value = YdsUi.QuestionUi(
            index = index,
            total = questions.size,
            question = questions[index],
            selected = answersByIndex[index]?.selectedIndex,
            answeredCount = answeredOptionCount(),
        )
    }

    /** Şık seçer veya mevcut seçimi değiştirir; doğru/yanlış açıklaması sınav bitene dek gizli kalır. */
    fun choose(optionIndex: Int) {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        answersByIndex[cur.index] = YdsAnswer(cur.question, optionIndex)
        emitQuestion(cur.index)
        persistDraftAsync()
    }

    /** Mevcut soruyu boş bırakır (önceden işaretlenmişse temizler). */
    fun skipBlank() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        answersByIndex[cur.index] = YdsAnswer(cur.question, YdsAnswer.BLANK_OPTION)
        emitQuestion(cur.index)
        persistDraftAsync()
    }

    fun previous() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        if (cur.index <= 0) return
        currentIdx = cur.index - 1
        emitQuestion(currentIdx)
        persistDraftAsync()
    }

    fun next() {
        val cur = _ui.value as? YdsUi.QuestionUi ?: return
        val nextIdx = currentIdx + 1
        if (nextIdx < questions.size) {
            currentIdx = nextIdx
            emitQuestion(currentIdx)
            persistDraftAsync()
        } else {
            finishExam()
        }
    }

    fun finishExam() {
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
        _ui.value = YdsUi.Loading("Deneme sınavı değerlendiriliyor ve kaydediliyor…")
        viewModelScope.launch {
            val savedId = repo.saveYdsExam(
                size = activeSize,
                answers = snapshot,
                sourceExamId = activeSourceExamId,
            )
            repo.saveYdsDraft(null)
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
            text = { Text("İlerlemen taslak olarak saklandı; Sınavlar ekranındaki 'Kaldığın Yerden Devam Et' kartından devam edebilirsin.") },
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
                is YdsUi.PreviewUi -> YdsExamPreviewView(
                    preview = s,
                    onStart = vm::beginExam,
                    onCancel = onDone,
                )
                is YdsUi.QuestionUi -> YdsQuestionView(
                    state = s,
                    onChoose = vm::choose,
                    onSkipBlank = vm::skipBlank,
                    onPrevious = vm::previous,
                    onNext = vm::next,
                    onFinish = vm::finishExam,
                )
                is YdsUi.ResultUi -> {
                    val myStudyWordIds by vm.myStudyWordIds.collectAsState(emptySet(), Dispatchers.Main.immediate)
                    val scope = rememberCoroutineScope()
                    var studyNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
                    YdsResultView(
                        result = s,
                        myStudyWordIds = myStudyWordIds,
                        studyNotice = studyNotice,
                        onReviewExam = { onReviewExam(s.examId) },
                        onRestart = { vm.startNewExam(allowRecycle = false) },
                        onDone = onDone,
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

/** Deneme sınavı başlamadan hemen önce gösterilen Konu ve Soru Dağılımı Önizleme ekranı. */
@Composable
private fun YdsExamPreviewView(
    preview: YdsUi.PreviewUi,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Sınav Önizleme",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "${preview.size.label} • ${preview.totalQuestions} Soru",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                val sourceInfo = when {
                    preview.isReplay -> "Kayıtlı deneme sınavı (şıklar yeniden karıştırıldı)"
                    preview.usedRecycledItems -> "En eski ve en az çözülen sorulardan dengeli karma"
                    else -> "Daha önce çözmediğin bağımsız 5 şıklı YDS soruları"
                }
                Text(
                    sourceInfo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        AppCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Konu ve Soru Dağılımı",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                preview.sections.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.section.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (item.detail.isNotBlank()) {
                                Text(
                                    item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                "${item.count} soru",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "Gerçek sınav düzeni: Soruları çözerken doğru/yanlış veya çözüm gösterilmez; şıkları özgürce değiştirebilir, " +
                    "önceki sorulara dönebilirsin. \"Sınavı Bitir\" dediğinde tüm soruların tam çevirisi, püf noktaları ve " +
                    "kelime/gramer kart bağlantıları toplu olarak açılır.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(14.dp),
            )
        }

        ActionButton(
            color = ActionColor.EXAM,
            text = "Sınavı Başlat",
            icon = rememberVectorPainter(Icons.Filled.PlayArrow),
            onClick = onStart,
        )
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("Vazgeç")
        }
    }
}

/** Gerçek sınav modu: yalnızca nötr seçim vurgusu, sınav bitene dek doğru/yanlış ve çözüm gizlidir. */
@Composable
private fun YdsQuestionView(
    state: YdsUi.QuestionUi,
    onChoose: (Int) -> Unit,
    onSkipBlank: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
) {
    val q = state.question
    val isLast = state.index + 1 >= state.total
    val isBlankMarked = state.selected == YdsAnswer.BLANK_OPTION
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
            Column {
                Text(
                    "Soru ${state.index + 1} / ${state.total}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "İşaretli: ${state.answeredCount} / ${state.total}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
            val isSelected = state.selected == idx
            val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            OutlinedButton(
                onClick = { onChoose(idx) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bg,
                    contentColor = fg,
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
                    if (isSelected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Seçili",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onSkipBlank) {
                Text(if (isBlankMarked) "Boş Bırakıldı" else "Boş Bırak")
            }
            if (!isLast) {
                TextButton(onClick = onFinish) {
                    Text("Sınavı Bitir")
                }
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
                onClick = if (isLast) onFinish else onNext,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isLast) "Sınavı Bitir" else "Sonraki Soru")
            }
        }
    }
}

private enum class ResultFilter(val label: String) {
    ALL("Tümü"),
    WRONG("Yanlışlar"),
    BLANK("Boşlar"),
    CORRECT("Doğrular"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YdsResultView(
    result: YdsUi.ResultUi,
    myStudyWordIds: Set<Int> = emptySet(),
    studyNotice: Pair<String, Boolean>? = null,
    onReviewExam: () -> Unit,
    onRestart: () -> Unit,
    onDone: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onOpenGrammar: (String?) -> Unit,
    onAddToStudyList: ((Int) -> Unit)? = null,
) {
    val total = result.answers.size
    var filter by rememberSaveable { mutableStateOf(ResultFilter.ALL) }
    val filtered = remember(result, filter) {
        result.answers.withIndex().filter { (_, ans) ->
            when (filter) {
                ResultFilter.ALL -> true
                ResultFilter.WRONG -> ans.isWrong
                ResultFilter.BLANK -> ans.isBlank
                ResultFilter.CORRECT -> ans.correct
            }
        }
    }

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

        item(key = "result_actions_top") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onReviewExam,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Tüm Soruları İncele")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRestart,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Yeni Deneme")
                    }
                    OutlinedButton(
                        onClick = onDone,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Sınavlara Dön")
                    }
                }
            }
        }

        item(key = "solutions_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Toplu Çözüm İncelemesi ($total soru)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ResultFilter.entries.forEach { f ->
                        val count = when (f) {
                            ResultFilter.ALL -> total
                            ResultFilter.WRONG -> result.wrong
                            ResultFilter.BLANK -> result.blank
                            ResultFilter.CORRECT -> result.correct
                        }
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text("${f.label} ($count)") },
                        )
                    }
                }
            }
        }

        studyNotice?.let { (msg, isErr) ->
            item(key = "result_study_notice") {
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

        itemsIndexed(filtered, key = { _, iv -> "res_${iv.index}_${iv.value.question.id}" }) { _, iv ->
            val qIdx = iv.index
            val ans = iv.value
            val q = ans.question
            val correctLetter = YdsExamGenerator.OPTION_LETTERS[q.correctIndex]
            val badgeBg = when {
                ans.correct -> MaterialTheme.colorScheme.secondaryContainer
                ans.isBlank -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.errorContainer
            }
            val badgeFg = when {
                ans.correct -> MaterialTheme.colorScheme.onSecondaryContainer
                ans.isBlank -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onErrorContainer
            }
            val badgeText = when {
                ans.correct -> "Doğru"
                ans.isBlank -> "Boş"
                else -> "Yanlış"
            }

            AppCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Soru ${qIdx + 1} • ${q.section.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(color = badgeBg, contentColor = badgeFg, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(q.prompt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (ans.isBlank) {
                        Text(
                            "Senin cevabın: Boş bırakıldı",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    } else if (!ans.correct) {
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
                        myStudyWordIds = myStudyWordIds,
                        onOpenCard = onOpenCard,
                        onOpenGrammar = onOpenGrammar,
                        onAddToStudyList = onAddToStudyList,
                    )
                }
            }
        }
    }
}
