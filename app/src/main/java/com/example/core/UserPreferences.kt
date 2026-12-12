package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar

private val Context.dataStore by preferencesDataStore(name = "vijeta_ui_prefs")

class UserPreferences(private val context: Context) {
    companion object {
        const val DAILY_FREE_AI_TUTOR_QUOTA = 3
        const val REWARDED_AI_TUTOR_BONUS = 3
    }

    private val readerFontSizeKey = floatPreferencesKey("reader_font_size_sp")
    private val lastSyncSecondsKey = longPreferencesKey("published_last_synced_sec")
    private val lastSyncNanosKey = intPreferencesKey("published_last_synced_ns")
    private val isDarkThemeKey = booleanPreferencesKey("is_dark_theme")
    private val targetExamProfileKey = androidx.datastore.preferences.core.stringPreferencesKey("target_exam_profile")
    private val aiTutorCountKey = intPreferencesKey("ai_tutor_count")
    private val aiTutorDayKey = intPreferencesKey("ai_tutor_day_of_year")
    private val lastInterstitialEpochKey = longPreferencesKey("last_interstitial_epoch")

    val readerFontSizeSp: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17f).coerceIn(13f, 26f)
    }

    val isDarkTheme: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[isDarkThemeKey] ?: true // Default dark focus theme
    }

    val targetExamProfile: Flow<TargetExamProfile> = context.dataStore.data.map { prefs ->
        val id = prefs[targetExamProfileKey] ?: TargetExamProfile.BALANCED_RAS_RSSB.id
        TargetExamProfile.entries.find { it.id == id } ?: TargetExamProfile.BALANCED_RAS_RSSB
    }

    val aiTutorRemainingToday: Flow<Int> = context.dataStore.data.map { prefs ->
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val savedDay = prefs[aiTutorDayKey] ?: -1
        if (savedDay != today) {
            DAILY_FREE_AI_TUTOR_QUOTA
        } else {
            prefs[aiTutorCountKey] ?: DAILY_FREE_AI_TUTOR_QUOTA
        }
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

    suspend fun setDarkTheme(isDark: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[isDarkThemeKey] = isDark
        }
    }

    suspend fun setTargetExamProfile(profile: TargetExamProfile) {
        context.dataStore.edit { prefs ->
            prefs[targetExamProfileKey] = profile.id
        }
    }

    suspend fun setLastInterstitialEpochMs(epochMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[lastInterstitialEpochKey] = epochMs
        }
    }

    suspend fun consumeAiTutorCredit(): Boolean {
        var success = false
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        context.dataStore.edit { prefs ->
            val savedDay = prefs[aiTutorDayKey] ?: -1
            val currentCount = if (savedDay != today) DAILY_FREE_AI_TUTOR_QUOTA else (prefs[aiTutorCountKey] ?: DAILY_FREE_AI_TUTOR_QUOTA)
            if (currentCount > 0) {
                prefs[aiTutorDayKey] = today
                prefs[aiTutorCountKey] = currentCount - 1
                success = true
            }
        }
        return success
    }

    suspend fun grantRewardedAiTutorCredits(bonus: Int = REWARDED_AI_TUTOR_BONUS) {
        val today = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        context.dataStore.edit { prefs ->
            val savedDay = prefs[aiTutorDayKey] ?: -1
            val currentCount = if (savedDay != today) DAILY_FREE_AI_TUTOR_QUOTA else (prefs[aiTutorCountKey] ?: DAILY_FREE_AI_TUTOR_QUOTA)
            prefs[aiTutorDayKey] = today
            prefs[aiTutorCountKey] = currentCount + bonus
        }
    }
}
