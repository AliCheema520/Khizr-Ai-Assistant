package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.model.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "KhizrSpeechRecognizer"

enum class SpeechRecognitionPhase {
    IDLE,
    INITIALIZING,
    READY,
    SPEECH_STARTED,
    FINALIZING
}

/**
 * Native Android SpeechRecognizer controller for KHIZR.
 * - Executes all SpeechRecognizer lifecycle calls strictly on the Main Looper
 * - Prevents duplicate sessions via session-active guard and monotonic session tokens
 * - Implements full onReadyForSpeech (onstart), onBeginningOfSpeech, onPartialResults,
 *   onEndOfSpeech (onend), onResults (onresult), and onError / ERROR_NO_MATCH (onnomatch) handling
 * - Adds a post-onEndOfSpeech watchdog so stalled recognizers never hang silently
 * - Supports English (en-US), Urdu (ur-PK with en-US fallback), and Roman Urdu (en-US)
 * - Emits clear diagnostic errors with exact Android error names/codes and locale
 */
class KhizrSpeechRecognizer(private val context: Context) {

    companion object {
        private const val END_OF_SPEECH_WATCHDOG_MS = 5_000L
        private const val READY_TIMEOUT_MS = 4_000L

        internal fun resolveLocaleTag(languageMode: LanguageMode): String = when (languageMode) {
            LanguageMode.AUTO -> Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.ROMAN_URDU -> "en-US"
            LanguageMode.URDU -> "ur-PK"
        }

        private val BRAND_HOMOPHONE_REGEX = Regex("(?i)\\b(?:khizar|khizer|khezer|khidr)\\b")
        private val GREETING_KIDHAR_REGEX = Regex(
            "(?i)(^|(?:hello|hi|hey|ok|okay|salam|salaam|assalam[-\\s]?o[-\\s]?alaikum|assalamualaikum|aoa|dear|yaar)[,\\s]+)kidhar\\b"
        )
        private val DEVANAGARI_KHIZR_REGEX = Regex("खिज[़]?र")

        internal fun normalizeRecognizedTranscript(
            transcript: String,
            languageMode: LanguageMode
        ): String {
            val trimmed = transcript.trim()
            if (trimmed.isEmpty()) return ""
            val replacement = if (languageMode == LanguageMode.URDU) "خِضر" else "KHIZR"
            return trimmed
                .replace(BRAND_HOMOPHONE_REGEX, replacement)
                .replace(GREETING_KIDHAR_REGEX) { match -> "${match.groupValues[1]}$replacement" }
                .replace(DEVANAGARI_KHIZR_REGEX, replacement)
        }

        internal fun mapSpeechError(errorCode: Int, localeTag: String = "en-US"): String = when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO ->
                "Speech recognition error (ERROR_AUDIO): Microphone audio capture failed. Check mic access and ensure no other app holds the mic."
            SpeechRecognizer.ERROR_CLIENT ->
                "Speech recognition error (ERROR_CLIENT): Recognition client stopped unexpectedly ($localeTag). Tap the core to retry."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Speech recognition error (ERROR_INSUFFICIENT_PERMISSIONS): RECORD_AUDIO permission is required."
            SpeechRecognizer.ERROR_NETWORK ->
                "Speech recognition error (ERROR_NETWORK): Network connection failed during speech recognition."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Speech recognition error (ERROR_NETWORK_TIMEOUT): Network timed out waiting for speech service."
            SpeechRecognizer.ERROR_NO_MATCH ->
                "Speech recognition error (ERROR_NO_MATCH): No intelligible words matched for $localeTag. Speak clearly or switch Voice Engine in Settings."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Speech recognition error (ERROR_RECOGNIZER_BUSY): Android speech engine is busy. Wait a moment and tap again."
            SpeechRecognizer.ERROR_SERVER, 11 ->
                "Speech recognition error (ERROR_SERVER/$errorCode): Android speech server unavailable. Switch to Gemini Audio Transcription in Settings."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "Speech recognition error (ERROR_SPEECH_TIMEOUT): No speech input was received for $localeTag. Ensure your microphone is unmuted."
            12 ->
                "Speech recognition error (ERROR_LANGUAGE_NOT_SUPPORTED): Locale $localeTag is not supported by the device speech service."
            13 ->
                "Speech recognition error (ERROR_LANGUAGE_UNAVAILABLE): Language pack $localeTag is not downloaded on this device. Use Gemini Audio Transcription in Settings."
            else ->
                "Speech recognition error (code $errorCode, locale=$localeTag). Retry or switch Voice Engine in Settings."
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionCounter = AtomicLong(0L)

    @Volatile
    private var activeSessionToken: Long = 0L

    private var speechRecognizer: SpeechRecognizer? = null
    private var isSessionActive: Boolean = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _phase = MutableStateFlow(SpeechRecognitionPhase.IDLE)
    val phase: StateFlow<SpeechRecognitionPhase> = _phase.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _activeLocaleTag = MutableStateFlow("en-US")
    val activeLocaleTag: StateFlow<String> = _activeLocaleTag.asStateFlow()

    private var latestPartial: String = ""
    private var activeOnPartial: ((String) -> Unit)? = null
    private var activeOnFinal: ((String) -> Unit)? = null
    private var activeOnError: ((String) -> Unit)? = null
    private var retriedWithFallbackLocale: Boolean = false
    private var resultDelivered: Boolean = false
    private var currentLocale: String = "en-US"
    private var currentLanguageMode: LanguageMode = LanguageMode.AUTO

    private var readyTimeoutRunnable: Runnable? = null
    private var endOfSpeechWatchdogRunnable: Runnable? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        languageMode: LanguageMode,
        onPartial: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            if (isSessionActive) {
                Log.d(TAG, "Ignoring duplicate startListening call while session is already active.")
                return@post
            }

            if (!isAvailable()) {
                onError(
                    "Android SpeechRecognizer is unavailable in this runtime. " +
                        "Switch to Gemini Audio Transcription in Settings or test on an installed Android device."
                )
                return@post
            }

            val token = sessionCounter.incrementAndGet()
            activeSessionToken = token
            isSessionActive = true

            activeOnPartial = onPartial
            activeOnFinal = onFinalResult
            activeOnError = onError
            retriedWithFallbackLocale = false
            resultDelivered = false
            currentLanguageMode = languageMode
            latestPartial = ""
            _partialTranscript.value = ""
            _rmsLevel.value = 0f

            val localeTag = resolveLocaleTag(languageMode)
            beginRecognition(token, localeTag)
        }
    }

    private fun beginRecognition(token: Long, localeTag: String) {
        if (token != activeSessionToken) return

        clearTimers()
        currentLocale = localeTag
        _activeLocaleTag.value = localeTag
        _phase.value = SpeechRecognitionPhase.INITIALIZING
        _isListening.value = true

        try {
            // Always create a fresh recognizer instance to avoid ERROR_RECOGNIZER_BUSY on Android 12+
            destroyRecognizerInternal()
            val recognizer = createFreshRecognizer(token)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            }

            armReadyTimeout(token, localeTag)
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Android SpeechRecognizer ($localeTag)", e)
            finishSession(token)
            activeOnError?.invoke(
                "SpeechRecognizer initialization failed ($localeTag): ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    private fun createFreshRecognizer(token: Long): SpeechRecognizer {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer.setRecognitionListener(object : RecognitionListener {
            // Equivalent to onstart: recognition service is initialized and ready for speech
            override fun onReadyForSpeech(params: Bundle?) {
                if (token != activeSessionToken) return
                clearReadyTimeout()
                _isListening.value = true
                _phase.value = SpeechRecognitionPhase.READY
                Log.d(TAG, "SpeechRecognizer ready for speech (locale=$currentLocale)")
            }

            override fun onBeginningOfSpeech() {
                if (token != activeSessionToken) return
                clearReadyTimeout()
                _isListening.value = true
                _phase.value = SpeechRecognitionPhase.SPEECH_STARTED
                Log.d(TAG, "SpeechRecognizer detected speech onset")
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (token != activeSessionToken) return
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            // Equivalent to onend: user stopped speaking; waiting for final transcript from engine
            override fun onEndOfSpeech() {
                if (token != activeSessionToken) return
                clearReadyTimeout()
                _rmsLevel.value = 0f
                _phase.value = SpeechRecognitionPhase.FINALIZING
                armEndOfSpeechWatchdog(token)
                Log.d(TAG, "SpeechRecognizer onEndOfSpeech; awaiting final results")
            }

            // Equivalent to onerror + onnomatch (ERROR_NO_MATCH)
            override fun onError(error: Int) {
                if (token != activeSessionToken) return
                clearTimers()
                _rmsLevel.value = 0f

                if (resultDelivered) {
                    finishSession(token)
                    return
                }

                // If Urdu (ur-PK) or regional speech pack is missing, retry once in en-US
                if ((error == 12 || error == 13) && !retriedWithFallbackLocale && currentLocale != "en-US") {
                    retriedWithFallbackLocale = true
                    Log.w(TAG, "Locale $currentLocale unavailable (code=$error); retrying with en-US.")
                    beginRecognition(token, "en-US")
                    return
                }

                // Preserve already-recognized partial words if engine ends with NO_MATCH or TIMEOUT
                val salvaged = latestPartial.trim()
                if (salvaged.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    Log.i(TAG, "Recovering partial transcript on error=$error: \"$salvaged\"")
                    deliverFinal(token, salvaged)
                    return
                }

                val diagnosticMessage = mapSpeechError(error, currentLocale)
                Log.w(TAG, "SpeechRecognizer error ($error, locale=$currentLocale): $diagnosticMessage")
                finishSession(token)
                activeOnError?.invoke(diagnosticMessage)
            }

            // Equivalent to onresult: extract top non-blank recognized transcript
            override fun onResults(results: Bundle?) {
                if (token != activeSessionToken) return
                clearTimers()
                _rmsLevel.value = 0f
                if (resultDelivered) {
                    finishSession(token)
                    return
                }

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                    .ifBlank { latestPartial.trim() }

                if (best.isNotEmpty()) {
                    Log.d(TAG, "SpeechRecognizer final result ($currentLocale): \"$best\"")
                    deliverFinal(token, best)
                } else {
                    Log.w(TAG, "SpeechRecognizer onResults returned empty match list ($currentLocale)")
                    finishSession(token)
                    activeOnError?.invoke(
                        mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH, currentLocale)
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (token != activeSessionToken) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() }
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    latestPartial = partial
                    _partialTranscript.value = partial
                    activeOnPartial?.invoke(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        speechRecognizer = recognizer
        return recognizer
    }

    private fun armReadyTimeout(token: Long, localeTag: String) {
        clearReadyTimeout()
        val runnable = Runnable {
            if (token != activeSessionToken || resultDelivered) return@Runnable
            if (_phase.value == SpeechRecognitionPhase.INITIALIZING) {
                Log.w(TAG, "SpeechRecognizer did not become ready within ${READY_TIMEOUT_MS}ms ($localeTag)")
                finishSession(token)
                activeOnError?.invoke(
                    "Android SpeechRecognizer did not initialize in time ($localeTag). " +
                        "The preview emulator may lack Google Speech Services — try Gemini Audio Transcription in Settings."
                )
            }
        }
        readyTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, READY_TIMEOUT_MS)
    }

    private fun armEndOfSpeechWatchdog(token: Long) {
        clearEndOfSpeechWatchdog()
        val runnable = Runnable {
            if (token != activeSessionToken || resultDelivered) return@Runnable
            val salvaged = latestPartial.trim()
            if (salvaged.isNotEmpty()) {
                Log.w(TAG, "Final result timed out after onEndOfSpeech; delivering partial transcript.")
                deliverFinal(token, salvaged)
            } else {
                Log.w(TAG, "SpeechRecognizer stalled after onEndOfSpeech with no results.")
                finishSession(token)
                activeOnError?.invoke(
                    "Speech recognition timed out while finalizing ($currentLocale). " +
                        "No words were returned by the recognition service."
                )
            }
        }
        endOfSpeechWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, END_OF_SPEECH_WATCHDOG_MS)
    }

    private fun clearReadyTimeout() {
        readyTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        readyTimeoutRunnable = null
    }

    private fun clearEndOfSpeechWatchdog() {
        endOfSpeechWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        endOfSpeechWatchdogRunnable = null
    }

    private fun clearTimers() {
        clearReadyTimeout()
        clearEndOfSpeechWatchdog()
    }

    private fun deliverFinal(token: Long, transcript: String) {
        val cleaned = normalizeRecognizedTranscript(transcript, currentLanguageMode)
        if (cleaned.isEmpty()) {
            finishSession(token)
            activeOnError?.invoke(mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH, currentLocale))
            return
        }
        resultDelivered = true
        val callback = activeOnFinal
        finishSession(token)
        callback?.invoke(cleaned)
    }

    private fun finishSession(token: Long) {
        if (token != activeSessionToken) return
        clearTimers()
        isSessionActive = false
        _isListening.value = false
        _phase.value = SpeechRecognitionPhase.IDLE
        _rmsLevel.value = 0f
        _partialTranscript.value = ""
        latestPartial = ""
        destroyRecognizerInternal()
    }

    /** Stops microphone input and asks Android SpeechRecognizer to finalize and emit onResults. */
    fun stopListening() {
        mainHandler.post {
            if (!isSessionActive) return@post
            val token = activeSessionToken
            _rmsLevel.value = 0f
            _phase.value = SpeechRecognitionPhase.FINALIZING
            armEndOfSpeechWatchdog(token)
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
                val salvaged = latestPartial.trim()
                if (salvaged.isNotEmpty() && !resultDelivered) {
                    deliverFinal(token, salvaged)
                } else {
                    finishSession(token)
                }
            }
        }
    }

    /** Immediately aborts recognition without delivering any callbacks. */
    fun cancel() {
        mainHandler.post {
            activeSessionToken = sessionCounter.incrementAndGet()
            clearTimers()
            isSessionActive = false
            resultDelivered = false
            destroyRecognizerInternal()
            _isListening.value = false
            _phase.value = SpeechRecognitionPhase.IDLE
            _rmsLevel.value = 0f
            _partialTranscript.value = ""
            latestPartial = ""
        }
    }

    fun release() {
        mainHandler.post {
            activeSessionToken = sessionCounter.incrementAndGet()
            clearTimers()
            isSessionActive = false
            resultDelivered = false
            destroyRecognizerInternal()
            activeOnPartial = null
            activeOnFinal = null
            activeOnError = null
            _isListening.value = false
            _phase.value = SpeechRecognitionPhase.IDLE
            _rmsLevel.value = 0f
            _partialTranscript.value = ""
            latestPartial = ""
        }
    }

    private fun destroyRecognizerInternal() {
        val current = speechRecognizer ?: return
        speechRecognizer = null
        try {
            current.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling SpeechRecognizer", e)
        }
        try {
            current.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error destroying SpeechRecognizer", e)
        }
    }
}
