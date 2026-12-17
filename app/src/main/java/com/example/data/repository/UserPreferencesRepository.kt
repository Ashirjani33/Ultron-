package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ultronDataStore: DataStore<Preferences> by preferencesDataStore(name = "ultron_hud_prefs")

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val ACCENT_HEX = stringPreferencesKey("accent_hex")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val SFX_ENABLED = booleanPreferencesKey("sfx_enabled")
        val AVATAR_MODE_FACE = booleanPreferencesKey("avatar_mode_face")
        val DESKTOP_URL = stringPreferencesKey("desktop_url")
        val DESKTOP_SESSION_KEY = stringPreferencesKey("desktop_session_key")
    }

    val settingsFlow: Flow<UserSettings> = context.ultronDataStore.data.map { prefs ->
        UserSettings(
            accentHex = prefs[Keys.ACCENT_HEX] ?: "#FF1F43",
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.78f,
            ttsRate = prefs[Keys.TTS_RATE] ?: 1.02f,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            sfxEnabled = prefs[Keys.SFX_ENABLED] ?: true,
            avatarModeFace = prefs[Keys.AVATAR_MODE_FACE] ?: true,
            desktopUrl = prefs[Keys.DESKTOP_URL] ?: "",
            desktopSessionKey = prefs[Keys.DESKTOP_SESSION_KEY] ?: ""
        )
    }

    suspend fun setAccentHex(hex: String) {
        context.ultronDataStore.edit { it[Keys.ACCENT_HEX] = hex }
    }

    suspend fun setTtsPitch(pitch: Float) {
        context.ultronDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.5f, 1.4f) }
    }

    suspend fun setTtsRate(rate: Float) {
        context.ultronDataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setSfxEnabled(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.SFX_ENABLED] = enabled }
    }

    suspend fun setAvatarModeFace(isFace: Boolean) {
        context.ultronDataStore.edit { it[Keys.AVATAR_MODE_FACE] = isFace }
    }

    suspend fun setDesktopBridge(url: String, sessionKey: String) {
        context.ultronDataStore.edit {
            it[Keys.DESKTOP_URL] = url.trim()
            it[Keys.DESKTOP_SESSION_KEY] = sessionKey.trim()
        }
    }
}
