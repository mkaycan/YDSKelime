package com.ydskelime.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.QuestionType
import com.ydskelime.app.domain.QuizGenerator
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.QuizRun
import com.ydskelime.app.domain.StudyRules
import com.ydskelime.app.domain.TypingRules
import com.ydskelime.app.domain.Word
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface SessionUi {
    data object Loading : SessionUi
    data class Empty(val message: String) : SessionUi
    data class Cards(val words: List<Word>, val index: Int) : SessionUi
    data class Quiz(
        val question: com.ydskelime.app.domain.Question,
        val word: Word,
        val number: Int,
        val total: Int,
        val selected: Int? = null,
        val correctSoFar: Int,
        val requeueInfo: String?,
        /** Yazma sorusunun durumu; çoktan seçmelide null. */
        val typing: Typing? = null,
    ) : SessionUi {
        val answered: Boolean get() = selected != null || typing?.outcome != null
    }
    data class Typing(
        val text: String = "",
        val hints: Int = 0,
        val outcome: TypingRules.Outcome? = null,
    )
    /** Oturumdaki yazma sorularının özeti. [tooManyHints]: doğru yazılıp ipucu yüzünden sayılmayanlar. */
    data class TypingSummary(val total: Int, val correct: Int, val tooManyHints: Int)
    data class Result(
        val kind: QuizKind,
        val correct: Int,
        val wrong: Int,
        val wrongWords: List<Word>,
        val status: StudyStatus,
        val typing: TypingSummary?,
        /** Seçili kelimelerle çalışmada sıradaki gruplara kalan kelime sayısı. */
        val remaining: Int = 0,
    ) : SessionUi
}

/**
 * Tek bir çalışma/quiz oturumunu yönetir:
 * STUDY / USER_STUDY: kartlar -> kelime başına 4 soru -> sonuç; diğer türler: doğrudan quiz -> sonuç.
 */
