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
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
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
 * High-speed native Android SpeechRecognizer controller for KHIZR.
 * - Executes all SpeechRecognizer lifecycle calls strictly on the Main Looper
 * - Normalizes unsupported regional locales (such as en-PK) to en-US so initialization never stalls
 * - Reuses warm SpeechRecognizer instances across turns and pre-warms binder connection
 * - Automatically recreates and retries once if an OEM recognizer reports ERROR_RECOGNIZER_BUSY
 * - Supports English (en-US), Urdu (ur-PK with en-US fallback), and Roman Urdu (en-US)
 * - Records mic initialization & speech recognition latency via KhizrLatencyTracker
 */
class KhizrSpeechRecognizer(private val context: Context) {

    companion object {
        internal const val END_OF_SPEECH_WATCHDOG_MS = 1_900L
        internal const val END_OF_SPEECH_FRAGMENT_WATCHDOG_MS = 3_200L
        internal const val READY_TIMEOUT_MS = 3_000L
        internal const val MIN_SPEECH_INPUT_MS = 700L
        internal const val COMPLETE_SILENCE_MS = 950L
        internal const val POSSIBLE_SILENCE_MS = 750L

        private val SUPPORTED_EN_LOCALES = setOf("en-US", "en-GB", "en-AU", "en-CA", "en-IN")

        internal fun resolveLocaleTag(languageMode: LanguageMode): String = when (languageMode) {
            LanguageMode.AUTO -> {
                val sysLocale = Locale.getDefault()
                val lang = sysLocale.language.lowercase(Locale.ROOT)
                when {
                    lang == "ur" -> "ur-PK"
                    lang == "en" -> {
                        val tag = sysLocale.toLanguageTag()
                        if (tag in SUPPORTED_EN_LOCALES) tag else "en-US"
                    }
                    else -> "en-US"
                }
            }
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.ROMAN_URDU -> "en-US"
            LanguageMode.URDU -> "ur-PK"
        }

        private val BRAND_HOMOPHONE_REGEX = Regex("(?i)\\b(?:khizar|khizer|khezer|khezr|khidr|khedar|kizar|khijar|hizar)\\b")
        private val GREETING_KIDHAR_REGEX = Regex(
            "(?i)(^|(?:hello|hi|hey|ok|okay|salam|salaam|assalam[-\\s]?o[-\\s]?alaikum|assalamualaikum|aoa|dear|yaar|suno|sunno|aey|ae|bhai|janab)[,\\s]+)kidhar\\b"
        )
        private val DEVANAGARI_KHIZR_REGEX = Regex("खिज[़]?र")
        private val URDU_SCRIPT_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F]")
        private val LATIN_ALPHA_REGEX = Regex("[A-Za-z]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        internal fun normalizeRecognizedTranscript(
            transcript: String,
            languageMode: LanguageMode
        ): String {
            val trimmed = transcript.trim().replace(MULTI_SPACE_REGEX, " ")
            if (trimmed.isEmpty()) return ""
            val replacement = if (languageMode == LanguageMode.URDU) "خِضر" else "KHIZR"
            return trimmed
                .replace(BRAND_HOMOPHONE_REGEX, replacement)
                .replace(GREETING_KIDHAR_REGEX) { match -> "${match.groupValues[1]}$replacement" }
                .replace(DEVANAGARI_KHIZR_REGEX, replacement)
        }

