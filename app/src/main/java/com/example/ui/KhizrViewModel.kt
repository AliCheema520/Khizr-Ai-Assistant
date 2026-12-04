package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.KhizrAiRepository
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrDatabase
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.AssistantStatus
import com.example.model.KhizrTab
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.VoiceInputEngine
import com.example.voice.AudioCaptureResult
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine
import com.example.voice.SpeechRecognitionPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "KhizrViewModel"

data class KhizrUiState(
    val selectedTab: KhizrTab = KhizrTab.VOICE,
    val status: AssistantStatus = AssistantStatus.STANDBY,
    val rmsLevel: Float = 0f,
    val micSignalActive: Boolean = false,
    val recordingSeconds: Int = 0,
    val recognitionStatusText: String = "",
    val partialTranscript: String = "",
    val lastUserUtterance: String = "",
    val streamingReply: String = "",
    val activeSessionId: Long? = null,
    val messages: List<ChatMessageEntity> = emptyList(),
    val sessions: List<ConversationSessionEntity> = emptyList(),
    val preferences: KhizrUserPreferences = KhizrUserPreferences(),
    val activeVoiceName: String = KhizrTtsEngine.LABEL_GEMINI_ALGENIB,
    val isListening: Boolean = false,
    val isTranscribing: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPreparingSpeech: Boolean = false,
    val speakingText: String? = null,
    val isGenerating: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isSpeechAvailable: Boolean = true,
    val errorMessage: String? = null
) {
    val latestAssistantReply: String
        get() = streamingReply.ifBlank {
            messages.lastOrNull { !it.isUser }?.content.orEmpty()
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class KhizrViewModel(application: Application) : AndroidViewModel(application) {

    private val database = KhizrDatabase.getInstance(application)
    private val historyRepo = KhizrHistoryRepository(database.khizrDao())
    private val prefsRepo = KhizrPreferencesRepository(application)
    private val aiRepo = KhizrAiRepository()
    private val audioRecorder = KhizrAudioRecorder()
    private val speechRecognizer = KhizrSpeechRecognizer(application)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val ttsEngine = KhizrTtsEngine(
        context = application,
        scope = viewModelScope,
        onError = { message -> errorMessage.value = message }
    )

    private val selectedTab = MutableStateFlow(KhizrTab.VOICE)
    private val activeSessionId = MutableStateFlow<Long?>(null)
    private val streamingReply = MutableStateFlow("")
    private val lastUserUtterance = MutableStateFlow("")
    private val isGenerating = MutableStateFlow(false)
    private val isTranscribing = MutableStateFlow(false)
    private val hasMicPermission = MutableStateFlow(false)

    private var activeGenerationJob: Job? = null
    private var activeTranscriptionJob: Job? = null
    private var voiceStartJob: Job? = null

    private val activeMessages = activeSessionId.flatMapLatest { sessionId ->
        if (sessionId == null) flowOf(emptyList()) else historyRepo.observeMessages(sessionId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val allSessions = historyRepo.sessions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val preferences = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = KhizrUserPreferences()
    )

    private data class CoreSlice(
        val tab: KhizrTab,
        val sessionId: Long?,
        val messages: List<ChatMessageEntity>,
        val sessions: List<ConversationSessionEntity>,
        val prefs: KhizrUserPreferences
    )

    private data class AudioSlice(
        val isRecording: Boolean,
        val recorderRms: Float,
        val micSignalActive: Boolean,
        val recordingSeconds: Int
    )

    private data class SpeechSlice(
        val isSpeechListening: Boolean,
        val phase: SpeechRecognitionPhase,
        val speechRms: Float,
        val partialTranscript: String,
        val activeLocaleTag: String
    )

    private data class TtsSlice(
        val isSpeaking: Boolean,
        val isPreparingSpeech: Boolean,
        val speakingText: String?,
        val activeVoiceName: String
    )

    private data class GenerationSlice(
        val streamingReply: String,
        val lastUserUtterance: String,
        val isGenerating: Boolean,
        val isTranscribing: Boolean
    )

    private data class InferenceSlice(
        val streamingReply: String,
        val lastUserUtterance: String,
        val isGenerating: Boolean,
        val isTranscribing: Boolean,
        val hasMicPermission: Boolean,
        val errorMessage: String?
    )

    private val coreSlice = combine(
        selectedTab,
        activeSessionId,
        activeMessages,
        allSessions,
        preferences,
        ::CoreSlice
    )

    private val audioSlice = combine(
        audioRecorder.isRecording,
        audioRecorder.rmsLevel,
        audioRecorder.micSignalActive,
        audioRecorder.recordingSeconds,
        ::AudioSlice
    )

    private val speechSlice = combine(
        speechRecognizer.isListening,
        speechRecognizer.phase,
        speechRecognizer.rmsLevel,
        speechRecognizer.partialTranscript,
        speechRecognizer.activeLocaleTag,
        ::SpeechSlice
    )

    private val ttsSlice = combine(
        ttsEngine.isSpeaking,
        ttsEngine.isPreparingSpeech,
        ttsEngine.speakingText,
        ttsEngine.activeVoiceName,
        ::TtsSlice
    )

    private val generationSlice = combine(
        streamingReply,
        lastUserUtterance,
        isGenerating,
        isTranscribing,
        ::GenerationSlice
    )

    private val inferenceSlice = combine(
        generationSlice,
        hasMicPermission,
        errorMessage
    ) { gen, micGranted, error ->
        InferenceSlice(
            streamingReply = gen.streamingReply,
            lastUserUtterance = gen.lastUserUtterance,
            isGenerating = gen.isGenerating,
            isTranscribing = gen.isTranscribing,
            hasMicPermission = micGranted,
            errorMessage = error
        )
    }

    val uiState: StateFlow<KhizrUiState> = combine(
        coreSlice,
        audioSlice,
        speechSlice,
        ttsSlice,
        inferenceSlice
    ) { core, audio, speech, tts, inference ->
        val listening = audio.isRecording || speech.isSpeechListening
        val liveRms = if (audio.isRecording) audio.recorderRms else speech.speechRms
        val liveMicSignal = audio.micSignalActive ||
            (speech.isSpeechListening && speech.phase == SpeechRecognitionPhase.SPEECH_STARTED)

        val recognitionStatus = when {
            inference.isTranscribing -> "Transcribing recorded speech…"
            audio.isRecording -> {
                val timer = String.format(Locale.US, "00:%02d", audio.recordingSeconds)
                if (audio.micSignalActive) {
                    "$timer • Mic signal active — pause or tap core to transcribe"
                } else {
                    "$timer • Recording audio… Speak clearly (tap core to transcribe)"
                }
            }
            speech.isSpeechListening -> {
                val locale = speech.activeLocaleTag
                when (speech.phase) {
                    SpeechRecognitionPhase.INITIALIZING -> "Initializing speech recognition ($locale)…"
                    SpeechRecognitionPhase.READY -> "Listening ($locale)… Speak clearly"
                    SpeechRecognitionPhase.SPEECH_STARTED ->
                        if (speech.partialTranscript.isNotBlank()) {
                            "Capturing speech ($locale)… Tap core to finish"
                        } else {
                            "Hearing speech ($locale)… Waiting for words"
                        }
                    SpeechRecognitionPhase.FINALIZING -> "Finalizing transcript ($locale)…"
                    SpeechRecognitionPhase.IDLE -> "Listening ($locale)…"
                }
            }
            else -> ""
        }

        val derivedStatus = when {
            listening -> AssistantStatus.LISTENING
            inference.isTranscribing || inference.isGenerating -> AssistantStatus.THINKING
            tts.isSpeaking || tts.isPreparingSpeech -> AssistantStatus.SPEAKING
            inference.errorMessage != null -> AssistantStatus.ERROR
            else -> AssistantStatus.STANDBY
        }

        KhizrUiState(
            selectedTab = core.tab,
            status = derivedStatus,
            rmsLevel = liveRms,
            micSignalActive = liveMicSignal,
            recordingSeconds = audio.recordingSeconds,
            recognitionStatusText = recognitionStatus,
            partialTranscript = speech.partialTranscript,
            lastUserUtterance = inference.lastUserUtterance,
            streamingReply = inference.streamingReply,
            activeSessionId = core.sessionId,
            messages = core.messages,
            sessions = core.sessions,
            preferences = core.prefs,
            activeVoiceName = tts.activeVoiceName,
            isListening = listening,
            isTranscribing = inference.isTranscribing,
            isSpeaking = tts.isSpeaking,
            isPreparingSpeech = tts.isPreparingSpeech,
            speakingText = tts.speakingText,
            isGenerating = inference.isGenerating,
            hasMicPermission = inference.hasMicPermission,
            isSpeechAvailable = speechRecognizer.isAvailable(),
            errorMessage = inference.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = KhizrUiState(isSpeechAvailable = speechRecognizer.isAvailable())
    )

    fun selectTab(tab: KhizrTab) {
        selectedTab.value = tab
    }

    fun updateMicPermission(granted: Boolean) {
        hasMicPermission.value = granted
        if (granted) {
            errorMessage.value = null
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun onAppBackgrounded() {
        voiceStartJob?.cancel()
        activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
    }

    fun onVoiceCorePressed() {
        errorMessage.value = null

        if (ttsEngine.isSpeaking.value || ttsEngine.isPreparingSpeech.value) {
            ttsEngine.stop()
            return
        }

        if (voiceStartJob?.isActive == true) {
            voiceStartJob?.cancel()
            audioRecorder.cancel()
            speechRecognizer.cancel()
            return
        }

        if (audioRecorder.isRecording.value) {
            audioRecorder.stopAndSend()
            return
        }

        if (speechRecognizer.isListening.value) {
            speechRecognizer.stopListening()
            return
        }

        if (isTranscribing.value) {
            activeTranscriptionJob?.cancel()
            isTranscribing.value = false
            return
        }

        if (isGenerating.value) {
            activeGenerationJob?.cancel()
            isGenerating.value = false
            streamingReply.value = ""
            return
        }

        startVoiceListening()
    }

    fun startVoiceListening() {
        if (!hasMicPermission.value) {
            errorMessage.value = "Microphone permission is required for voice commands."
            return
        }

        if (voiceStartJob?.isActive == true ||
            audioRecorder.isRecording.value ||
            speechRecognizer.isListening.value ||
            isTranscribing.value ||
            isGenerating.value
        ) {
            Log.d(TAG, "Ignoring duplicate startVoiceListening call while voice pipeline is active.")
            return
        }

        val wasSpeaking = ttsEngine.isSpeaking.value
        ttsEngine.stop()
        errorMessage.value = null

        val preferredEngine = preferences.value.voiceInputEngine
        val useGeminiAudio = preferredEngine == VoiceInputEngine.GEMINI_AUDIO || !speechRecognizer.isAvailable()

        voiceStartJob = viewModelScope.launch {
            if (wasSpeaking) {
                delay(140L)
            }

            if (useGeminiAudio) {
                audioRecorder.startRecording(
                    scope = viewModelScope,
                    onComplete = { capture ->
                        handleCapturedAudio(capture)
                    },
                    onError = { message ->
                        errorMessage.value = message
                    }
                )
            } else {
                speechRecognizer.startListening(
                    languageMode = preferences.value.languageMode,
                    onPartial = { partial ->
                        lastUserUtterance.value = partial
                    },
                    onFinalResult = { transcript ->
                        val cleaned = transcript.trim()
                        if (cleaned.isEmpty()) {
                            errorMessage.value =
                                "Speech recognition returned an empty transcript. Nothing was sent to Gemini."
                            return@startListening
                        }
                        lastUserUtterance.value = cleaned
                        sendMessage(cleaned, fromVoice = true)
                    },
                    onError = { message ->
                        errorMessage.value = message
                    }
                )
            }
        }
    }

    /**
     * Two-step Gemini Audio STT pipeline:
     * Step 1: Verify audio energy and transcribe raw WAV into text ONLY (never treats mic RMS as speech).
     * Step 2: Only if a non-empty transcript is recognized, display it on screen and send it to Gemini chat.
     */
    private fun handleCapturedAudio(capture: AudioCaptureResult) {
        val durationSec = String.format(Locale.US, "%.1f", capture.durationMs / 1000f)
        if (capture.peakRms < 0.0002f) {
            errorMessage.value =
                "Audio capture error: Microphone returned digital silence (${durationSec}s, peak ${capture.peakDbfs} dBFS). " +
                    "Ensure your microphone is unmuted or test on an installed Android device."
            return
        }

        if (isTranscribing.value || isGenerating.value) return

        ttsEngine.stop()
        errorMessage.value = null

        activeTranscriptionJob?.cancel()
        activeTranscriptionJob = viewModelScope.launch {
            isTranscribing.value = true
            val currentLang = preferences.value.languageMode

            try {
                val sttResult = aiRepo.transcribeAudio(
                    wavBytes = capture.wavBytes,
                    languageMode = currentLang
                )

                val recognizedTranscript = sttResult.transcript.trim()
                if (recognizedTranscript.isEmpty()) {
                    val reason = sttResult.diagnosticReason.ifBlank {
                        "No intelligible words were recognized in the audio clip."
                    }
                    val signalHint = if (capture.peakDbfs < -35) {
                        " Input level was very low (${capture.peakDbfs} dBFS); preview/emulator mic forwarding may be sending background hiss instead of speech."
                    } else {
                        ""
                    }
                    errorMessage.value =
                        "Transcription error (${durationSec}s, peak ${capture.peakDbfs} dBFS): $reason$signalHint"
                    return@launch
                }

                // Step 2: Display recognized transcript on screen immediately, then send to Gemini chat.
                isTranscribing.value = false
                lastUserUtterance.value = recognizedTranscript
                sendMessage(recognizedTranscript, fromVoice = true)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "KHIZR audio transcription timed out", e)
                errorMessage.value =
                    "Transcription error: Audio transcription timed out after ${durationSec}s capture. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "KHIZR audio transcription failed", e)
                errorMessage.value =
                    "Transcription error: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                isTranscribing.value = false
            }
        }
    }

    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || isGenerating.value) return

        voiceStartJob?.cancel()
        if (!fromVoice) {
            activeTranscriptionJob?.cancel()
            isTranscribing.value = false
            audioRecorder.cancel()
            speechRecognizer.cancel()
        }
        ttsEngine.stop()
        errorMessage.value = null
        lastUserUtterance.value = prompt

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            isGenerating.value = true
            streamingReply.value = ""

            val currentPrefs = preferences.value
            val currentLang = currentPrefs.languageMode

            try {
                val sessionId = activeSessionId.value ?: historyRepo.createSession(
                    firstUserMessage = prompt,
                    languageMode = currentLang
                ).also { newId ->
                    activeSessionId.value = newId
                }

                val priorHistory = historyRepo.getMessagesOnce(sessionId)

                historyRepo.appendMessage(
                    sessionId = sessionId,
                    role = ChatMessageEntity.ROLE_USER,
                    content = prompt,
                    languageTag = currentLang.code
                )

                val finalResponse = aiRepo.generateReply(
                    history = priorHistory,
                    userPrompt = prompt,
                    languageMode = currentLang,
                    onPartialUpdate = { accumulated ->
                        streamingReply.value = accumulated
                    }
                )

                if (finalResponse.isBlank()) {
                    errorMessage.value = "KHIZR received an empty response. Please try again."
                } else {
                    historyRepo.appendMessage(
                        sessionId = sessionId,
                        role = ChatMessageEntity.ROLE_MODEL,
                        content = finalResponse,
                        languageTag = currentLang.code
                    )
                    if (currentPrefs.autoSpeak) {
                        ttsEngine.speak(
                            text = finalResponse,
                            languageMode = currentLang,
                            pitch = currentPrefs.voicePitch,
                            rate = currentPrefs.voiceRate
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "KHIZR AI response timed out", e)
                errorMessage.value = "Connection timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "KHIZR AI inference failed", e)
                errorMessage.value = e.localizedMessage
                    ?: "Unable to reach KHIZR Neural Core. Check network and retry."
            } finally {
                streamingReply.value = ""
                isGenerating.value = false
            }
        }
    }

    fun startNewSession() {
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        voiceStartJob?.cancel()
        ttsEngine.stop()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        activeSessionId.value = null
        streamingReply.value = ""
        lastUserUtterance.value = ""
        isTranscribing.value = false
        isGenerating.value = false
        errorMessage.value = null
    }

    fun openSession(sessionId: Long, navigateToChat: Boolean = true) {
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        voiceStartJob?.cancel()
        ttsEngine.stop()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        activeSessionId.value = sessionId
        streamingReply.value = ""
        lastUserUtterance.value = ""
        isTranscribing.value = false
        isGenerating.value = false
        errorMessage.value = null
        if (navigateToChat) {
            selectedTab.value = KhizrTab.CHAT
        }
    }

    fun deleteSession(sessionId: Long) {
        if (activeSessionId.value == sessionId) {
            activeGenerationJob?.cancel()
            activeTranscriptionJob?.cancel()
            voiceStartJob?.cancel()
            ttsEngine.stop()
            audioRecorder.cancel()
            speechRecognizer.cancel()
            activeSessionId.value = null
            streamingReply.value = ""
            lastUserUtterance.value = ""
            isTranscribing.value = false
            isGenerating.value = false
        }
        viewModelScope.launch {
            historyRepo.deleteSession(sessionId)
        }
    }

    fun clearAllHistory() {
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        voiceStartJob?.cancel()
        ttsEngine.stop()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        activeSessionId.value = null
        streamingReply.value = ""
        lastUserUtterance.value = ""
        isTranscribing.value = false
        isGenerating.value = false
        viewModelScope.launch {
            historyRepo.clearAllSessions()
        }
    }

    fun speakMessage(text: String) {
        errorMessage.value = null
        val prefs = preferences.value
        ttsEngine.speak(
            text = text,
            languageMode = prefs.languageMode,
            pitch = prefs.voicePitch,
            rate = prefs.voiceRate,
            userInitiated = true
        )
    }

    fun stopSpeaking() {
        ttsEngine.stop()
    }

    fun testVoice() {
        errorMessage.value = null
        val prefs = preferences.value
        val sampleLine = when (prefs.languageMode) {
            LanguageMode.URDU -> "السلام علیکم، میں خِضر ہوں، آپ کا ذاتی مصنوعی ذہانت کا معاون۔ تمام نظام فعال ہیں۔"
            LanguageMode.ROMAN_URDU -> "Assalam-o-Alaikum. Main Khizr hoon, aap ka personal A I assistant. Tamaam systems online hain."
            LanguageMode.ENGLISH, LanguageMode.AUTO ->
                "Good day. I am KHIZR, your personal A I assistant. All neural systems are online and at your command."
        }
        ttsEngine.speak(
            text = sampleLine,
            languageMode = prefs.languageMode,
            pitch = prefs.voicePitch,
            rate = prefs.voiceRate,
            userInitiated = true
        )
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch {
            prefsRepo.setLanguageMode(mode)
        }
    }

    fun setVoiceInputEngine(engine: VoiceInputEngine) {
        voiceStartJob?.cancel()
        activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        viewModelScope.launch {
            prefsRepo.setVoiceInputEngine(engine)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoSpeak(enabled)
        }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch {
            prefsRepo.setVoicePitch(pitch)
        }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch {
            prefsRepo.setVoiceRate(rate)
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        voiceStartJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.release()
        ttsEngine.release()
    }
}
