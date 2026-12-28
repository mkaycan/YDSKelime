package com.ydskelime.app.domain

/** Çalışma/kilit durumunun saf (Android'siz) temsili. */
data class StudyProgress(
    /** Sıradaki çalışılacak grup. */
    val nextGroup: Int = 0,
    /** Son zorunlu tekrardan beri tamamlanan çalışma sayısı. */
    val studiesSinceReview: Int = 0,
    /** Zorunlu tekrarı bekleyen grupların listesi (en fazla 3). */
    val pendingGroups: List<Int> = emptyList(),
    val completedStudies: Int = 0,
    val groupCount: Int = 0,
    /** Zorunlu tekrarı bekleyen kullanıcı çalışmalarının kelimeleri. */
    val pendingUserWords: List<Int> = emptyList(),
    /** Son tamamlanan zorunlu deneme eşiği (7, 14, 21, 28...). */
    val lastMandatoryExamMilestone: Int = 0,
)

/** Yeni çalışmanın önündeki engel. Öncelik: günlük tekrar → 3 çalışma zorunlu tekrar → 7/14/28 zorunlu deneme. */
enum class StudyGate { DAILY_REVIEW, MANDATORY_REVIEW, MANDATORY_EXAM, ALL_STUDIED, OPEN }

object StudyRules {
    const val STUDIES_BEFORE_REVIEW = 3
    const val DAILY_REVIEW_SIZE = 10
    const val MINI_EXAM_INTERVAL = 7
    const val MEDIUM_EXAM_INTERVAL = 14
    const val FULL_EXAM_INTERVAL = 28

    /**
     * Günlük hızlı tekrar bugün gerekli mi? Tarihler "yyyy-MM-dd" biçimindedir.
     * Çalışılmış kelime yoksa kilit uygulanmaz.
     */
    fun dailyReviewRequired(today: String, lastDone: String?, studiedCount: Int): Boolean =
        studiedCount > 0 && lastDone != today

    /** Günün hızlı tekrarı: çalışılmış kelimelerden rastgele 10 tanesi (daha az varsa hepsi), son sorulanları sona atarak. */
    fun dailyReviewWords(
        studied: List<Int>,
        random: kotlin.random.Random,
        recentlyAsked: Set<Int> = emptySet(),
    ): List<Int> {
        val unique = studied.distinct()
        val (fresh, seen) = unique.partition { it !in recentlyAsked }
        return (fresh.shuffled(random) + seen.shuffled(random)).take(DAILY_REVIEW_SIZE)
    }

    /** Verilen 7'nin katı çalışma eşiğinde hangi zorunlu YDS deneme boyutunun gerektiğini belirler. */
    fun mandatoryExamSizeForMilestone(milestone: Int): YdsExamSize = when {
        milestone > 0 && milestone % FULL_EXAM_INTERVAL == 0 -> YdsExamSize.FULL
        milestone > 0 && milestone % MEDIUM_EXAM_INTERVAL == 0 -> YdsExamSize.MEDIUM
        else -> YdsExamSize.MINI
    }

    /** Bekleyen zorunlu deneme çalışma eşiği (7, 14, 21, 28...); yoksa null. */
    fun pendingMandatoryExamMilestone(p: StudyProgress): Int? {
        val reached = (p.completedStudies / MINI_EXAM_INTERVAL) * MINI_EXAM_INTERVAL
        return if (reached >= MINI_EXAM_INTERVAL && reached > p.lastMandatoryExamMilestone) reached else null
    }

    /** Bekleyen zorunlu deneme boyutu; yoksa null. */
    fun pendingMandatoryExamSize(p: StudyProgress): YdsExamSize? =
        pendingMandatoryExamMilestone(p)?.let(::mandatoryExamSizeForMilestone)

    fun mandatoryExamRequired(p: StudyProgress): Boolean =
        pendingMandatoryExamMilestone(p) != null

    /** Bir sonraki zorunlu denemenin boyutu ve ona kaç çalışma kaldığı. */
    fun nextMandatoryExamInfo(p: StudyProgress): Pair<YdsExamSize, Int> {
        pendingMandatoryExamMilestone(p)?.let { due ->
            return mandatoryExamSizeForMilestone(due) to 0
        }
        val nextMilestone = ((p.completedStudies / MINI_EXAM_INTERVAL) + 1) * MINI_EXAM_INTERVAL
        val remaining = (nextMilestone - p.completedStudies).coerceAtLeast(1)
        return mandatoryExamSizeForMilestone(nextMilestone) to remaining
    }