        /**
         * Ranks Android SpeechRecognizer hypotheses to prefer script-aligned, richer,
         * and wake-word-clean transcripts over noisy single-word guesses.
         */
        internal fun selectBestRecognitionMatch(
            matches: List<String>,
            languageMode: LanguageMode
        ): String {
            val candidates = matches.map { it.trim() }.filter { it.isNotEmpty() }
            if (candidates.isEmpty()) return ""
            if (candidates.size == 1) return candidates.first()

            return candidates.withIndex().maxByOrNull { (index, text) ->
                var score = (candidates.size - index) * 4 // Preserve slight preference for top OS hypothesis
                val wordCount = text.split(MULTI_SPACE_REGEX).count { it.isNotBlank() }
                score += wordCount.coerceAtMost(10) * 2
                val hasUrdu = URDU_SCRIPT_REGEX.containsMatchIn(text)
                val hasLatin = LATIN_ALPHA_REGEX.containsMatchIn(text)
                when (languageMode) {
                    LanguageMode.URDU -> if (hasUrdu) score += 12
                    LanguageMode.ENGLISH, LanguageMode.ROMAN_URDU -> if (hasLatin && !hasUrdu) score += 12
                    LanguageMode.AUTO -> if (hasUrdu || hasLatin) score += 2
                }
                if (BRAND_HOMOPHONE_REGEX.containsMatchIn(text) ||
                    text.contains("khizr", ignoreCase = true) ||
                    text.contains("خضر") ||
                    text.contains("خِضر")
                ) {
                    score += 5
                }
                score
            }?.value.orEmpty()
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
    private var needsRecreateRecognizer: Boolean = true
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
    private var retriedAfterBusy: Boolean = false
    private var retriedAfterAudioError: Boolean = false
    private var resultDelivered: Boolean = false
    private var currentLocale: String = "en-US"
    private var currentLanguageMode: LanguageMode = LanguageMode.AUTO

    private var readyTimeoutRunnable: Runnable? = null
    private var endOfSpeechWatchdogRunnable: Runnable? = null

    private var activeCompleteSilenceMs: Long = COMPLETE_SILENCE_MS
    private var activePossibleSilenceMs: Long = POSSIBLE_SILENCE_MS
    private var activeMinSpeechMs: Long = MIN_SPEECH_INPUT_MS

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Pre-binds Android's RecognitionService binder on the Main Looper so the first mic tap starts immediately.
     */
    fun warmUp() {
        mainHandler.post {
            if (isSessionActive || speechRecognizer != null || !isAvailable()) return@post
            runCatching {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                needsRecreateRecognizer = false
                Log.d(TAG, "SpeechRecognizer pre-warmed.")
            }.onFailure {
                needsRecreateRecognizer = true
            }
        }
    }

    fun startListening(
        languageMode: LanguageMode,
        completeSilenceMs: Long = COMPLETE_SILENCE_MS,
        possibleSilenceMs: Long = POSSIBLE_SILENCE_MS,
        minSpeechMs: Long = MIN_SPEECH_INPUT_MS,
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
            activeCompleteSilenceMs = completeSilenceMs.coerceIn(700L, 4_000L)
            activePossibleSilenceMs = possibleSilenceMs.coerceIn(500L, 3_000L)
            activeMinSpeechMs = minSpeechMs.coerceIn(400L, 2_500L)
            retriedWithFallbackLocale = false
            retriedAfterBusy = false
            retriedAfterAudioError = false
            resultDelivered = false
            currentLanguageMode = languageMode
            latestPartial = ""
            _partialTranscript.value = ""
            _rmsLevel.value = 0f

            val localeTag = resolveLocaleTag(languageMode)
            KhizrLatencyTracker.markStart(LatencyStage.MIC_INITIALIZATION)
            beginRecognition(token, localeTag, forceFresh = needsRecreateRecognizer)
        }
    }

