package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "vijeta_ui_prefs")

class UserPreferences(private val context: Context) {
    private val readerFontSizeKey = floatPreferencesKey("reader_font_size_sp")
    private val lastSyncSecondsKey = longPreferencesKey("published_last_synced_sec")
    private val lastSyncNanosKey = intPreferencesKey("published_last_synced_ns")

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
}
