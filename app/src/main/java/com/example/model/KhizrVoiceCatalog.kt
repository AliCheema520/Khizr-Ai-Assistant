package com.example.model

enum class VoiceGender(val code: String, val displayName: String) {
    MALE(code = "MALE", displayName = "Male"),
    FEMALE(code = "FEMALE", displayName = "Female");

    companion object {
        fun fromCode(code: String?): VoiceGender {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MALE
        }
    }
}

data class KhizrVoiceOption(
    val id: String,
    val displayName: String,
    val gender: VoiceGender,
    val subtitle: String,
    val styleCuePrefix: String,
    val supportedLanguagesSummary: String = "English • Roman Urdu • Urdu",
    val defaultFallbackPitch: Float = 1.0f
) {
    val labelWithGender: String
        get() = "$displayName (${gender.displayName})"
}

/**
 * Genuine Male and Female voice catalog backed by Gemini prebuilt voices (`Voice(id)`)
 * and strict gender-matched Android TextToSpeech offline fallback.
 * Female voices NEVER rely on pitch-shifting a male voice.
 */
object KhizrVoiceCatalog {

    const val DEFAULT_VOICE_ID = "Algenib"

    val maleVoices: List<KhizrVoiceOption> = listOf(
        KhizrVoiceOption(
            id = "Algenib",
            displayName = "Algenib",
            gender = VoiceGender.MALE,
            subtitle = "Deep • Cinematic • Composed Baritone (Classic KHIZR)",
            styleCuePrefix = "Calm, dignified, deep male voice",
            defaultFallbackPitch = 0.72f
        ),
        KhizrVoiceOption(
            id = "Charon",
            displayName = "Charon",
            gender = VoiceGender.MALE,
            subtitle = "Calm • Executive • Clear Informative Male",
            styleCuePrefix = "Calm, steady, professional male executive assistant voice",
            defaultFallbackPitch = 0.86f
        ),
        KhizrVoiceOption(
            id = "Orus",
            displayName = "Orus",
            gender = VoiceGender.MALE,
            subtitle = "Firm • Focused • Crisp Authoritative Male",
            styleCuePrefix = "Crisp, confident, composed male voice",
            defaultFallbackPitch = 0.88f
        ),
        KhizrVoiceOption(
            id = "Puck",
            displayName = "Puck",
            gender = VoiceGender.MALE,
            subtitle = "Natural • Warm • Conversational Male",
            styleCuePrefix = "Warm, natural, expressive conversational male voice",
            defaultFallbackPitch = 0.96f
        )
    )

    val femaleVoices: List<KhizrVoiceOption> = listOf(
        KhizrVoiceOption(
            id = "Aoede",
            displayName = "Aoede",
            gender = VoiceGender.FEMALE,
            subtitle = "Warm • Natural • Expressive Female",
            styleCuePrefix = "Warm, natural, poised female personal assistant voice",
            defaultFallbackPitch = 1.0f
        ),
        KhizrVoiceOption(
            id = "Kore",
            displayName = "Kore",
            gender = VoiceGender.FEMALE,
            subtitle = "Clear • Confident • Professional Female",
            styleCuePrefix = "Clear, articulate, confident professional female voice",
            defaultFallbackPitch = 1.0f
        ),
        KhizrVoiceOption(
            id = "Zephyr",
            displayName = "Zephyr",
            gender = VoiceGender.FEMALE,
            subtitle = "Bright • Friendly • Welcoming Female",
            styleCuePrefix = "Bright, clear, welcoming conversational female voice",
            defaultFallbackPitch = 1.02f
        ),
        KhizrVoiceOption(
            id = "Despina",
            displayName = "Despina",
            gender = VoiceGender.FEMALE,
            subtitle = "Smooth • Gentle • Calm Female",
            styleCuePrefix = "Smooth, gentle, reassuring female voice",
            defaultFallbackPitch = 0.98f
        )
    )

    val allVoices: List<KhizrVoiceOption> = maleVoices + femaleVoices

    val DEFAULT_VOICE: KhizrVoiceOption = maleVoices.first()

    fun voicesFor(gender: VoiceGender): List<KhizrVoiceOption> {
        return when (gender) {
            VoiceGender.MALE -> maleVoices
            VoiceGender.FEMALE -> femaleVoices
        }
    }

    fun findById(voiceId: String?): KhizrVoiceOption? {
        if (voiceId.isNullOrBlank()) return null
        return allVoices.firstOrNull { it.id.equals(voiceId.trim(), ignoreCase = true) }
    }

    fun resolveOrDefault(voiceId: String?): KhizrVoiceOption {
        return findById(voiceId) ?: DEFAULT_VOICE
    }

    fun isValidPair(voiceId: String?, gender: VoiceGender): Boolean {
        val voice = findById(voiceId) ?: return false
        return voice.gender == gender
    }
}
