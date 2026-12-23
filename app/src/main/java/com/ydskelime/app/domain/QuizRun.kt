package com.ydskelime.app.domain

/**
 * Bir quiz oturumunun akışı.
 *
 * @param requeueWrong true ise (zorunlu tekrar) yanlış cevaplanan kelime için yeni bir soru
 *  [requeue] ile üretilip kuyruğun sonuna eklenir; böylece her kelime en az bir kez doğru
 *  bilinmeden oturum bitmez.
 */
class QuizRun(
    initial: List<Question>,
    private val requeueWrong: Boolean = false,
    private val requeue: (wordId: Int) -> Question = { error("requeue tanımlı değil") },
) {
    private val queue = ArrayList(initial)
    private val answers = ArrayList<Answer>()
    var index = 0
        private set

    val total: Int get() = queue.size
    val isFinished: Boolean get() = index >= queue.size
    val current: Question? get() = queue.getOrNull(index)
    val allAnswers: List<Answer> get() = answers

    /** Cevabı kaydeder ve doğru olup olmadığını döner. Bir sonraki soruya geçmek için [next]. */
    fun answer(optionIndex: Int): Boolean {
        val q = checkNotNull(current) { "Quiz bitti" }
        return record(q, optionIndex == q.correctIndex)
    }

    /** Yazma sorusunu kaydeder; 3 ipucu hakkı dolduğunda otomatik yanlış sayılır. */
    fun answerTyped(text: String, hints: Int, hintExhausted: Boolean = false): TypingRules.Outcome {
        val q = checkNotNull(current) { "Quiz bitti" }
        val outcome = TypingRules.evaluate(q.accepted, text, hints, hintExhausted)
        record(q, outcome.learned)
        if (outcome.hintExhausted || (outcome.spelledCorrectly && !outcome.learned)) tooManyHints++
        return outcome
    }

    private fun record(q: Question, ok: Boolean): Boolean {
        answers += Answer(q.wordId, q.type, ok)
        if (!ok && requeueWrong) queue += requeue(q.wordId)
        return ok
    }

    /** Doğru yazılıp ipucu eşiği aşıldığı için öğrenilmedi sayılan cevaplar. */
    var tooManyHints = 0
        private set

    fun next() {
        if (!isFinished) index++
    }

    val correctCount: Int get() = answers.count { it.correct }
    val wrongCount: Int get() = answers.count { !it.correct }

    /** Yanlış yapılan kelimeler (ilk yanlış sırasıyla, tekrarsız). */
    val wrongWordIds: List<Int> get() = answers.filter { !it.correct }.map { it.wordId }.distinct()
}
