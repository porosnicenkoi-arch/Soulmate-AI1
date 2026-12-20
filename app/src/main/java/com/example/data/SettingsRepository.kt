package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.soulmateDataStore by preferencesDataStore(name = "soulmate_settings")

enum class ResponseLength(val labelResName: String) {
    SHORT("short"),
    MEDIUM("medium"),
    DETAILED("detailed")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val responseLength: ResponseLength = ResponseLength.MEDIUM,
    val creativity: Float = 0.7f,
    val streamingEnabled: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val RESPONSE_LENGTH = stringPreferencesKey("response_length")
        val CREATIVITY = floatPreferencesKey("creativity")
        val STREAMING_ENABLED = booleanPreferencesKey("streaming_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.soulmateDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.SYSTEM

        val length = prefs[Keys.RESPONSE_LENGTH]?.let { raw ->
            ResponseLength.entries.firstOrNull { it.name == raw }
        } ?: ResponseLength.MEDIUM

        AppSettings(
            themeMode = theme,
            responseLength = length,
            creativity = (prefs[Keys.CREATIVITY] ?: 0.7f).coerceIn(0.1f, 1.0f),
            streamingEnabled = prefs[Keys.STREAMING_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.soulmateDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setResponseLength(length: ResponseLength) {
        context.soulmateDataStore.edit { it[Keys.RESPONSE_LENGTH] = length.name }
    }

    suspend fun setCreativity(value: Float) {
        context.soulmateDataStore.edit { it[Keys.CREATIVITY] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setStreamingEnabled(enabled: Boolean) {
        context.soulmateDataStore.edit { it[Keys.STREAMING_ENABLED] = enabled }
    }
}
