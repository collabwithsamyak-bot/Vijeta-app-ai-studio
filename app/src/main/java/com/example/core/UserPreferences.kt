package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "vijeta_ui_prefs")

class UserPreferences(private val context: Context) {
    private val readerFontSizeKey = floatPreferencesKey("reader_font_size_sp")

    val readerFontSizeSp: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17f).coerceIn(13f, 26f)
    }

    suspend fun setReaderFontSizeSp(sizeSp: Float) {
        context.dataStore.edit { prefs ->
            prefs[readerFontSizeKey] = sizeSp.coerceIn(13f, 26f)
        }
    }
}
