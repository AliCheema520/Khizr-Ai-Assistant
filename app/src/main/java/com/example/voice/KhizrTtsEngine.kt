package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.VoiceGender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "KhizrTtsEngine"

private enum class NativeTtsState {
    INITIALIZING,
    READY,
    UNAVAILABLE
}

private data class SpeechRequest(
    val utteranceId: String,
    val originalText: String,
    val sanitizedText: String,
    val languageMode: LanguageMode,
    val voiceOption: KhizrVoiceOption,
    val pitch: Float,
    val rate: Float
)

/**
 * Dual-voice neural speech controller for KHIZR:
 * 1. Primary: Gemini Male & Female prebuilt voices (`Algenib`, `Charon`, `Orus`, `Puck`,
 *    `Aoede`, `Kore`, `Zephyr`, `Despina`) via Firebase AI Logic TTS (`gemini-3.8-flash-tts` /
 *    `gemini-3.8-flash-lite-tts`), ensuring consistent English, Urdu (خِضر), and Roman Urdu output.
 * 2. Offline / Error Fallback: On-device Android [TextToSpeech] using Media stream (`USAGE_MEDIA`),
 *    strictly filtered to match the user's selected gender category — never simulating a female
 *    voice by pitch-shifting a male voice, and never silently changing the user's saved voice.
 * 3. Cancels any prior utterance before starting a new reply so playback never overlaps.
 */
