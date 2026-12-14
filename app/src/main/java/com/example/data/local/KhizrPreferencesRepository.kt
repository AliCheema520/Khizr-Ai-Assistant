package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceInputEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.khizrDataStore by preferencesDataStore(name = "khizr_preferences")

class KhizrPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val VOICE_INPUT_ENGINE = stringPreferencesKey("voice_input_engine")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val USER_NAME = stringPreferencesKey("user_name")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val ALWAYS_ACTIVE_ENABLED = booleanPreferencesKey("always_active_enabled")
        val ALWAYS_ACTIVE_GREETING_ENABLED = booleanPreferencesKey("always_active_greeting_enabled")
        val ALLOWED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("allowed_notification_packages")
    }

    val preferencesFlow: Flow<KhizrUserPreferences> = context.khizrDataStore.data.map { prefs ->
        KhizrUserPreferences(
            languageMode = LanguageMode.fromCode(prefs[Keys.LANGUAGE_MODE]),
            voiceInputEngine = VoiceInputEngine.fromCode(prefs[Keys.VOICE_INPUT_ENGINE]),
            responseStyle = ResponseStyle.fromCode(prefs[Keys.RESPONSE_STYLE]),
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Ali Cheema",
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            voicePitch = (prefs[Keys.VOICE_PITCH] ?: 0.72f).coerceIn(0.55f, 1.20f),
            voiceRate = (prefs[Keys.VOICE_RATE] ?: 0.94f).coerceIn(0.70f, 1.30f),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            alwaysActiveEnabled = prefs[Keys.ALWAYS_ACTIVE_ENABLED] ?: false,
            alwaysActiveGreetingEnabled = prefs[Keys.ALWAYS_ACTIVE_GREETING_ENABLED] ?: true,
            allowedNotificationPackages = prefs[Keys.ALLOWED_NOTIFICATION_PACKAGES] ?: emptySet()
        )
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.khizrDataStore.edit { it[Keys.LANGUAGE_MODE] = mode.code }
    }

    suspend fun setVoiceInputEngine(engine: VoiceInputEngine) {
        context.khizrDataStore.edit { it[Keys.VOICE_INPUT_ENGINE] = engine.code }
    }

    suspend fun setResponseStyle(style: ResponseStyle) {
        context.khizrDataStore.edit { it[Keys.RESPONSE_STYLE] = style.code }
    }

    suspend fun setUserName(name: String) {
        val clean = name.trim().take(40)
        if (clean.isNotEmpty()) {
            context.khizrDataStore.edit { it[Keys.USER_NAME] = clean }
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.khizrDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.khizrDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.55f, 1.20f) }
    }

    suspend fun setVoiceRate(rate: Float) {
        context.khizrDataStore.edit { it[Keys.VOICE_RATE] = rate.coerceIn(0.70f, 1.30f) }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.khizrDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setAlwaysActiveEnabled(enabled: Boolean) {
        context.khizrDataStore.edit {
            it[Keys.ALWAYS_ACTIVE_ENABLED] = enabled
            if (enabled) {
                it[Keys.WAKE_WORD_ENABLED] = true
            }
        }
    }

    suspend fun setAlwaysActiveGreetingEnabled(enabled: Boolean) {
        context.khizrDataStore.edit { it[Keys.ALWAYS_ACTIVE_GREETING_ENABLED] = enabled }
    }

    suspend fun toggleAllowedNotificationPackage(packageName: String, allowed: Boolean) {
        context.khizrDataStore.edit { prefs ->
            val current = prefs[Keys.ALLOWED_NOTIFICATION_PACKAGES] ?: emptySet()
            prefs[Keys.ALLOWED_NOTIFICATION_PACKAGES] = if (allowed) {
                current + packageName
            } else {
                current - packageName
            }
        }
    }
}
