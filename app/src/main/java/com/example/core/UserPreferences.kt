package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "vijeta_ui_prefs")

enum class ThemeMode(val id: String, val labelHi: String) {
    SYSTEM("SYSTEM", "सिस्टम"),
    LIGHT("LIGHT", "लाइट"),
    DARK("DARK", "डार्क")
}

class UserPreferences(private val context: Context) {

    private val readerFontSizeKey = floatPreferencesKey("reader_font_size_sp")
    private val lastSyncSecondsKey = longPreferencesKey("published_last_synced_sec")
    private val lastSyncNanosKey = intPreferencesKey("published_last_synced_ns")
    private val isDarkThemeKey = booleanPreferencesKey("is_dark_theme")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val targetExamProfileKey = stringPreferencesKey("target_exam_profile")
    private val selectedExamsCsvKey = stringPreferencesKey("selected_exams_csv")
    private val dailyQuestionGoalKey = intPreferencesKey("daily_question_goal")
    private val positiveMarksKey = doublePreferencesKey("positive_marks_per_q")
    private val negativeMarksKey = doublePreferencesKey("negative_marks_per_q")
    private val onboardingCompletedKey = booleanPreferencesKey("onboarding_completed")
    private val remindersEnabledKey = booleanPreferencesKey("reminders_enabled")
    private val deviceSessionIdKey = stringPreferencesKey("device_session_id")
    private val completedQuizzesCountKey = intPreferencesKey("completed_quizzes_count")
    private val quizzesSinceInterstitialKey = intPreferencesKey("quizzes_since_interstitial")
    private val lastInterstitialEpochKey = longPreferencesKey("last_interstitial_epoch")

    val readerFontSizeSp: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17f).coerceIn(13f, 26f)
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val savedMode = prefs[themeModeKey]
        if (savedMode != null) {
            ThemeMode.entries.find { it.id == savedMode } ?: ThemeMode.SYSTEM
        } else {
            when (prefs[isDarkThemeKey]) {
                true -> ThemeMode.DARK
                false -> ThemeMode.LIGHT
                null -> ThemeMode.SYSTEM
            }
        }
    }

    val targetExamProfile: Flow<TargetExamProfile> = context.dataStore.data.map { prefs ->
        val id = prefs[targetExamProfileKey] ?: TargetExamProfile.BALANCED_RAS_RSSB.id
        TargetExamProfile.entries.find { it.id == id } ?: TargetExamProfile.BALANCED_RAS_RSSB
    }

    val selectedExams: Flow<List<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[selectedExamsCsvKey].orEmpty()
        if (raw.isBlank()) listOf("ras", "cet")
        else raw.split(',').map { it.trim() }.filter { it.isNotBlank() }
    }

    val dailyQuestionGoal: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[dailyQuestionGoalKey] ?: 25).coerceIn(10, 200)
    }

    val positiveMarksPerQuestion: Flow<Double> = context.dataStore.data.map { prefs ->
        (prefs[positiveMarksKey] ?: 2.0).coerceIn(0.5, 10.0)
    }

    val negativeMarksPerQuestion: Flow<Double> = context.dataStore.data.map { prefs ->
        (prefs[negativeMarksKey] ?: (2.0 / 3.0)).coerceIn(0.0, 5.0)
    }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[onboardingCompletedKey] ?: false
    }

    val remindersEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[remindersEnabledKey] ?: false
    }

    val completedQuizzesCount: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[completedQuizzesCountKey] ?: 0
    }

    val quizzesSinceInterstitial: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[quizzesSinceInterstitialKey] ?: 0
    }

    val lastInterstitialEpochMs: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[lastInterstitialEpochKey] ?: 0L
    }

    val lastSyncedUpdatedAt: Flow<Timestamp?> = context.dataStore.data.map { prefs ->
        val sec = prefs[lastSyncSecondsKey] ?: return@map null
        val ns = prefs[lastSyncNanosKey] ?: 0
        Timestamp(sec, ns)
    }

    suspend fun getLastSyncedUpdatedAt(): Timestamp? = lastSyncedUpdatedAt.first()

    suspend fun setLastSyncedUpdatedAt(timestamp: Timestamp) {
        context.dataStore.edit { prefs ->
            prefs[lastSyncSecondsKey] = timestamp.seconds
            prefs[lastSyncNanosKey] = timestamp.nanoseconds
        }
    }

    suspend fun resetLastSyncedUpdatedAt() {
        context.dataStore.edit { prefs ->
            prefs.remove(lastSyncSecondsKey)
            prefs.remove(lastSyncNanosKey)
        }
    }

    suspend fun setReaderFontSizeSp(sizeSp: Float) {
        context.dataStore.edit { prefs ->
            prefs[readerFontSizeKey] = sizeSp.coerceIn(13f, 26f)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeModeKey] = mode.id
            prefs.remove(isDarkThemeKey)
        }
    }

    suspend fun setTargetExamProfile(profile: TargetExamProfile) {
        context.dataStore.edit { prefs ->
            prefs[targetExamProfileKey] = profile.id
        }
    }

    suspend fun setSelectedExams(examIds: List<String>) {
        val cleaned = examIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        context.dataStore.edit { prefs ->
            prefs[selectedExamsCsvKey] = if (cleaned.isEmpty()) "ras" else cleaned.joinToString(",")
        }
    }

    suspend fun setDailyQuestionGoal(goal: Int) {
        context.dataStore.edit { prefs ->
            prefs[dailyQuestionGoalKey] = goal.coerceIn(10, 200)
        }
    }

    suspend fun setMarkingScheme(positiveMarks: Double, negativeMarks: Double) {
        context.dataStore.edit { prefs ->
            prefs[positiveMarksKey] = positiveMarks.coerceIn(0.5, 10.0)
            prefs[negativeMarksKey] = negativeMarks.coerceIn(0.0, positiveMarks.coerceIn(0.5, 10.0))
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[onboardingCompletedKey] = completed
        }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[remindersEnabledKey] = enabled
        }
    }

    suspend fun getOrCreateDeviceSessionId(): String {
        val existing = context.dataStore.data.map { it[deviceSessionIdKey] }.first()
        if (!existing.isNullOrBlank()) return existing
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.dataStore.edit { prefs ->
            prefs[deviceSessionIdKey] = created
        }
        return created
    }

    suspend fun recordCompletedQuizForAdCap() {
        context.dataStore.edit { prefs ->
            prefs[completedQuizzesCountKey] = (prefs[completedQuizzesCountKey] ?: 0) + 1
            prefs[quizzesSinceInterstitialKey] = (prefs[quizzesSinceInterstitialKey] ?: 0) + 1
        }
    }

    suspend fun recordInterstitialShownForAdCap(epochMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[lastInterstitialEpochKey] = epochMs
            prefs[quizzesSinceInterstitialKey] = 0
        }
    }

    suspend fun setLastInterstitialEpochMs(epochMs: Long) {
        recordInterstitialShownForAdCap(epochMs)
    }

    suspend fun clearUserLocalPrefs() {
        context.dataStore.edit { prefs ->
            prefs.remove(onboardingCompletedKey)
            prefs.remove(selectedExamsCsvKey)
            prefs.remove(dailyQuestionGoalKey)
            prefs.remove(positiveMarksKey)
            prefs.remove(negativeMarksKey)
            prefs.remove(remindersEnabledKey)
            prefs.remove(deviceSessionIdKey)
            prefs.remove(completedQuizzesCountKey)
            prefs.remove(quizzesSinceInterstitialKey)
            prefs.remove(lastInterstitialEpochKey)
        }
    }
}
