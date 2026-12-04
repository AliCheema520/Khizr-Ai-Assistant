package com.example.voice

import com.example.model.LanguageMode

/**
 * Formats transient TTS input and Gemini SpeechMetadata style cues so the assistant's name
 * ("KHIZR" / Urdu "خِضر") is pronounced accurately across English, Urdu, and Roman Urdu
 * without modifying the displayed chat text or persisted Room history.
 */
object KhizrPronunciation {

    private val URDU_NAME_REGEX = Regex("(?<!\\p{IsAlphabetic})خضر(?!\\p{IsAlphabetic})")
    private val LATIN_NAME_REGEX = Regex("(?i)\\bkhizr\\b")
    private val URDU_SCRIPT_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F]")

    data class GeminiSpeechPayload(
        val transcript: String,
        val style: String
    )

    fun formatForGeminiTts(
        text: String,
        languageMode: LanguageMode
    ): GeminiSpeechPayload {
        // Normalize unvocalized Urdu "خضر" -> "خِضر" (kasrah under خ) so short 'i' vowel is explicit.
        var transcript = URDU_NAME_REGEX.replace(text, "خِضر")

        // All-caps "KHIZR" often triggers letter-by-letter or "Khezer" G2P guessing in TTS models;
        // normalize standalone casing to "Khizr" for natural prosody while style guides phonetics.
        transcript = LATIN_NAME_REGEX.replace(transcript, "Khizr")

        val hasUrdu = URDU_SCRIPT_REGEX.containsMatchIn(transcript)
        val style = buildGeminiStyleCue(languageMode, hasUrdu)

        return GeminiSpeechPayload(
            transcript = transcript,
            style = style
        )
    }

    fun formatForAndroidFallbackTts(
        text: String,
        languageMode: LanguageMode,
        forUrduVoice: Boolean
    ): String {
        val useUrduForm = forUrduVoice ||
            languageMode == LanguageMode.URDU ||
            URDU_SCRIPT_REGEX.containsMatchIn(text)

        return if (useUrduForm && forUrduVoice) {
            var formatted = URDU_NAME_REGEX.replace(text, "خِضر")
            formatted = LATIN_NAME_REGEX.replace(formatted, "خِضر")
            formatted
        } else {
            // English/Roman-Urdu native Android TTS lacks SpeechMetadata and tends to read
            // "Khizr" as "Khezer"; "Khizzr" anchors the short 'i' (as in "fizz") and drops the
            // extra 'e' vowel, while replacing Urdu script "خضر"/"خِضر" that EN voices would skip.
            var formatted = LATIN_NAME_REGEX.replace(text, "Khizzr")
            formatted = URDU_NAME_REGEX.replace(formatted, "Khizzr")
            formatted = formatted.replace("خِضر", "Khizzr")
            formatted
        }
    }

    private fun buildGeminiStyleCue(
        languageMode: LanguageMode,
        hasUrduScript: Boolean
    ): String {
        val nameGuidance =
            "Pronounce the name 'Khizr' (خِضر) with a short 'i' as in 'his' followed by a crisp 'zr' (like Urdu خِضر), never 'Khezer' or 'Kizer'."
        return when {
            languageMode == LanguageMode.URDU || (languageMode == LanguageMode.AUTO && hasUrduScript) ->
                "Calm, dignified, deep male voice speaking natural Urdu. Pronounce خِضر clearly with short kasrah."
            languageMode == LanguageMode.ROMAN_URDU ->
                "Calm, composed, deep male voice speaking natural Pakistani Roman Urdu. $nameGuidance"
            languageMode == LanguageMode.ENGLISH ->
                "Calm, composed, dignified deep male personal assistant voice. $nameGuidance"
            else ->
                "Calm, composed, dignified deep male voice matching the transcript language (English, Urdu, or Roman Urdu). $nameGuidance"
        }
    }
}