    fun gate(p: StudyProgress, dailyRequired: Boolean, userStudy: Boolean = false): StudyGate = when {
        dailyRequired -> StudyGate.DAILY_REVIEW
        mandatoryReviewRequired(p) -> StudyGate.MANDATORY_REVIEW
        mandatoryExamRequired(p) -> StudyGate.MANDATORY_EXAM
        !userStudy && allGroupsStudied(p) -> StudyGate.ALL_STUDIED
        else -> StudyGate.OPEN
    }

    /** Kilitliyse kullanıcıya gösterilecek açıklama; açıksa null. */
    fun gateReason(gate: StudyGate, p: StudyProgress): String? = when (gate) {
        StudyGate.DAILY_REVIEW ->
            "Günün ilk çalışmasından önce, daha önce çalıştığın kelimelerden rastgele seçilen en fazla " +
                "$DAILY_REVIEW_SIZE kelimelik hızlı tekrarı bitirmelisin. Diğer bölümler açık."
        StudyGate.MANDATORY_REVIEW, StudyGate.MANDATORY_EXAM, StudyGate.ALL_STUDIED -> lockReason(p)
        StudyGate.OPEN -> null
    }

    fun mandatoryReviewRequired(p: StudyProgress): Boolean =
        p.studiesSinceReview >= STUDIES_BEFORE_REVIEW

    fun allGroupsStudied(p: StudyProgress): Boolean = p.nextGroup >= p.groupCount

    fun canStartNewStudy(p: StudyProgress): Boolean =
        !mandatoryReviewRequired(p) && !mandatoryExamRequired(p) && !allGroupsStudied(p)

    /** Kilitliyse kullanıcıya gösterilecek açıklama; değilse null. */
    fun lockReason(p: StudyProgress): String? = when {
        mandatoryReviewRequired(p) ->
            "Art arda $STUDIES_BEFORE_REVIEW çalışma tamamladın. Yeni çalışmaya geçmeden önce bu " +
                "çalışmaların tüm kelimeleri için zorunlu tekrar quizini bitirmelisin."
        mandatoryExamRequired(p) -> {
            val milestone = pendingMandatoryExamMilestone(p) ?: MINI_EXAM_INTERVAL
            val size = mandatoryExamSizeForMilestone(milestone)
            "$milestone çalışma eşiğine ulaştın. Yeni çalışmaya geçmeden önce zorunlu " +
                "${size.label} (${size.approxTotal} soru) sınavını tamamlamalısın."
        }
        allGroupsStudied(p) -> "Tüm kelimeleri çalıştın. Genel Tekrar ile devam edebilirsin."
        else -> null
    }

    fun onStudyCompleted(p: StudyProgress, group: Int): StudyProgress {
        require(canStartNewStudy(p)) { "Kilitliyken çalışma tamamlanamaz" }
        require(group == p.nextGroup) { "Yalnızca sıradaki grup çalışılabilir" }
        return p.copy(
            nextGroup = group + 1,
            studiesSinceReview = p.studiesSinceReview + 1,
            pendingGroups = p.pendingGroups + group,
            completedStudies = p.completedStudies + 1,
        )
    }

    /** Kullanıcının kendi çalışması da 3 çalışma ve 7/14/28 deneme kuralına sayılır. */
    fun onUserStudyCompleted(p: StudyProgress, wordIds: List<Int>): StudyProgress {
        require(!mandatoryReviewRequired(p) && !mandatoryExamRequired(p)) { "Kilitliyken çalışma tamamlanamaz" }
        return p.copy(
            studiesSinceReview = p.studiesSinceReview + 1,
            pendingUserWords = (p.pendingUserWords + wordIds).distinct(),
            completedStudies = p.completedStudies + 1,
        )
    }

    /** Silinen kullanıcı kelimesini bekleyen tekrardan çıkarır; geriye kelime kalmadıysa kilit kalkar. */
    fun onUserWordDeleted(p: StudyProgress, wordId: Int): StudyProgress {
        val next = p.copy(pendingUserWords = p.pendingUserWords - wordId)
        val nothingLeft = next.pendingGroups.isEmpty() && next.pendingUserWords.isEmpty()
        return if (mandatoryReviewRequired(next) && nothingLeft) onMandatoryReviewCompleted(next) else next
    }

