package com.example.model

import androidx.annotation.Keep
import com.example.ui.theme.KhizrThemeCustomization
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class KhizrUserProfile(
    val userId: String = "",
    val email: String? = null,
    val fullName: String = "",
    val preferredDisplayName: String = "",
    val profilePictureData: String? = null,
    val preferredLanguage: String = LanguageMode.AUTO.code,
    val preferredVoiceId: String = KhizrVoiceCatalog.DEFAULT_VOICE_ID,
    val preferredVoiceGender: String = VoiceGender.MALE.code,
    val voiceRate: Double = 0.94,
    val voicePitch: Double = 0.72,
    val autoSpeak: Boolean = true,
    val responseStyle: String = ResponseStyle.GENERAL.code,
    val profileCompleted: Boolean = false,
    val themeConfig: Map<String, Any?>? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedLanguageMode(): LanguageMode = LanguageMode.fromCode(preferredLanguage)

    fun resolvedResponseStyle(): ResponseStyle = ResponseStyle.fromCode(responseStyle)

    fun resolvedThemeCustomization(): KhizrThemeCustomization {
        return KhizrThemeCustomization.fromFirestoreMap(themeConfig)
    }

    fun resolvedVoiceOption(): KhizrVoiceOption {
        val byId = KhizrVoiceCatalog.findById(preferredVoiceId)
        val gender = VoiceGender.fromCode(preferredVoiceGender)
        return if (byId != null && byId.gender == gender) {
            byId
        } else {
            byId ?: KhizrVoiceCatalog.voicesFor(gender).first()
        }
    }

    fun toUserPreferences(): KhizrUserPreferences {
        val voice = resolvedVoiceOption()
        val display = preferredDisplayName.trim().ifBlank {
            fullName.trim().split(" ").firstOrNull().orEmpty()
        }.ifBlank { "Friend" }
        return KhizrUserPreferences(
            activeUserId = userId,
            fullName = fullName.trim(),
            userName = display,
            profilePictureData = profilePictureData?.takeIf { it.isNotBlank() },
            languageMode = resolvedLanguageMode(),
            preferredVoiceId = voice.id,
            preferredVoiceGender = voice.gender,
            voiceRate = voiceRate.toFloat().coerceIn(0.70f, 1.30f),
            voicePitch = voicePitch.toFloat().coerceIn(0.55f, 1.20f),
            autoSpeak = autoSpeak,
            responseStyle = resolvedResponseStyle(),
            profileCompleted = profileCompleted,
            themeCustomization = resolvedThemeCustomization()
        )
    }

    fun toCreatePayload(): Map<String, Any> {
        val voice = resolvedVoiceOption()
        val cleanFull = fullName.trim().take(80)
        val cleanDisplay = preferredDisplayName.trim().take(40)
        val map = mutableMapOf<String, Any?>(
            "userId" to userId,
            "email" to email?.trim()?.takeIf { it.isNotEmpty() }?.take(254),
            "fullName" to cleanFull,
            "preferredDisplayName" to cleanDisplay,
            "profilePictureData" to profilePictureData?.trim()?.takeIf { it.isNotEmpty() }?.take(140_000),
            "preferredLanguage" to resolvedLanguageMode().code,
            "preferredVoiceId" to voice.id,
            "preferredVoiceGender" to voice.gender.code,
            "voiceRate" to voiceRate.coerceIn(0.70, 1.30),
            "voicePitch" to voicePitch.coerceIn(0.55, 1.20),
            "autoSpeak" to autoSpeak,
            "responseStyle" to resolvedResponseStyle().code,
            "profileCompleted" to profileCompleted,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (themeConfig != null) {
            map["themeConfig"] = themeConfig
        }
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdatePayload(clearProfilePicture: Boolean = false): Map<String, Any?> {
        val voice = resolvedVoiceOption()
        val map = mutableMapOf<String, Any?>(
            "fullName" to fullName.trim().take(80),
            "preferredDisplayName" to preferredDisplayName.trim().take(40),
            "preferredLanguage" to resolvedLanguageMode().code,
            "preferredVoiceId" to voice.id,
            "preferredVoiceGender" to voice.gender.code,
            "voiceRate" to voiceRate.coerceIn(0.70, 1.30),
            "voicePitch" to voicePitch.coerceIn(0.55, 1.20),
            "autoSpeak" to autoSpeak,
            "responseStyle" to resolvedResponseStyle().code,
            "profileCompleted" to profileCompleted,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanEmail = email?.trim()?.takeIf { it.isNotEmpty() }?.take(254)
        if (cleanEmail != null) {
            map["email"] = cleanEmail
        }
        val cleanPhoto = profilePictureData?.trim()?.takeIf { it.isNotEmpty() }?.take(140_000)
        if (clearProfilePicture || cleanPhoto == null) {
            map["profilePictureData"] = FieldValue.delete()
        } else {
            map["profilePictureData"] = cleanPhoto
        }
        if (themeConfig != null) {
            map["themeConfig"] = themeConfig
        }
        return map
    }
}