class SessionViewModel(
    private val repo: Repository,
    val kind: QuizKind,
    private val limit: Int? = null,
    private val userStudyId: Long? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow<SessionUi>(SessionUi.Loading)
    val ui: StateFlow<SessionUi> = _ui

    private var words: List<Word> = emptyList()
    private var wordMap: Map<Int, Word> = emptyMap()
    private var group: Int? = null
    private var run: QuizRun? = null
    private lateinit var generator: QuizGenerator
    private val random = Random(System.nanoTime())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        repo.ensureInitialized()
        generator = QuizGenerator(repo.pool(), random)
        when (kind) {
            QuizKind.STUDY -> {
                val next = repo.nextStudyWords()
                if (next == null) {
                    val s = repo.status()
                    return empty(StudyRules.gateReason(s.gate, s.progress) ?: "Çalışma başlatılamadı.")
                }
                group = next.first
                setWords(next.second)
                _ui.value = SessionUi.Cards(words, 0)
            }
            QuizKind.USER_STUDY -> {
                val next = repo.nextUserStudyWords(requireNotNull(userStudyId))
                if (next == null) {
                    val s = repo.status()
                    return empty(StudyRules.gateReason(s.userGate, s.progress) ?: "Çalışma başlatılamadı.")
                }
                if (next.isEmpty()) return empty("Bu çalışma sayfasındaki tüm kelimeleri çalıştın.")
                setWords(next)
                _ui.value = SessionUi.Cards(words, 0)
            }
            QuizKind.DAILY_REVIEW -> startQuiz(
                repo.byIds(StudyRules.dailyReviewWords(repo.studiedWordIds(), random)),
                "Henüz çalışılmış kelime yok.", QuestionType.MULTIPLE_CHOICE,
            )
            QuizKind.MANDATORY_REVIEW -> {
                setWords(repo.mandatoryReviewWords().shuffled(random))
                if (words.isEmpty()) return empty("Zorunlu tekrar gerektiren çalışma yok.")
                run = QuizRun(words.map { generator.randomQuestion(it) }, requeueWrong = true) { id ->
                    generator.randomQuestion(wordMap.getValue(id))
                }
                showQuestion()
            }
            QuizKind.REVIEW_LIST, QuizKind.STUCK_LIST, QuizKind.FAVORITE_LIST -> {
                val lists = repo.reviewListsFlow().first()
                val list = when (kind) {
                    QuizKind.STUCK_LIST -> lists.stuck
                    QuizKind.FAVORITE_LIST -> lists.favorite
                    else -> lists.wrong
                }
                startQuiz(list.shuffled(random), "Bu liste boş.")
            }
            QuizKind.GENERAL_REVIEW, QuizKind.TYPING_EXAM -> {
                val order = StudyRules.generalReviewOrder(
                    repo.studiedWordIds(), repo.reviewListIds(), limit, random,
                )
                startQuiz(
                    repo.byIds(order), "Henüz çalışılmış kelime yok. Önce bir çalışma tamamla.",
                    if (kind == QuizKind.TYPING_EXAM) QuestionType.TYPED else QuestionType.entries,
                )
            }
        }
    }

    private fun startQuiz(
        list: List<Word>, emptyMessage: String, types: Collection<QuestionType> = QuestionType.entries,
    ) {
        setWords(list)
        if (words.isEmpty()) return empty(emptyMessage)
        run = QuizRun(words.map { generator.randomQuestion(it, types) })
        showQuestion()
    }

    private fun empty(msg: String) { _ui.value = SessionUi.Empty(msg) }

    private fun setWords(list: List<Word>) {
        words = list
        wordMap = list.associateBy { it.id }
    }

    // ---- kartlar ----
    fun goToCard(i: Int) {
        val s = _ui.value as? SessionUi.Cards ?: return
        _ui.value = s.copy(index = i.coerceIn(0, s.words.lastIndex))
    }

    fun startStudyQuiz() {
        run = QuizRun(generator.questionsForStudy(words))
        showQuestion()
    }

    // ---- quiz ----
    fun select(option: Int) {
        val s = _ui.value as? SessionUi.Quiz ?: return
        if (s.answered || s.typing != null) return
        val r = run ?: return
        r.answer(option)
        _ui.value = s.copy(selected = option, total = r.total, correctSoFar = r.correctCount)
    }

    fun onType(text: String) = updateTyping { it.copy(text = text) }

    /** Her basışta bir harf daha açılır. */
    fun hint() = updateTyping { t ->
        val max = (_ui.value as SessionUi.Quiz).question.accepted.first().let(TypingRules::letterCount)
        t.copy(hints = minOf(t.hints + 1, max))
    }

    private fun updateTyping(change: (SessionUi.Typing) -> SessionUi.Typing) {
        val s = _ui.value as? SessionUi.Quiz ?: return
        val t = s.typing ?: return
        if (t.outcome == null) _ui.value = s.copy(typing = change(t))
    }

    /** [giveUp]: "Bilmiyorum" — boş cevap olarak kaydedilir. */
    fun submitTyped(giveUp: Boolean = false) {
        val s = _ui.value as? SessionUi.Quiz ?: return
        val t = s.typing ?: return
        val r = run ?: return
        if (t.outcome != null || (!giveUp && t.text.isBlank())) return
        val outcome = r.answerTyped(if (giveUp) "" else t.text, t.hints)
        _ui.value = s.copy(typing = t.copy(outcome = outcome), total = r.total, correctSoFar = r.correctCount)
    }

    fun next() {
        val r = run ?: return
        if ((_ui.value as? SessionUi.Quiz)?.answered != true) return
        r.next()
        if (r.isFinished) finish() else showQuestion()
    }

    private fun showQuestion() {
        val r = run ?: return
        val q = r.current ?: return finish()
        val requeued = if (kind == QuizKind.MANDATORY_REVIEW && r.index >= words.size)
            "Yanlış yapılan kelime tekrar soruluyor" else null
        _ui.value = SessionUi.Quiz(
            q, wordMap.getValue(q.wordId), r.index + 1, r.total, null, r.correctCount, requeued,
            typing = if (q.type.isTyped) SessionUi.Typing() else null,
        )
    }

    private fun finish() {
        val r = run ?: return
        _ui.value = SessionUi.Loading
        viewModelScope.launch {
            if (kind == QuizKind.MANDATORY_REVIEW) {
                check(StudyRules.mandatoryReviewFinished(wordMap.keys, r.allAnswers))
            }
            repo.finishQuiz(
                kind, group, r.allAnswers, r.wrongWordIds, userStudyId,
                studiedIds = words.map { it.id },
            )
            val typed = r.allAnswers.filter { it.type.isTyped }
            _ui.value = SessionUi.Result(
                kind = kind,
                correct = r.correctCount,
                wrong = r.wrongCount,
                wrongWords = r.wrongWordIds.mapNotNull { wordMap[it] },
                status = repo.status(),
                typing = if (typed.isEmpty()) null
                else SessionUi.TypingSummary(typed.size, typed.count { it.correct }, r.tooManyHints),
                remaining = userStudyId?.let { repo.openInUserStudy(it) } ?: 0,
            )
        }
    }
}
