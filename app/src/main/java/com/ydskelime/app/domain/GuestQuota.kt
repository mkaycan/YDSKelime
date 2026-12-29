package com.ydskelime.app.domain

/**
 * Zorunlu giriş kapısı oturum durumları (Android APK ve Web PWA ile birebir aynı).
 */
enum class SessionMode {
    /** Geçerli oturum veya misafir seçimi yok — yalnızca Giriş Ekranı açılır. */
    UNAUTHENTICATED,

    /** Kısıtlı misafir oturumu — 5 kategori kotası ve kilitli Ayarlar uygulanır. */
    GUEST,

    /** Kayıtlı kullanıcı (Google veya E-posta/Şifre) — tüm özellikler açık ve bulutla eşitlenir. */
    AUTHENTICATED,
}

/**
 * Misafir kullanıcı için sabit deneme kotaları.
 */
enum class GuestQuotaCategory(val limit: Int, val label: String) {
    WORD_STUDY(3, "Kelime Çalışması"),
    GRAMMAR_STUDY(3, "Gramer Çalışması"),
    MINI_EXAM(1, "20 Soruluk Mini Deneme"),
    SENTENCE_COMPLETION(1, "Cümle Tamamlama Sınavı"),
    WRITING_LISTENING(1, "Yazma ve Dinleme Sınavı"),
}

/**
 * Kalıcı misafir kullanım sayaçları. Uygulama kapatılıp açılsa dahi sıfırlanmaz.
 */
data class GuestQuotaState(
    val wordStudiesUsed: Int = 0,
    val grammarStudiesUsed: Int = 0,
    val miniExamsUsed: Int = 0,
    val sentenceCompletionsUsed: Int = 0,
    val writingListeningUsed: Int = 0,
) {
    fun used(category: GuestQuotaCategory): Int = when (category) {
        GuestQuotaCategory.WORD_STUDY -> wordStudiesUsed
        GuestQuotaCategory.GRAMMAR_STUDY -> grammarStudiesUsed
        GuestQuotaCategory.MINI_EXAM -> miniExamsUsed
        GuestQuotaCategory.SENTENCE_COMPLETION -> sentenceCompletionsUsed
        GuestQuotaCategory.WRITING_LISTENING -> writingListeningUsed
    }.coerceAtLeast(0)

    fun remaining(category: GuestQuotaCategory): Int =
        (category.limit - used(category)).coerceAtLeast(0)

    fun canUse(category: GuestQuotaCategory): Boolean =
        used(category) < category.limit

    fun isExhausted(category: GuestQuotaCategory): Boolean = !canUse(category)

    fun canTakeYdsExam(size: YdsExamSize): Boolean =
        size == YdsExamSize.MINI && canUse(GuestQuotaCategory.MINI_EXAM)

    fun remainingBadge(category: GuestQuotaCategory): String =
        "Kalan hak: ${remaining(category)}/${category.limit}"

    fun increment(category: GuestQuotaCategory): GuestQuotaState = when (category) {
        GuestQuotaCategory.WORD_STUDY -> copy(wordStudiesUsed = (wordStudiesUsed + 1).coerceAtMost(category.limit))
        GuestQuotaCategory.GRAMMAR_STUDY -> copy(grammarStudiesUsed = (grammarStudiesUsed + 1).coerceAtMost(category.limit))
        GuestQuotaCategory.MINI_EXAM -> copy(miniExamsUsed = (miniExamsUsed + 1).coerceAtMost(category.limit))
        GuestQuotaCategory.SENTENCE_COMPLETION -> copy(sentenceCompletionsUsed = (sentenceCompletionsUsed + 1).coerceAtMost(category.limit))
        GuestQuotaCategory.WRITING_LISTENING -> copy(writingListeningUsed = (writingListeningUsed + 1).coerceAtMost(category.limit))
    }

    companion object {
        const val LIMIT_REACHED_MESSAGE =
            "Misafir deneme hakkınız doldu. Çalışmalarınıza devam etmek ve ilerlemenizi kaydetmek için lütfen ücretsiz giriş yapın / kayıt olun."
        const val REGISTERED_ONLY_MESSAGE =
            "Bu özellik kayıtlı kullanıcılar içindir."
        const val GUEST_SETTINGS_BANNER =
            "Misafir modunda yalnızca Kelime Bul kullanılabilir. Tüm ayarlar için giriş yapın."
        const val GUEST_EXAM_SIZE_LOCKED_MESSAGE =
            "Misafir modunda yalnızca 1 adet 20 soruluk Mini Deneme çözülebilir. 40 ve 80 soruluk denemeler kayıtlı kullanıcılar içindir."
    }
}