    private fun beginRecognition(token: Long, localeTag: String, forceFresh: Boolean) {
        if (token != activeSessionToken) return

        clearTimers()
        if (currentLocale != localeTag) {
            needsRecreateRecognizer = true
        }
        currentLocale = localeTag
        _activeLocaleTag.value = localeTag
        _phase.value = SpeechRecognitionPhase.INITIALIZING
        _isListening.value = true

        try {
            if (forceFresh || needsRecreateRecognizer || speechRecognizer == null) {
                destroyRecognizerInternal()
            }
            val recognizer = obtainRecognizer(token)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, activeMinSpeechMs)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, activeCompleteSilenceMs)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, activePossibleSilenceMs)
            }

            armReadyTimeout(token, localeTag)
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Android SpeechRecognizer ($localeTag)", e)
            needsRecreateRecognizer = true
            finishSession(token, destroyRecognizer = true)
            activeOnError?.invoke(
                "SpeechRecognizer initialization failed ($localeTag): ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    private fun obtainRecognizer(token: Long): SpeechRecognizer {
        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(context.applicationContext).also {
            speechRecognizer = it
        }
        needsRecreateRecognizer = false
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (token != activeSessionToken) return
                clearReadyTimeout()
                KhizrLatencyTracker.markEnd(LatencyStage.MIC_INITIALIZATION)
                KhizrLatencyTracker.markStart(LatencyStage.SPEECH_RECOGNITION)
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

            override fun onEndOfSpeech() {
                if (token != activeSessionToken) return
                clearReadyTimeout()
                _rmsLevel.value = 0f
                _phase.value = SpeechRecognitionPhase.FINALIZING
                armEndOfSpeechWatchdog(token)
                Log.d(TAG, "SpeechRecognizer onEndOfSpeech; awaiting final results")
            }

            override fun onError(error: Int) {
                if (token != activeSessionToken) return
                clearTimers()
                _rmsLevel.value = 0f

                if (resultDelivered) {
                    finishSession(token, destroyRecognizer = false)
                    return
                }

                // Recover once from transient ERROR_AUDIO (common right after TTS releases audio focus)
                if (error == SpeechRecognizer.ERROR_AUDIO &&
                    !retriedAfterAudioError &&
                    latestPartial.isBlank()
                ) {
                    retriedAfterAudioError = true
                    needsRecreateRecognizer = true
                    Log.w(TAG, "SpeechRecognizer transient ERROR_AUDIO; recreating cleanly and retrying once.")
                    mainHandler.postDelayed({
                        if (token == activeSessionToken && !resultDelivered) {
                            beginRecognition(token, currentLocale, forceFresh = true)
                        }
                    }, 150L)
                    return
                }

                // Recover automatically from busy/stale binder state once with a fresh instance
                if ((error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT) && !retriedAfterBusy
                ) {
                    retriedAfterBusy = true
                    needsRecreateRecognizer = true
                    Log.w(TAG, "SpeechRecognizer busy/client error=$error; recreating cleanly and retrying.")
                    mainHandler.postDelayed({
                        if (token == activeSessionToken && !resultDelivered) {
                            beginRecognition(token, currentLocale, forceFresh = true)
                        }
                    }, 120L)
                    return
                }

                // If Urdu (ur-PK) or regional speech pack is missing, retry once in en-US
                if ((error == 12 || error == 13) && !retriedWithFallbackLocale && currentLocale != "en-US") {
                    retriedWithFallbackLocale = true
                    needsRecreateRecognizer = true
                    Log.w(TAG, "Locale $currentLocale unavailable (code=$error); retrying with en-US.")
                    beginRecognition(token, "en-US", forceFresh = true)
                    return
                }

                val salvaged = latestPartial.trim()
                if (salvaged.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
                ) {
                    Log.i(TAG, "Recovering partial transcript on error=$error (len=${salvaged.length})")
                    deliverFinal(token, salvaged)
                    return
                }

                val fatalError = error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (fatalError) {
                    needsRecreateRecognizer = true
                }

                val diagnosticMessage = mapSpeechError(error, currentLocale)
                Log.w(TAG, "SpeechRecognizer error ($error, locale=$currentLocale): $diagnosticMessage")
                finishSession(token, destroyRecognizer = fatalError)
                activeOnError?.invoke(diagnosticMessage)
            }

            override fun onResults(results: Bundle?) {
                if (token != activeSessionToken) return
                clearTimers()
                _rmsLevel.value = 0f
                if (resultDelivered) {
                    finishSession(token, destroyRecognizer = false)
                    return
                }

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val best = selectBestRecognitionMatch(matches, currentLanguageMode)
                    .ifBlank { latestPartial.trim() }

                if (best.isNotEmpty()) {
                    Log.d(TAG, "SpeechRecognizer final result ($currentLocale, len=${best.length})")
                    deliverFinal(token, best)
                } else {
                    Log.w(TAG, "SpeechRecognizer onResults returned empty match list ($currentLocale)")
                    finishSession(token, destroyRecognizer = false)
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
        return recognizer
    }

    private fun armReadyTimeout(token: Long, localeTag: String) {
        clearReadyTimeout()
        val runnable = Runnable {
            if (token != activeSessionToken || resultDelivered) return@Runnable
            if (_phase.value == SpeechRecognitionPhase.INITIALIZING) {
                Log.w(TAG, "SpeechRecognizer did not become ready within ${READY_TIMEOUT_MS}ms ($localeTag)")
                needsRecreateRecognizer = true
                finishSession(token, destroyRecognizer = true)
                activeOnError?.invoke(
                    "Android SpeechRecognizer did not initialize in time ($localeTag). " +
                        "Check Google Speech Services or switch to Gemini Audio Transcription in Settings."
                )
            }
        }
        readyTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, READY_TIMEOUT_MS)
    }

    private fun armEndOfSpeechWatchdog(token: Long) {
        clearEndOfSpeechWatchdog()
        val completeness = KhizrAlwaysActivePolicy.evaluateTrailingCommand(latestPartial)
        val timeoutMs = if (completeness == TrailingCommandCompleteness.INCOMPLETE_FRAGMENT) {
            END_OF_SPEECH_FRAGMENT_WATCHDOG_MS
        } else {
            END_OF_SPEECH_WATCHDOG_MS
        }
        val runnable = Runnable {
            if (token != activeSessionToken || resultDelivered) return@Runnable
            val salvaged = latestPartial.trim()
            if (salvaged.isNotEmpty()) {
                Log.w(TAG, "Final result timed out after onEndOfSpeech; delivering partial transcript.")
                deliverFinal(token, salvaged)
            } else {
                Log.w(TAG, "SpeechRecognizer stalled after onEndOfSpeech with no results.")
                needsRecreateRecognizer = true
                finishSession(token, destroyRecognizer = true)
                activeOnError?.invoke(
                    "Speech recognition timed out while finalizing ($currentLocale). " +
                        "No words were returned by the recognition service."
                )
            }
        }
        endOfSpeechWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, timeoutMs)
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
            finishSession(token, destroyRecognizer = false)
            activeOnError?.invoke(mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH, currentLocale))
            return
        }
        KhizrLatencyTracker.markEnd(LatencyStage.SPEECH_RECOGNITION)
        resultDelivered = true
        val callback = activeOnFinal
        finishSession(token, destroyRecognizer = false)
        callback?.invoke(cleaned)
    }

    private fun finishSession(token: Long, destroyRecognizer: Boolean) {
        if (token != activeSessionToken) return
        clearTimers()
        isSessionActive = false
        _isListening.value = false
        _phase.value = SpeechRecognitionPhase.IDLE
        _rmsLevel.value = 0f
        _partialTranscript.value = ""
        latestPartial = ""
        if (destroyRecognizer) {
            destroyRecognizerInternal()
        }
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
                    needsRecreateRecognizer = true
                    finishSession(token, destroyRecognizer = true)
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
            needsRecreateRecognizer = true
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
            needsRecreateRecognizer = true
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
