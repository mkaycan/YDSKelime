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
    private val meaningCache = HashMap<Int, Set<String>>(pool.size)
    private val metaCache = HashMap<Int, WordMeta>(pool.size)

    private class WordMeta(
        val lowerWord: String,
        val hasSpace: Boolean,
        val shortTr: String,
        val shortTrLower: String,
        val verbLike: Boolean,
        val synonymKeys: Set<String>,
    )

    private fun meta(w: Word): WordMeta = metaCache.getOrPut(w.id) {
        val lw = w.word.lowercase()
        val st = shortTurkish(w)
        val stl = st.lowercase(tr)
        val syns = if (w.synonyms.isBlank()) emptySet()
        else w.synonymList.mapTo(HashSet()) { it.lowercase(Locale.US) }
        WordMeta(lw, ' ' in lw, st, stl, verbLikeLower(stl), syns)
    }

    private fun isKnownSynonym(mt: WordMeta, mc: WordMeta): Boolean =
        (mt.synonymKeys.isNotEmpty() && mc.lowerWord in mt.synonymKeys) ||
            (mc.synonymKeys.isNotEmpty() && mt.lowerWord in mc.synonymKeys)

    /**
     * Çalışma sonrası quiz: toplam [STUDY_QUIZ_SIZE] (30) sorudan oluşur ve yalnızca 3 soru türünü
     * (TR→EN, EN→TR, Yazdırma) dengeli (10 + 10 + 10) dağıtır. Cümle tamamlama (FILL_BLANK) içermez.
     * Çalışılan kelime sayısı 30'un altındaysa mevcut kelimelerden farklı soru türleriyle 30 soruya tamamlar.
     * Birden çok kelime varsa aynı kelimenin iki sorusu art arda gelmez.
     */
    fun questionsForStudy(words: List<Word>): List<Question> {
        val unique = words.distinctBy { it.id }
        if (unique.isEmpty()) return emptyList()

        val base = unique.shuffled(random)
        val studyTypes = QuestionType.STUDY_TYPES
        val baseQuota = STUDY_QUIZ_SIZE / studyTypes.size
        val extraQuota = STUDY_QUIZ_SIZE % studyTypes.size
        val quotas = LinkedHashMap<QuestionType, Int>(studyTypes.size)
        studyTypes.forEachIndexed { idx, t -> quotas[t] = baseQuota + if (idx < extraQuota) 1 else 0 }

        val usedByWord = HashMap<Int, MutableSet<QuestionType>>(base.size)
        val rounds = ArrayList<MutableList<Question>>()
        for (slot in 0 until STUDY_QUIZ_SIZE) {
            val w = base[slot % base.size]
            val roundIdx = slot / base.size
            while (rounds.size <= roundIdx) rounds.add(ArrayList())
            val used = usedByWord.getOrPut(w.id) { HashSet() }
            val available = quotas.entries.filter { it.value > 0 }.map { it.key }
            val unused = available.filter { it !in used }
            val poolTypes = unused.ifEmpty { available }
            val maxQuota = poolTypes.maxOf { quotas.getValue(it) }
            val chosen = poolTypes.filter { quotas.getValue(it) == maxQuota }.random(random)
            quotas[chosen] = quotas.getValue(chosen) - 1
            used += chosen
            rounds[roundIdx].add(question(w, chosen))
        }

        val result = ArrayList<Question>(STUDY_QUIZ_SIZE)
        for (round in rounds) {
            val batch = round.shuffled(random).toMutableList()
            if (batch.isEmpty()) continue
            val prevId = result.lastOrNull()?.wordId
            if (prevId != null && batch.first().wordId == prevId) {
                val swap = (1 until batch.size).firstOrNull { batch[it].wordId != prevId }
                if (swap != null) {
                    val tmp = batch[0]
                    batch[0] = batch[swap]
                    batch[swap] = tmp
                } else if (base.size > 1) {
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

    /** Sınavlar bölümündeki Cümle Tamamlama sınavı için yalnızca boşluk doldurma soruları üretir. */
    fun questionsForSentenceCompletion(words: List<Word>): List<Question> =
        words.distinctBy { it.id }
            .filter { WordKeys.rangeOf(it.exampleEn, it.answerForm) != null }
            .map { question(it, QuestionType.FILL_BLANK) }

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

    internal fun pickDistractors(
        word: Word,
        type: QuestionType,
        count: Int = 3,
        candidates: List<Word> = pool,
    ): List<Word> {
        val myMeanings = meanings(word)
        val correctLower = optionTextLower(word, type)
        val seen = HashSet<String>(count * 2 + 2).apply { add(correctLower) }
        val mt = meta(word)
        val topK = maxOf(TOP_K, count * 4)

        // Tüm aday havuzunu sıralayıp ara listeler üretmek yerine tek geçişte en iyi topK adayı tut.
        val topWords = arrayOfNulls<Word>(topK)
        val topScores = DoubleArray(topK) { Double.NEGATIVE_INFINITY }
        var topSize = 0
        var minIdx = 0
        var minScore = Double.NEGATIVE_INFINITY

        for (i in candidates.indices) {
            val c = candidates[i]
            if (c.id == word.id) continue
            if (!hasNoOverlap(myMeanings, meanings(c))) continue
            if (isKnownSynonym(mt, meta(c))) continue
            val sc = scoreFast(word, mt, c, type) + random.nextDouble() * 1.5
            if (topSize < topK) {
                topWords[topSize] = c
                topScores[topSize] = sc
                topSize++
                if (topSize == topK) {
                    minIdx = 0
                    minScore = topScores[0]
                    for (j in 1 until topK) if (topScores[j] < minScore) {
                        minScore = topScores[j]; minIdx = j
                    }
                }
            } else if (sc > minScore) {
                topWords[minIdx] = c
                topScores[minIdx] = sc
                minIdx = 0
                minScore = topScores[0]
                for (j in 1 until topK) if (topScores[j] < minScore) {
                    minScore = topScores[j]; minIdx = j
                }
            }
        }

        // İlk topK adayı kendi içinde karıştır (Fisher-Yates)
        for (i in topSize - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = topWords[i]; topWords[i] = topWords[j]; topWords[j] = tmp
        }

        val result = ArrayList<Word>(count)
        for (i in 0 until topSize) {
            val c = topWords[i] ?: continue
            val text = optionTextLower(c, type)
            if (text.isBlank() || !seen.add(text)) continue
            result += c
            if (result.size == count) return result
        }
        // Çok nadir çakışma veya dar alt küme durumunda tüm havuzdan tamamla
        val fallback = if (candidates === pool) candidates else pool
        for (i in fallback.indices) {
            val c = fallback[i]
            if (c.id == word.id || !hasNoOverlap(myMeanings, meanings(c)) || isKnownSynonym(mt, meta(c))) continue
            val text = optionTextLower(c, type)
            if (text.isBlank() || !seen.add(text)) continue
            result += c
            if (result.size == count) break
        }
        return result
    }

    private fun hasNoOverlap(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return true
        val (small, large) = if (a.size <= b.size) a to b else b to a
        for (item in small) if (item in large) return false
        return true
    }

    private fun optionTextLower(w: Word, type: QuestionType) =
        if (type == QuestionType.EN_TO_TR) meta(w).shortTrLower else w.word.lowercase(tr)

    /** Çeldiricinin makullüğü: kelime türünü ve görünüşü taklit eden benzerlikler. */
    internal fun score(target: Word, c: Word, type: QuestionType): Double =
        scoreFast(target, meta(target), c, type)

    private fun scoreFast(target: Word, mt: WordMeta, c: Word, type: QuestionType): Double {
        val mc = meta(c)
        val a = mt.lowerWord
        val b = mc.lowerWord
        var s = 0.0
        val sharedSuffix = sharedSuffixLength(a, b, 4)
        s += sharedSuffix * 1.0          // -tion, -ate, -ly, -ment ...
        if (a.isNotEmpty() && b.isNotEmpty() && a[0] == b[0]) s += 1.0
        s -= abs(a.length - b.length) * 0.3
        if (mt.hasSpace == mc.hasSpace) s += 1.5 else s -= 3.0
        if (target.partOfSpeech.isNotBlank() && target.partOfSpeech == c.partOfSpeech) s += 2.0
        if (type == QuestionType.EN_TO_TR) {
            s -= abs(mt.shortTr.length - mc.shortTr.length) * 0.05
            if (mt.verbLike == mc.verbLike) s += 2.0     // fiil ↔ fiil, isim ↔ isim
        }
        return s
    }

    private fun sharedSuffixLength(a: String, b: String, max: Int): Int {
        var i = a.length - 1
        var j = b.length - 1
        var n = 0
        while (i >= 0 && j >= 0 && n < max && a[i] == b[j]) {
            i--; j--; n++
        }
        return n
    }

    private fun verbLikeLower(lower: String): Boolean {
        var start = 0
        val len = lower.length
        while (start <= len) {
            var end = start
            while (end < len && lower[end] != ',' && lower[end] != ';' && lower[end] != ')') end++
            var r = end - 1
            while (r >= start && lower[r].isWhitespace()) r--
            val partLen = r - start + 1
            if (partLen >= 3 &&
                lower[r] == 'k' &&
                (lower[r - 1] == 'a' || lower[r - 1] == 'e') &&
                lower[r - 2] == 'm'
            ) return true
            start = end + 1
        }
        return false
    }

    /** Anlam kümesi: numaralar, parantez içi açıklamalar atılır; virgül/; ile bölünür (Regex'siz tek geçiş). */
    internal fun meanings(w: Word): Set<String> = meaningCache.getOrPut(w.id) {
        val lower = w.turkish.lowercase(tr)
        val out = HashSet<String>(4)
        val sb = StringBuilder(lower.length)
        var depth = 0
        var i = 0
        val n = lower.length
        while (i < n) {
            val ch = lower[i]
            when {
                ch == '(' -> {
                    depth++
                    sb.append(' ')
                }
                ch == ')' && depth > 0 -> depth--
                depth > 0 -> Unit
                ch.isDigit() && i + 1 < n && lower[i + 1] == ')' -> {
                    flushMeaning(sb, out)
                    i++
                }
                ch == ',' || ch == ';' || ch == '=' -> flushMeaning(sb, out)
                else -> sb.append(ch)
            }
            i++
        }
        flushMeaning(sb, out)
        out
    }

    private fun flushMeaning(sb: StringBuilder, out: MutableSet<String>) {
        var s = 0
        var e = sb.length - 1
        while (s <= e && sb[s].isWhitespace()) s++
        while (e >= s && sb[e].isWhitespace()) e--
        if (e - s + 1 > 1) out += sb.substring(s, e + 1)
        sb.setLength(0)
    }

    companion object {
        const val BLANK = "_____"
        const val STUDY_QUIZ_SIZE = 30
        private const val TOP_K = 12
        private val PAREN_SPACED_REGEX = Regex("\\s*\\([^)]*\\)")
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun shortTurkish(w: Word): String {
            val raw = w.turkish
            val stripped = if ('(' in raw) raw.replace(PAREN_SPACED_REGEX, "") else raw
            val collapsed = if ("  " in stripped || '\t' in stripped || '\n' in stripped) {
                stripped.replace(WHITESPACE_REGEX, " ")
            } else stripped
            return collapsed.trim().trim(',', ';', ' ').ifEmpty { raw }
        }

        fun blankSentence(w: Word): String {
            val r = WordKeys.rangeOf(w.exampleEn, w.answerForm) ?: return w.exampleEn
            return w.exampleEn.replaceRange(r, BLANK)
        }

        /** Cümle başındaki büyük harfi çeldiricilere de uygular. */
        fun matchCase(model: String, text: String): String =
            if (model.firstOrNull()?.isUpperCase() == true) text.replaceFirstChar { it.uppercaseChar() } else text
    }
}
