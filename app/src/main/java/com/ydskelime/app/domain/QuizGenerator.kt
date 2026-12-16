package com.ydskelime.app.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/**
 * Soru üretici. Çeldiriciler tüm kelime havuzundan seçilir:
 *  - doğru cevapla anlamı örtüşen kelimeler (eş anlamlılar) asla çeldirici olmaz,
 *  - benzer ek/sonek, benzer uzunluk, aynı baş harf, aynı kelime sayısı puan kazandırır,
 *  - en makul adaylar arasından rastgele seçilir; şık sırası her seferinde karışır.
 */
class QuizGenerator(private val pool: List<Word>, private val random: Random = Random.Default) {

    private val tr = Locale("tr", "TR")
    private val meaningCache = HashMap<Int, Set<String>>()

    /**
     * Kelime başına her çoktan seçmeli türden bir soru + bir yazma sorusu (yazma ya da dinle-yaz, rastgele).
     * Sorular turlar hâlinde karıştırılır: birden çok kelime varsa aynı kelimenin iki sorusu art arda gelmez.
     */
    fun questionsForStudy(words: List<Word>): List<Question> {
        val unique = words.distinctBy { it.id }
        if (unique.isEmpty()) return emptyList()
        val perWord = unique.map { w ->
            val types = (typesFor(w).filter { !it.isTyped } + QuestionType.TYPED.random(random)).shuffled(random)
            types.map { question(w, it) }
        }
        val maxRounds = perWord.maxOf { it.size }
        val result = ArrayList<Question>(perWord.sumOf { it.size })
        for (round in 0 until maxRounds) {
            val batch = perWord.mapNotNull { it.getOrNull(round) }.shuffled(random).toMutableList()
            if (batch.isEmpty()) continue
            val prevId = result.lastOrNull()?.wordId
            if (prevId != null && batch.first().wordId == prevId) {
                val swap = (1 until batch.size).firstOrNull { batch[it].wordId != prevId }
                if (swap != null) {
                    val tmp = batch[0]
                    batch[0] = batch[swap]
                    batch[swap] = tmp
                } else if (unique.size > 1) {
                    // Tek kalan soru öncekiyle aynı kelimeyse uygun bir ara konuma yerleştir.
                    val q = batch.removeAt(0)
                    val pos = (0 until result.size).firstOrNull { i ->
                        result[i].wordId != q.wordId && (i == 0 || result[i - 1].wordId != q.wordId)
                    }
                    if (pos != null) result.add(pos, q) else result.add(q)
                    continue
                }
            }
            result.addAll(batch)
        }
        return result
    }

    /** Örnek cümlesi olmayan (kullanıcı) kelimelerde boşluk doldurma sorulamaz. */
    fun typesFor(word: Word): List<QuestionType> =
        if (WordKeys.rangeOf(word.exampleEn, word.answerForm) != null) QuestionType.entries
        else QuestionType.entries - QuestionType.FILL_BLANK

    /** İzin verilen türlerden rastgele soru üretir; [excludeType] verilirse başka tür varken onu tekrar seçmez. */
    fun randomQuestion(
        word: Word,
        allowed: Collection<QuestionType> = QuestionType.entries,
        excludeType: QuestionType? = null,
    ): Question {
        val candidates = typesFor(word).filter { it in allowed }
        val preferred = if (excludeType != null) candidates.filter { it != excludeType } else candidates
        return question(word, (preferred.ifEmpty { candidates }).random(random))
    }

    fun question(word: Word, type: QuestionType): Question {
        if (type.isTyped) {
            return Question(
                word.id, type, shortTurkish(word), null, emptyList(), -1,
                accepted = TypingRules.acceptedAnswers(word.word),
            )
        }
        val distractors = pickDistractors(word, type)
        return when (type) {
            QuestionType.EN_TO_TR -> build(word, type, word.word, null,
                shortTurkish(word), distractors.map { shortTurkish(it) })
            QuestionType.TR_TO_EN -> build(word, type, shortTurkish(word), null,
                word.word, distractors.map { it.word })
            QuestionType.FILL_BLANK -> {
                val answer = word.answerForm
                build(word, type, blankSentence(word), word.exampleTr,
                    answer, distractors.map { matchCase(answer, it.word) })
            }
            QuestionType.TYPING, QuestionType.LISTENING -> error("yukarıda ele alındı")
        }
    }