class KhizrTtsEngine(
    context: Context,
    private val scope: CoroutineScope,
    private val onError: (String) -> Unit = {},
    private val onPlaybackFinished: () -> Unit = {}
) : TextToSpeech.OnInitListener {

    companion object {
        const val LABEL_GEMINI_ALGENIB = "Gemini Algenib"
        private const val FALLBACK_WAIT_TIMEOUT_MS = 3_000L
        private const val NATIVE_START_WATCHDOG_MS = 2_000L
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val geminiNeuralEngine = KhizrNeuralTtsFallback()

    private val stateLock = Any()
    private var tts: TextToSpeech? = null
    private var nativeState: NativeTtsState = NativeTtsState.INITIALIZING
    private var pendingFallbackRequest: SpeechRequest? = null
    private val voiceCache = mutableMapOf<String, Voice?>()

    @Volatile
    private var currentUtteranceId: String? = null

    @Volatile
    private var activeFallbackError: String? = null

    @Volatile
    private var nativeOnStartReceived: Boolean = false

    private var primaryTtsJob: Job? = null
    private var fallbackInitWaitJob: Job? = null
    private var nativeWatchdogJob: Job? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isPreparingSpeech = MutableStateFlow(false)
    val isPreparingSpeech: StateFlow<Boolean> = _isPreparingSpeech.asStateFlow()

    private val _speakingText = MutableStateFlow<String?>(null)
    val speakingText: StateFlow<String?> = _speakingText.asStateFlow()

    private val _activeVoiceName = MutableStateFlow(LABEL_GEMINI_ALGENIB)
    val activeVoiceName: StateFlow<String> = _activeVoiceName.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.w(TAG, "Android fallback TextToSpeech unavailable during init", e)
            nativeState = NativeTtsState.UNAVAILABLE
        }
    }

    fun warmUp(voiceOption: KhizrVoiceOption = KhizrVoiceCatalog.DEFAULT_VOICE) {
        scope.launch {
            geminiNeuralEngine.warmUp(voiceOption.id)
        }
    }

    override fun onInit(status: Int) {
        fallbackInitWaitJob?.cancel()
        fallbackInitWaitJob = null

        if (status == TextToSpeech.SUCCESS) {
            val engine: TextToSpeech
            val queuedFallback: SpeechRequest?
            synchronized(stateLock) {
                val current = tts ?: return
                engine = current
                queuedFallback = pendingFallbackRequest
                pendingFallbackRequest = null
            }

            try {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to set native fallback AudioAttributes", e)
            }

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId == currentUtteranceId) {
                        nativeOnStartReceived = true
                        nativeWatchdogJob?.cancel()
                        KhizrLatencyTracker.markEnd(LatencyStage.TTS_PLAYBACK_START)
                        _isPreparingSpeech.value = false
                        _isSpeaking.value = true
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null && utteranceId == currentUtteranceId) {
                        nativeWatchdogJob?.cancel()
                        finishPlayback(utteranceId)
                    }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (utteranceId != null && utteranceId == currentUtteranceId) {
                        nativeWatchdogJob?.cancel()
                        finishPlayback(utteranceId)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleFallbackUtteranceFailure(utteranceId, -1)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleFallbackUtteranceFailure(utteranceId, errorCode)
                }
            })

            val hasInstalledNativeVoice = probeNativeAvailability(engine)
            synchronized(stateLock) {
                nativeState = if (hasInstalledNativeVoice) NativeTtsState.READY else NativeTtsState.UNAVAILABLE
            }

            if (queuedFallback != null && queuedFallback.utteranceId == currentUtteranceId) {
                dispatchAndroidFallback(queuedFallback, activeFallbackError)
            }
        } else {
            val queuedFallback: SpeechRequest?
            synchronized(stateLock) {
                nativeState = NativeTtsState.UNAVAILABLE
                queuedFallback = pendingFallbackRequest
                pendingFallbackRequest = null
            }
            Log.w(TAG, "Android fallback TextToSpeech init failed (status=$status)")

            if (queuedFallback != null && queuedFallback.utteranceId == currentUtteranceId) {
                val primaryErr = activeFallbackError ?: "Speech synthesis is unavailable."
                finishPlayback(queuedFallback.utteranceId)
                onError(
                    "Gemini ${queuedFallback.voiceOption.displayName} failed ($primaryErr) and Android fallback TTS is unavailable."
                )
            }
        }
    }

    /**
     * Speaks [text] cleanly in the user's selected [voiceOption]:
     * - Stops any currently playing speech immediately to prevent overlap
     * - Uses genuine Gemini voice models (`Algenib`, `Charon`, `Orus`, `Puck`, `Aoede`, `Kore`, `Zephyr`, `Despina`)
     * - Only uses an offline Android [TextToSpeech] fallback of the SAME gender category when Gemini fails;
     *   never pitch-shifts a male voice to imitate a female voice.
     */
    fun speak(
        text: String,
        languageMode: LanguageMode,
        pitch: Float,
        rate: Float,
        voiceOption: KhizrVoiceOption = KhizrVoiceCatalog.DEFAULT_VOICE,
        userInitiated: Boolean = false
    ) {
        if (text.isBlank()) return

        val sanitized = sanitizeForSpeech(text)
        if (sanitized.isEmpty()) return

        // Stop any previous speech immediately to guarantee zero overlap
        stopInternal()

        if (userInitiated && isMediaVolumeMuted()) {
            onError("Device media volume is muted. Turn up volume to hear KHIZR.")
        }

        val utteranceId = UUID.randomUUID().toString()
        val request = SpeechRequest(
            utteranceId = utteranceId,
            originalText = text,
            sanitizedText = sanitized,
            languageMode = languageMode,
            voiceOption = voiceOption,
            pitch = pitch.coerceIn(0.55f, 1.20f),
            rate = rate.coerceIn(0.70f, 1.30f)
        )

        currentUtteranceId = utteranceId
        activeFallbackError = null
        _speakingText.value = text
        _activeVoiceName.value = formatGeminiVoiceLabel(voiceOption)
        _isPreparingSpeech.value = true
        _isSpeaking.value = false
        KhizrLatencyTracker.markStart(LatencyStage.TTS_PLAYBACK_START)

        runGeminiVoicePrimary(request)
    }

    fun isAudioActive(): Boolean = _isSpeaking.value || _isPreparingSpeech.value

    fun stop() {
        stopInternal()
    }

    fun release() {
        stopInternal()
        val engine: TextToSpeech?
        synchronized(stateLock) {
            pendingFallbackRequest = null
            nativeState = NativeTtsState.UNAVAILABLE
            voiceCache.clear()
            engine = tts
            tts = null
        }
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to shutdown fallback TextToSpeech", e)
        }
    }

    private fun stopInternal() {
        primaryTtsJob?.cancel()
        primaryTtsJob = null
        fallbackInitWaitJob?.cancel()
        fallbackInitWaitJob = null
        nativeWatchdogJob?.cancel()
        nativeWatchdogJob = null

        val engine: TextToSpeech?
        synchronized(stateLock) {
            pendingFallbackRequest = null
            engine = tts
        }

        currentUtteranceId = null
        activeFallbackError = null
        nativeOnStartReceived = false

        try {
            engine?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to stop fallback TextToSpeech", e)
        }
        geminiNeuralEngine.stopPlayback()
        abandonAudioFocus()

        _isPreparingSpeech.value = false
        _isSpeaking.value = false
        _speakingText.value = null
    }

    private fun runGeminiVoicePrimary(request: SpeechRequest) {
        if (currentUtteranceId != request.utteranceId) return

        val voiceLabel = formatGeminiVoiceLabel(request.voiceOption)
        primaryTtsJob?.cancel()
        primaryTtsJob = scope.launch {
            _isPreparingSpeech.value = true
            _isSpeaking.value = false
            _speakingText.value = request.originalText
            _activeVoiceName.value = voiceLabel
            requestAudioFocus()

            var playbackStarted = false
            try {
                geminiNeuralEngine.synthesizeAndPlay(
                    text = request.sanitizedText,
                    languageMode = request.languageMode,
                    speechRate = request.rate,
                    voiceOption = request.voiceOption,
                    onPlaybackStarted = {
                        if (currentUtteranceId == request.utteranceId) {
                            playbackStarted = true
                            KhizrLatencyTracker.markEnd(LatencyStage.TTS_PLAYBACK_START)
                            _activeVoiceName.value = voiceLabel
                            _isPreparingSpeech.value = false
                            _isSpeaking.value = true
                        }
                    }
                )
                if (currentUtteranceId == request.utteranceId) {
                    finishPlayback(request.utteranceId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$voiceLabel synthesis failed; checking gender-matched Android fallback TTS", e)
                if (currentUtteranceId != request.utteranceId) return@launch

                val reason = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "$voiceLabel voice could not be reached"
                if (playbackStarted) {
                    finishPlayback(request.utteranceId)
                    onError("${request.voiceOption.displayName} playback interrupted: $reason")
                } else {
                    triggerAndroidFallback(request, reason)
                }
            }
        }
    }

    private fun triggerAndroidFallback(request: SpeechRequest, primaryFailureReason: String) {
        if (currentUtteranceId != request.utteranceId) return
        activeFallbackError = primaryFailureReason

        val snapshot: NativeTtsState
        synchronized(stateLock) {
            snapshot = nativeState
            if (snapshot == NativeTtsState.INITIALIZING) {
                pendingFallbackRequest = request
            }
        }

        when (snapshot) {
            NativeTtsState.READY -> dispatchAndroidFallback(request, primaryFailureReason)
            NativeTtsState.UNAVAILABLE -> {
                finishPlayback(request.utteranceId)
                onError("Gemini ${request.voiceOption.displayName} failed ($primaryFailureReason) and offline fallback TTS is unavailable.")
            }
            NativeTtsState.INITIALIZING -> {
                fallbackInitWaitJob?.cancel()
                fallbackInitWaitJob = scope.launch {
                    delay(FALLBACK_WAIT_TIMEOUT_MS)
                    val timedOutReq: SpeechRequest?
                    synchronized(stateLock) {
                        if (nativeState == NativeTtsState.INITIALIZING) {
                            nativeState = NativeTtsState.UNAVAILABLE
                            timedOutReq = pendingFallbackRequest
                            pendingFallbackRequest = null
                        } else {
                            timedOutReq = null
                        }
                    }
                    if (timedOutReq != null && timedOutReq.utteranceId == currentUtteranceId) {
                        finishPlayback(timedOutReq.utteranceId)
                        onError("Gemini ${timedOutReq.voiceOption.displayName} failed ($primaryFailureReason) and offline fallback TTS timed out.")
                    }
                }
            }
        }
    }

    private fun dispatchAndroidFallback(request: SpeechRequest, primaryFailureReason: String?) {
        val engine = synchronized(stateLock) { tts }
        if (engine == null) {
            finishPlayback(request.utteranceId)
            onError(
                "Gemini ${request.voiceOption.displayName} failed (${primaryFailureReason ?: "unavailable"}) and offline fallback TTS is unavailable."
            )
            return
        }

        val containsUrduScript = containsUrduScript(request.sanitizedText)
        val requiresUrduVoice = containsUrduScript || request.languageMode == LanguageMode.URDU

        val targetLocale = if (requiresUrduVoice) {
            Locale.forLanguageTag("ur-PK")
        } else {
            Locale.UK
        }

        val fallbackLabel = configureFallbackVoice(
            engine = engine,
            preferredLocale = targetLocale,
            requestedGender = request.voiceOption.gender,
            strictLanguageMatch = requiresUrduVoice
        )

        if (fallbackLabel == null) {
            finishPlayback(request.utteranceId)
            val genderLower = request.voiceOption.gender.displayName.lowercase(Locale.ROOT)
            val langHint = if (requiresUrduVoice) {
                "No genuine $genderLower Urdu offline voice pack is installed on this device"
            } else {
                "No genuine $genderLower offline voice pack is installed on this device"
            }
            onError(
                "Gemini ${request.voiceOption.displayName} unavailable (${primaryFailureReason ?: "offline"}) and $langHint."
            )
            return
        }

        val fallbackSpokenText = KhizrPronunciation.formatForAndroidFallbackTts(
            text = request.sanitizedText,
            languageMode = request.languageMode,
            forUrduVoice = requiresUrduVoice
        )

        _activeVoiceName.value = fallbackLabel
        requestAudioFocus()
        nativeOnStartReceived = false

        // Strictly preserve natural pitch for female fallback voices — never pitch-shift to simulate gender.
        val appliedPitch = if (request.voiceOption.gender == VoiceGender.FEMALE) {
            1.0f
        } else {
            request.pitch.coerceIn(0.65f, 1.05f)
        }
        engine.setPitch(appliedPitch)
        engine.setSpeechRate(request.rate)

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, request.utteranceId)
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        val result = try {
            engine.speak(fallbackSpokenText, TextToSpeech.QUEUE_FLUSH, params, request.utteranceId)
        } catch (e: Exception) {
            Log.e(TAG, "Android fallback TextToSpeech.speak threw exception", e)
            TextToSpeech.ERROR
        }

        if (result != TextToSpeech.SUCCESS) {
            finishPlayback(request.utteranceId)
            onError(
                "Gemini ${request.voiceOption.displayName} failed (${primaryFailureReason ?: "unavailable"}) and offline fallback TTS returned an error."
            )
            return
        }

        nativeWatchdogJob?.cancel()
        nativeWatchdogJob = scope.launch {
            delay(NATIVE_START_WATCHDOG_MS)
            if (currentUtteranceId == request.utteranceId && !nativeOnStartReceived) {
                Log.w(TAG, "Android fallback TTS did not start within ${NATIVE_START_WATCHDOG_MS}ms")
                try {
                    engine.stop()
                } catch (_: Exception) {
                }
                finishPlayback(request.utteranceId)
                onError(
                    "Gemini ${request.voiceOption.displayName} failed (${primaryFailureReason ?: "unavailable"}) and offline fallback TTS produced no audio."
                )
            }
        }
    }

    private fun handleFallbackUtteranceFailure(utteranceId: String?, errorCode: Int) {
        if (utteranceId == null || utteranceId != currentUtteranceId) return
        nativeWatchdogJob?.cancel()
        val primaryReason = activeFallbackError ?: "unavailable"
        finishPlayback(utteranceId)
        onError("Gemini voice failed ($primaryReason) and offline fallback TTS errored (code=$errorCode).")
    }

    private fun finishPlayback(utteranceId: String) {
        if (currentUtteranceId == utteranceId) {
            currentUtteranceId = null
            activeFallbackError = null
            nativeOnStartReceived = false
            _isPreparingSpeech.value = false
            _isSpeaking.value = false
            _speakingText.value = null
            abandonAudioFocus()
            onPlaybackFinished()
        }
    }

    private fun probeNativeAvailability(engine: TextToSpeech): Boolean {
        return try {
            val installedVoices = getInstalledVoices(engine)
            if (installedVoices.isNotEmpty()) {
                true
            } else {
                listOf(Locale.UK, Locale.US, Locale.getDefault()).any { loc ->
                    engine.setLanguage(loc) >= TextToSpeech.LANG_AVAILABLE
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed probing Android fallback TTS voices", e)
            false
        }
    }

    private fun configureFallbackVoice(
        engine: TextToSpeech,
        preferredLocale: Locale,
        requestedGender: VoiceGender,
        strictLanguageMatch: Boolean
    ): String? {
        val cacheKey = "${preferredLocale.toLanguageTag()}:$strictLanguageMatch:${requestedGender.code}"
        try {
            val cached = synchronized(stateLock) {
                if (voiceCache.containsKey(cacheKey)) Pair(true, voiceCache[cacheKey]) else Pair(false, null)
            }

            val bestVoice: Voice? = if (cached.first) {
                cached.second
            } else {
                val installedVoices = getInstalledVoices(engine)
                val sameLanguage = installedVoices.filter { voice ->
                    voice.locale.language.equals(preferredLocale.language, ignoreCase = true)
                }
                val languagePool = when {
                    sameLanguage.isNotEmpty() -> sameLanguage
                    strictLanguageMatch -> emptyList()
                    else -> installedVoices.filter { it.locale.language.equals("en", ignoreCase = true) }
                        .ifEmpty { installedVoices }
                }

                // Strictly enforce matching voice gender: never substitute opposite-gender voices.
                val genderMatchedPool = selectMatchingGenderVoices(
                    voices = languagePool,
                    requestedGender = requestedGender
                )

                val resolved = genderMatchedPool
                    .sortedWith(
                        compareBy<Voice> { it.isNetworkConnectionRequired }
                            .thenByDescending { it.locale.country.equals(preferredLocale.country, ignoreCase = true) }
                            .thenByDescending { it.quality }
                    )
                    .firstOrNull()

                synchronized(stateLock) {
                    voiceCache[cacheKey] = resolved
                }
                resolved
            }

            if (bestVoice != null && engine.setVoice(bestVoice) == TextToSpeech.SUCCESS) {
                return formatFallbackVoiceLabel(bestVoice.locale.toLanguageTag(), requestedGender)
            }
            return null
        } catch (e: Exception) {
            Log.w(TAG, "Fallback voice configuration failed for ${preferredLocale.toLanguageTag()} ($requestedGender)", e)
            return null
        }
    }

    private fun selectMatchingGenderVoices(
        voices: List<Voice>,
        requestedGender: VoiceGender
    ): List<Voice> {
        return voices.filter { voice ->
            classifyVoiceGender(voice.name) == requestedGender
        }
    }

    private fun getInstalledVoices(engine: TextToSpeech): List<Voice> {
        return try {
            engine.voices.orEmpty().filter { voice ->
                val features = voice.features.orEmpty()
                !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query TextToSpeech.voices", e)
            emptyList()
        }
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal audio focus request error", e)
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    private fun isMediaVolumeMuted(): Boolean {
        val am = audioManager ?: return false
        return try {
            am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        } catch (_: Exception) {
            false
        }
    }

    internal fun sanitizeForSpeech(text: String): String {
        val maxLen = (TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(3500) - 50).coerceAtLeast(500)
        return text
            .replace(Regex("[*_`#>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLen)
    }

    internal fun containsUrduScript(text: String): Boolean {
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    }

    internal fun classifyVoiceGender(voiceName: String): VoiceGender? {
        return when {
            isLikelyFemaleVoice(voiceName) -> VoiceGender.FEMALE
            isLikelyMaleVoice(voiceName) -> VoiceGender.MALE
            else -> null
        }
    }

    internal fun isLikelyFemaleVoice(voiceName: String): Boolean {
        val lower = voiceName.lowercase(Locale.ROOT)
        return lower.contains("female") ||
            lower.contains("-f-") ||
            lower.contains("sfg") ||
            lower.contains("tpf") ||
            lower.contains("tpc") ||
            lower.contains("iol") ||
            lower.contains("gba") ||
            lower.contains("gbc") ||
            lower.contains("gbg") ||
            lower.contains("urf") ||
            lower.contains("samantha") ||
            lower.contains("karen") ||
            lower.contains("victoria") ||
            lower.contains("moira") ||
            lower.contains("tessa") ||
            lower.contains("fiona") ||
            lower.contains("serena") ||
            lower.contains("veena") ||
            lower.contains("lekha") ||
            lower.endsWith("-f") ||
            lower.endsWith("-a") ||
            lower.endsWith("-c")
    }

    internal fun isLikelyMaleVoice(voiceName: String): Boolean {
        val lower = voiceName.lowercase(Locale.ROOT)
        if (lower.contains("female")) return false
        return lower.contains("male") ||
            lower.contains("-m-") ||
            lower.contains("gbb") ||
            lower.contains("gbd") ||
            lower.contains("rjs") ||
            lower.contains("iom") ||
            lower.contains("tpd") ||
            lower.contains("urm") ||
            lower.endsWith("-b") ||
            lower.endsWith("-d")
    }

    internal fun formatGeminiVoiceLabel(voiceOption: KhizrVoiceOption): String {
        return if (voiceOption.id.equals(KhizrVoiceCatalog.DEFAULT_VOICE_ID, ignoreCase = true)) {
            LABEL_GEMINI_ALGENIB
        } else {
            "Gemini ${voiceOption.displayName}"
        }
    }

    internal fun formatFallbackVoiceLabel(
        localeTag: String,
        gender: VoiceGender = VoiceGender.MALE
    ): String {
        return "Offline ${gender.displayName} Voice • $localeTag"
    }
}