    fun onMandatoryReviewCompleted(p: StudyProgress): StudyProgress =
        p.copy(studiesSinceReview = 0, pendingGroups = emptyList(), pendingUserWords = emptyList())

    /** Çözülen deneme boyutu bekleyen zorunlu eşiği karşılıyorsa (veya daha büyükse) kilidi açar. */
    fun onMandatoryExamCompleted(p: StudyProgress, solvedSize: YdsExamSize): StudyProgress {
        val dueMilestone = pendingMandatoryExamMilestone(p) ?: return p
        val required = mandatoryExamSizeForMilestone(dueMilestone)
        return if (solvedSize.rank >= required.rank) {
            p.copy(lastMandatoryExamMilestone = dueMilestone)
        } else {
            p
        }
    }

    /** Öğrenilmedi kuralı: kelimenin sorularından herhangi biri yanlışsa kelime öğrenilmemiştir. */
    fun notLearned(answers: List<Answer>): Set<Int> =
        answers.filter { !it.correct }.map { it.wordId }.toSet()

    /** Çalışma quizinden sonra Yanlış Cevap Tekrarları listesi: öğrenilmeyenler eklenir. */
    fun reviewListAfterStudy(current: Set<Int>, answers: List<Answer>): Set<Int> =
        current + notLearned(answers)

    /**
     * Tekrar quizlerinden (günlük, zorunlu, listeler, genel tekrar, yazma sınavı) sonra:
     * en az bir kez doğru bilinen kelime listeden çıkar; hiç doğru bilinmeyen yanlış kelime eklenir.
     */
    fun reviewListAfterReview(current: Set<Int>, answers: List<Answer>): Set<Int> {
        val correct = answers.filter { it.correct }.map { it.wordId }.toSet()
        val wrongOnly = answers.filter { !it.correct }.map { it.wordId }.toSet() - correct
        return (current - correct) + wrongOnly
    }

    /** Zorunlu tekrar bitiş koşulu: tüm kelimeler en az bir kez doğru cevaplanmış olmalı. */
    fun mandatoryReviewFinished(wordIds: Collection<Int>, answers: List<Answer>): Boolean {
        val correct = answers.filter { it.correct }.map { it.wordId }.toSet()
        return wordIds.all { it in correct }
    }

    /**
     * Genel tekrar ve yazma sınavı sırası: önce Yanlış Cevap Tekrarları'ndakiler, sonra diğerleri;
     * her iki bölümde de yakın zamanda sorulmamış kelimeler önceliklidir ve kendi içinde karıştırılır.
     */
    fun generalReviewOrder(
        studied: List<Int>,
        reviewList: Set<Int>,
        limit: Int?,
        random: kotlin.random.Random,
        recentlyAsked: Set<Int> = emptySet(),
    ): List<Int> {
        val unique = studied.distinct()
        val (review, rest) = unique.partition { it in reviewList }
        val (reviewFresh, reviewSeen) = review.partition { it !in recentlyAsked }
        val (restFresh, restSeen) = rest.partition { it !in recentlyAsked }
        val all = reviewFresh.shuffled(random) + reviewSeen.shuffled(random) +
            restFresh.shuffled(random) + restSeen.shuffled(random)
        return if (limit == null) all else all.take(limit)
    }

    /**
     * Ardışık sınavlarda aynı kelimelerin tekrarını önlemek için yakın zamanda sorulan kelime kümesini günceller.
     * Tüm aday havuz tüketildiğinde döngüyü yeniler; son sınavın kelimelerini tutarak hemen tekrar etmesini önler.
     */
    fun nextRecentExamWords(
        previous: Set<Int>,
        asked: Collection<Int>,
        pool: Collection<Int>,
    ): Set<Int> {
        val poolSet = pool.toSet()
        if (poolSet.isEmpty()) return emptySet()
        val combined = (previous + asked).intersect(poolSet)
        if (combined.size < poolSet.size) return combined
        val askedSet = asked.toSet().intersect(poolSet)
        return if (askedSet.size >= poolSet.size) emptySet() else askedSet
    }
}