    private fun build(
        word: Word, type: QuestionType, prompt: String, note: String?,
        correct: String, wrong: List<String>,
    ): Question {
        val options = (wrong + correct).shuffled(random)
        return Question(word.id, type, prompt, note, options, options.indexOf(correct))
    }

    private fun pickDistractors(word: Word, type: QuestionType): List<Word> {
        val myMeanings = meanings(word)
        val correctText = optionText(word, type)
        val seen = hashSetOf(correctText.lowercase(tr))
        val candidates = pool.filter { c ->
            c.id != word.id && meanings(c).intersect(myMeanings).isEmpty()
        }
        val ranked = candidates
            .map { it to score(word, it, type) + random.nextDouble() * 1.5 }
            .sortedByDescending { it.second }
            .map { it.first }
        val top = ranked.take(12).shuffled(random)
        val result = ArrayList<Word>(3)
        for (c in top + ranked.drop(12)) {
            val text = optionText(c, type).lowercase(tr)
            if (text.isBlank() || !seen.add(text)) continue
            result += c
            if (result.size == 3) break
        }
        return result
    }

    private fun optionText(w: Word, type: QuestionType) =
        if (type == QuestionType.EN_TO_TR) shortTurkish(w) else w.word

    /** Çeldiricinin makullüğü: kelime türünü ve görünüşü taklit eden benzerlikler. */
    internal fun score(target: Word, c: Word, type: QuestionType): Double {
        val a = target.word.lowercase()
        val b = c.word.lowercase()
        var s = 0.0
        val sharedSuffix = a.reversed().zip(b.reversed()).takeWhile { it.first == it.second }.size
        s += minOf(sharedSuffix, 4) * 1.0          // -tion, -ate, -ly, -ment ...
        if (a.first() == b.first()) s += 1.0
        s -= abs(a.length - b.length) * 0.3
        if ((' ' in a) == (' ' in b)) s += 1.5 else s -= 3.0
        if (target.partOfSpeech.isNotBlank() && target.partOfSpeech == c.partOfSpeech) s += 2.0
        if (type == QuestionType.EN_TO_TR) {
            val ta = shortTurkish(target); val tb = shortTurkish(c)
            s -= abs(ta.length - tb.length) * 0.05
            if (verbLike(ta) == verbLike(tb)) s += 2.0     // fiil ↔ fiil, isim ↔ isim
        }
        return s
    }

    private fun verbLike(t: String) = t.lowercase(tr).split(',', ';', ')').any {
        val x = it.trim(); x.endsWith("mak") || x.endsWith("mek")
    }

    /** Anlam kümesi: numaralar, parantez içi açıklamalar atılır; virgül/; ile bölünür. */
    internal fun meanings(w: Word): Set<String> = meaningCache.getOrPut(w.id) {
        w.turkish.lowercase(tr)
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\d\\)"), ",")
            .split(',', ';', '=')
            .map { it.trim() }
            .filter { it.length > 1 }
            .toSet()
    }

    companion object {
        const val BLANK = "_____"

        fun shortTurkish(w: Word): String =
            w.turkish.replace(Regex("\\s*\\([^)]*\\)"), "")
                .replace(Regex("\\s+"), " ")
                .trim().trim(',', ';', ' ')
                .ifEmpty { w.turkish }

        fun blankSentence(w: Word): String {
            val r = WordKeys.rangeOf(w.exampleEn, w.answerForm) ?: return w.exampleEn
            return w.exampleEn.replaceRange(r, BLANK)
        }

        /** Cümle başındaki büyük harfi çeldiricilere de uygular. */
        fun matchCase(model: String, text: String): String =
            if (model.firstOrNull()?.isUpperCase() == true) text.replaceFirstChar { it.uppercaseChar() } else text
    }
}
