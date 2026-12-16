package com.example.intelligence

import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine
import com.example.voice.VoiceConfirmationDecision
import com.example.voice.VoiceConfirmationMatcher
import com.example.voice.WakeWordMatchResult
import com.example.voice.WakeWordMatcher

/**
 * Phase 2 — Voice Engine:
 * Unifies Urdu, Roman Urdu, and English speech recognition, AudioRecord fallback,
 * wake-word matching, spoken confirmation parsing, and genuine Male/Female Gemini & Android TTS.
 */
class VoiceEngine(
    val speechRecognizer: KhizrSpeechRecognizer,
    val audioRecorder: KhizrAudioRecorder,
    val ttsEngine: KhizrTtsEngine
) {
    fun matchWakePhrase(transcript: String): WakeWordMatchResult = WakeWordMatcher.match(transcript)

    fun evaluateSpokenConfirmation(transcript: String): VoiceConfirmationDecision =
        VoiceConfirmationMatcher.evaluate(transcript)

    fun normalizeTranscript(transcript: String, languageMode: LanguageMode): String =
        KhizrSpeechRecognizer.normalizeRecognizedTranscript(transcript, languageMode)

    fun resolveSpeechLocale(languageMode: LanguageMode): String =
        KhizrSpeechRecognizer.resolveLocaleTag(languageMode)

    fun speak(
        text: String,
        languageMode: LanguageMode,
        pitch: Float,
        rate: Float,
        voiceOption: KhizrVoiceOption = KhizrVoiceCatalog.DEFAULT_VOICE,
        userInitiated: Boolean = false
    ) {
        ttsEngine.speak(
            text = text,
            languageMode = languageMode,
            pitch = pitch,
            rate = rate,
            voiceOption = voiceOption,
            userInitiated = userInitiated
        )
    }

    fun stopAllVoiceIo() {
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
    }
}
