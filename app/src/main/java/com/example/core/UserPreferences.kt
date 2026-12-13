package com.example.core

import android.content.Context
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

private val Context.dataStore by preferencesDataStore(name = "vijeta_ui_prefs")

enum class ThemeMode {
    SYSTEM, DARK, LIGHT
}

class UserPreferences(private val context: Context) {
    private val readerFontSizeKey = floatPreferencesKey("reader_font_size_sp")
    private val lastSyncSecondsKey = longPreferencesKey("published_last_synced_sec")
    private val lastSyncNanosKey = intPreferencesKey("published_last_synced_ns")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val languageModeKey = stringPreferencesKey("language_mode")
    private val dailyTargetKey = intPreferencesKey("daily_target")
    private val markingSchemeKey = stringPreferencesKey("marking_scheme")

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[themeModeKey] ?: "SYSTEM"
    }

    val languageMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[languageModeKey] ?: "HI"
    }

    val dailyTarget: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[dailyTargetKey] ?: 25
    }

    val markingScheme: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[markingSchemeKey] ?: "RPSC_2_NEG_2_3"
    }

    val readerFontSizeSp: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17f).coerceIn(13f, 26f)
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

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs -> prefs[themeModeKey] = mode }
    }

    suspend fun setThemeMode(mode: ThemeMode) = setThemeMode(mode.name)

    suspend fun setLanguageMode(lang: String) {
        context.dataStore.edit { prefs -> prefs[languageModeKey] = lang }
    }

    suspend fun setDailyTarget(target: Int) {
        context.dataStore.edit { prefs -> prefs[dailyTargetKey] = target }
    }

    suspend fun setMarkingScheme(scheme: String) {
        context.dataStore.edit { prefs -> prefs[markingSchemeKey] = scheme }
    }
}
