package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.KhizrUserProfile
import com.example.model.KhizrUserPreferences
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceGender
import com.example.model.VoiceInputEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.khizrDataStore by preferencesDataStore(name = "khizr_preferences")

class KhizrPreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val LEGACY_CLAIMED_BY_UID = stringPreferencesKey("legacy_claimed_by_uid")
        val FULL_NAME = stringPreferencesKey("full_name")
        val PROFILE_PICTURE_DATA = stringPreferencesKey("profile_picture_data")
        val PREFERRED_VOICE_ID = stringPreferencesKey("preferred_voice_id")
        val PREFERRED_VOICE_GENDER = stringPreferencesKey("preferred_voice_gender")
        val PROFILE_COMPLETED = booleanPreferencesKey("profile_completed")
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
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_HOURS_START_HOUR = intPreferencesKey("quiet_hours_start_hour")
        val QUIET_HOURS_END_HOUR = intPreferencesKey("quiet_hours_end_hour")
        val ALLOWED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("allowed_notification_packages")
    }

    val preferencesFlow: Flow<KhizrUserPreferences> = context.khizrDataStore.data.map { prefs ->
        val rawVoiceId = prefs[Keys.PREFERRED_VOICE_ID]
        val resolvedVoice = KhizrVoiceCatalog.resolveOrDefault(rawVoiceId)
        val rawGender = prefs[Keys.PREFERRED_VOICE_GENDER]?.let { VoiceGender.fromCode(it) }
        val resolvedGender = if (rawGender != null && KhizrVoiceCatalog.isValidPair(resolvedVoice.id, rawGender)) {
            rawGender
        } else {
            resolvedVoice.gender
        }

        KhizrUserPreferences(
            activeUserId = prefs[Keys.ACTIVE_USER_ID].orEmpty(),
            fullName = prefs[Keys.FULL_NAME].orEmpty(),
            languageMode = LanguageMode.fromCode(prefs[Keys.LANGUAGE_MODE]),
            voiceInputEngine = VoiceInputEngine.fromCode(prefs[Keys.VOICE_INPUT_ENGINE]),
            responseStyle = ResponseStyle.fromCode(prefs[Keys.RESPONSE_STYLE]),
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Friend",
            profilePictureData = prefs[Keys.PROFILE_PICTURE_DATA]?.takeIf { it.isNotBlank() },
            preferredVoiceId = resolvedVoice.id,
            preferredVoiceGender = resolvedGender,
            profileCompleted = prefs[Keys.PROFILE_COMPLETED] ?: false,
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            voicePitch = (prefs[Keys.VOICE_PITCH] ?: resolvedVoice.defaultFallbackPitch).coerceIn(0.55f, 1.20f),
            voiceRate = (prefs[Keys.VOICE_RATE] ?: 0.94f).coerceIn(0.70f, 1.30f),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            alwaysActiveEnabled = prefs[Keys.ALWAYS_ACTIVE_ENABLED] ?: false,
            alwaysActiveGreetingEnabled = prefs[Keys.ALWAYS_ACTIVE_GREETING_ENABLED] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietHoursStartHour = (prefs[Keys.QUIET_HOURS_START_HOUR] ?: 22).coerceIn(0, 23),
            quietHoursEndHour = (prefs[Keys.QUIET_HOURS_END_HOUR] ?: 7).coerceIn(0, 23),
            allowedNotificationPackages = prefs[Keys.ALLOWED_NOTIFICATION_PACKAGES] ?: emptySet()
        )
    }

    /**
     * Switches DataStore to [uid], resetting user-specific personal preferences whenever a
     * different Firebase account signs in so User B never inherits User A's identity or voice.
     */
    suspend fun prepareUserSession(uid: String) {
        if (uid.isBlank()) return
        context.khizrDataStore.edit { prefs ->
            val previousUid = prefs[Keys.ACTIVE_USER_ID].orEmpty()
            if (previousUid.isNotEmpty() && previousUid != uid) {
                prefs.remove(Keys.FULL_NAME)
                prefs.remove(Keys.USER_NAME)
                prefs.remove(Keys.PROFILE_PICTURE_DATA)
                prefs.remove(Keys.PREFERRED_VOICE_ID)
                prefs.remove(Keys.PREFERRED_VOICE_GENDER)
                prefs[Keys.PROFILE_COMPLETED] = false
                prefs.remove(Keys.LANGUAGE_MODE)
                prefs.remove(Keys.RESPONSE_STYLE)
                prefs[Keys.AUTO_SPEAK] = true
                prefs.remove(Keys.VOICE_PITCH)
                prefs.remove(Keys.VOICE_RATE)
                prefs[Keys.WAKE_WORD_ENABLED] = false
                prefs[Keys.ALWAYS_ACTIVE_ENABLED] = false
            }
            prefs[Keys.ACTIVE_USER_ID] = uid
        }
    }

    /**
     * Returns true for the very first signed-in user on this install so any pre-upgrade
     * unowned Room conversations/notes are preserved safely without ever leaking to later users.
     */
    suspend fun claimLegacyDataIfUnclaimed(uid: String): Boolean {
        if (uid.isBlank()) return false
        var shouldClaim = false
        context.khizrDataStore.edit { prefs ->
            val claimedBy = prefs[Keys.LEGACY_CLAIMED_BY_UID].orEmpty()
            if (claimedBy.isEmpty()) {
                prefs[Keys.LEGACY_CLAIMED_BY_UID] = uid
                shouldClaim = true
            } else {
                shouldClaim = false
            }
        }
        return shouldClaim
    }

    suspend fun syncFromCloudProfile(profile: KhizrUserProfile) {
        val voice = profile.resolvedVoiceOption()
        val display = profile.preferredDisplayName.trim().ifBlank {
            profile.fullName.trim().split(" ").firstOrNull().orEmpty()
        }.ifBlank { "Friend" }
        context.khizrDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_USER_ID] = profile.userId
            prefs[Keys.FULL_NAME] = profile.fullName.trim().take(80)
            prefs[Keys.USER_NAME] = display.take(40)
            val photo = profile.profilePictureData?.trim()?.takeIf { it.isNotEmpty() }
            if (photo != null) {
                prefs[Keys.PROFILE_PICTURE_DATA] = photo
            } else {
                prefs.remove(Keys.PROFILE_PICTURE_DATA)
            }
            prefs[Keys.LANGUAGE_MODE] = profile.resolvedLanguageMode().code
            prefs[Keys.RESPONSE_STYLE] = profile.resolvedResponseStyle().code
            prefs[Keys.PREFERRED_VOICE_ID] = voice.id
            prefs[Keys.PREFERRED_VOICE_GENDER] = voice.gender.code
            prefs[Keys.VOICE_RATE] = profile.voiceRate.toFloat().coerceIn(0.70f, 1.30f)
            prefs[Keys.VOICE_PITCH] = profile.voicePitch.toFloat().coerceIn(0.55f, 1.20f)
            prefs[Keys.AUTO_SPEAK] = profile.autoSpeak
            prefs[Keys.PROFILE_COMPLETED] = profile.profileCompleted
        }
    }

    suspend fun clearSessionOnSignOut() {
        context.khizrDataStore.edit { prefs ->
            prefs.remove(Keys.ACTIVE_USER_ID)
            prefs.remove(Keys.FULL_NAME)
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.PROFILE_PICTURE_DATA)
            prefs.remove(Keys.PREFERRED_VOICE_ID)
            prefs.remove(Keys.PREFERRED_VOICE_GENDER)
            prefs[Keys.PROFILE_COMPLETED] = false
            prefs.remove(Keys.LANGUAGE_MODE)
            prefs.remove(Keys.RESPONSE_STYLE)
            prefs[Keys.WAKE_WORD_ENABLED] = false
            prefs[Keys.ALWAYS_ACTIVE_ENABLED] = false
        }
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

    suspend fun saveVoiceSelection(voiceOption: KhizrVoiceOption) {
        context.khizrDataStore.edit {
            it[Keys.PREFERRED_VOICE_ID] = voiceOption.id
            it[Keys.PREFERRED_VOICE_GENDER] = voiceOption.gender.code
            it[Keys.VOICE_PITCH] = voiceOption.defaultFallbackPitch.coerceIn(0.55f, 1.20f)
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

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.khizrDataStore.edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietHoursWindow(startHour: Int, endHour: Int) {
        context.khizrDataStore.edit {
            it[Keys.QUIET_HOURS_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_HOURS_END_HOUR] = endHour.coerceIn(0, 23)
        }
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
