package com.ydskelime.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.ydskelime.app.domain.DashboardMetrics
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.ReminderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** Kelime kartlarındaki örnek cümle çeviri görünümü tercihi. */
enum class TranslationViewMode { INTERLINEAR, NORMAL }

/** Kalıcı uygulama ayarları (DataStore). İlerleme verisi burada değil, Room'dadır. */
class SettingsStore(private val store: DataStore<Preferences>) {
    private val data = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val theme: Flow<ThemeMode> = data
        .map { p -> ThemeMode.entries.firstOrNull { it.name == p[THEME] } ?: ThemeMode.SYSTEM }

    /** Kelime kartlarında cümle çevirisi görünümü (varsayılan: İnterlineer). */
    val translationView: Flow<TranslationViewMode> = data
        .map { p -> TranslationViewMode.entries.firstOrNull { it.name == p[TRANSLATION_VIEW] } ?: TranslationViewMode.INTERLINEAR }
        .distinctUntilChanged()

    /** Bir çalışmadaki kelime sayısı. */
    val studySize: Flow<Int> = data
        .map { p -> p[STUDY_SIZE]?.takeIf { it in Grouping.SIZES } ?: Grouping.DEFAULT_SIZE }.distinctUntilChanged()

    val reminders: Flow<ReminderSettings> = data.map(::reminders).distinctUntilChanged()

    /** "Günün hangi saatinde çalışmak istersin?" sorusu cevaplandı ya da "Daha sonra" dendi. */
    val reminderAsked: Flow<Boolean> = data.map { it[REMINDER_ASKED] ?: false }.distinctUntilChanged()

    /** Ardışık sınavlarda aynı kelimelerin tekrarını önlemek için yakın zamanda sorulan kelime kimlikleri. */
    val recentExamWords: Flow<Set<Int>> = data.map { p ->
        p[RECENT_EXAM_WORDS].orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
    }.distinctUntilChanged()

    /** Ardışık YDS denemelerinde yakın zamanda sorulan banka öğelerinin kimlikleri. */
    val recentYdsItems: Flow<Set<String>> = data.map { p ->
        p[RECENT_YDS_ITEMS].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }.distinctUntilChanged()

    /** Kullanıcının seçtiği hedef sınav kimliği (geri sayım takvimi). */
    val targetExamId: Flow<String> = data.map { p ->
        p[TARGET_EXAM_ID]?.takeIf { it.isNotBlank() } ?: DashboardMetrics.DEFAULT_TARGET_EXAM.id
    }.distinctUntilChanged()

    /** Kullanıcının hedef puanı (60..95). */
    val targetScore: Flow<Int> = data.map { p ->
        p[TARGET_SCORE]?.takeIf { it in DashboardMetrics.TARGET_SCORE_OPTIONS } ?: DashboardMetrics.DEFAULT_TARGET_SCORE
    }.distinctUntilChanged()

    /** Yarım kalan son YDS deneme sınavının JSON taslağı (tamamlanınca temizlenir). */
    val ydsDraftJson: Flow<String?> = data.map { p ->
        p[YDS_DRAFT_JSON]?.takeIf { it.isNotBlank() }
    }.distinctUntilChanged()

    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[THEME] = mode.name }
    }

    suspend fun setTranslationView(mode: TranslationViewMode) {
        store.edit { it[TRANSLATION_VIEW] = mode.name }
    }

    suspend fun setStudySize(size: Int) {
        require(size in Grouping.SIZES)
        store.edit { it[STUDY_SIZE] = size }
    }

    /** Saatleri değiştirir; kullanıcı bir seçim yaptığı için saat sorusu da cevaplanmış sayılır. */
    suspend fun updateReminders(change: (ReminderSettings) -> ReminderSettings) {
        store.edit { p ->
            val r = change(reminders(p))
            p[REMINDER_TIMES] = r.encodeTimes()
            p[REMINDERS_ON] = r.enabled
            p[REMINDER_ASKED] = true
        }
    }

    suspend fun setRecentExamWords(ids: Set<Int>) {
        store.edit { it[RECENT_EXAM_WORDS] = ids.sorted().joinToString(",") }
    }

    suspend fun setRecentYdsItems(ids: Set<String>) {
        store.edit { it[RECENT_YDS_ITEMS] = ids.sorted().joinToString(",") }
    }

    suspend fun setTargetExamId(id: String) {
        store.edit { it[TARGET_EXAM_ID] = id }
    }

    suspend fun setTargetScore(score: Int) {
        if (score in DashboardMetrics.TARGET_SCORE_OPTIONS) {
            store.edit { it[TARGET_SCORE] = score }
        }
    }

    suspend fun setYdsDraftJson(json: String?) {
        store.edit { p ->
            if (json.isNullOrBlank()) p.remove(YDS_DRAFT_JSON) else p[YDS_DRAFT_JSON] = json
        }
    }

    /** "Çalışmaları sıfırla": kelime sayısı 10'a döner, saatler silinir, saat sorusu yeniden sorulur. Tema kalır. */
    suspend fun resetStudySettings() {
        store.edit { p ->
            listOf(
                STUDY_SIZE, REMINDER_TIMES, REMINDERS_ON, REMINDER_ASKED, RECENT_EXAM_WORDS, RECENT_YDS_ITEMS,
                YDS_DRAFT_JSON,
            ).forEach { p.remove(it) }
        }
    }

    private fun reminders(p: Preferences): ReminderSettings {
        val times = ReminderSettings.decodeTimes(p[REMINDER_TIMES])
        return ReminderSettings(times, enabled = p[REMINDERS_ON] == true && times.isNotEmpty())
    }

    companion object {
        private val THEME = stringPreferencesKey("theme")
        private val TRANSLATION_VIEW = stringPreferencesKey("translation_view")
        private val STUDY_SIZE = intPreferencesKey("study_size")
        private val REMINDER_TIMES = stringPreferencesKey("reminder_times")
        private val REMINDERS_ON = booleanPreferencesKey("reminders_on")
        private val REMINDER_ASKED = booleanPreferencesKey("reminder_asked")
        private val RECENT_EXAM_WORDS = stringPreferencesKey("recent_exam_words")
        private val RECENT_YDS_ITEMS = stringPreferencesKey("recent_yds_items")
        private val TARGET_EXAM_ID = stringPreferencesKey("target_exam_id")
        private val TARGET_SCORE = intPreferencesKey("target_score")
        private val YDS_DRAFT_JSON = stringPreferencesKey("yds_draft_json")

        fun create(context: Context) = SettingsStore(
            PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) {
                context.preferencesDataStoreFile("ayarlar")
            }
        )
    }
}
