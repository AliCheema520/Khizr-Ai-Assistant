package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.KhizrAiRepository
import com.example.data.ai.KhizrImageRepository
import com.example.data.ai.KhizrImageState
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrDatabase
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.AssistantStatus
import com.example.model.KhizrDestination
import com.example.model.KhizrTab
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceInputEngine
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrSmartActionsHelper
import com.example.voice.AudioCaptureResult
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine
import com.example.voice.KhizrWakeWordService
import com.example.voice.SpeechRecognitionPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.util.Locale

private const val TAG = "KhizrViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class KhizrViewModel(application: Application) : AndroidViewModel(application) {

    private val database = KhizrDatabase.getInstance(application)
    private val historyRepo = KhizrHistoryRepository(database.khizrDao())
    private val prefsRepo = KhizrPreferencesRepository(application)
    private val aiRepo = KhizrAiRepository()
    private val imageRepo = KhizrImageRepository()
    private val audioRecorder = KhizrAudioRecorder()
    private val speechRecognizer = KhizrSpeechRecognizer(application)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val ttsEngine = KhizrTtsEngine(
        context = application,
        scope = viewModelScope,
        onError = { message -> errorMessage.value = message }
    )

    private val currentDestination = MutableStateFlow(KhizrDestination.SPLASH)
    private val backStack = mutableListOf<KhizrDestination>()
    private val returnDestinationAfterListening = MutableStateFlow<KhizrDestination?>(null)

    private val activeSessionId = MutableStateFlow<Long?>(null)
    private val streamingReply = MutableStateFlow("")
    private val lastUserUtterance = MutableStateFlow("")
    private val isGenerating = MutableStateFlow(false)
    private val isTranscribing = MutableStateFlow(false)
    private val hasMicPermission = MutableStateFlow(false)
    private val imageState = MutableStateFlow<KhizrImageState>(KhizrImageState.Idle)
    private val selectedSourceBitmap = MutableStateFlow<Bitmap?>(null)
    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val deviceTelemetry = MutableStateFlow(DeviceTelemetryState())

    private var activeGenerationJob: Job? = null
    private var activeTranscriptionJob: Job? = null
    private var activeImageJob: Job? = null
    private var voiceStartJob: Job? = null

    init {
        viewModelScope.launch {
            KhizrWakeWordService.wakeEvents.collect { event ->
                handleWakeWordTriggered(event.commandText)
            }
        }
    }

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
        val destination: KhizrDestination,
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

    private data class WakeAndMediaSlice(
        val isWakeRunning: Boolean,
        val wakeNote: String,
        val wakeHeard: String,
        val imgState: KhizrImageState,
        val sourceBitmap: Bitmap?
    )

    private data class DeviceSlice(
        val apps: List<InstalledAppInfo>,
        val telemetry: DeviceTelemetryState
    )

    private data class InferenceSlice(
        val streamingReply: String,
        val lastUserUtterance: String,
        val isGenerating: Boolean,
        val isTranscribing: Boolean,
        val hasMicPermission: Boolean,
        val errorMessage: String?,
        val wakeAndMedia: WakeAndMediaSlice,
        val device: DeviceSlice
    )

    private val coreSlice = combine(
        currentDestination,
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

    private val wakeAndMediaSlice = combine(
        KhizrWakeWordService.isServiceRunning,
        KhizrWakeWordService.lastStatusNote,
        KhizrWakeWordService.lastHeardSnippet,
        imageState,
        selectedSourceBitmap,
        ::WakeAndMediaSlice
    )

    private val deviceSlice = combine(installedApps, deviceTelemetry, ::DeviceSlice)

    private val generationSlice = combine(
        streamingReply,
        lastUserUtterance,
        isGenerating,
        isTranscribing,
        hasMicPermission
    ) { reply, lastUtt, gen, trans, mic ->
        listOf(reply, lastUtt, gen, trans, mic)
    }

    private val inferenceSlice = combine(
        generationSlice,
        errorMessage,
        wakeAndMediaSlice,
        deviceSlice
    ) { gen, err, wakeMedia, dev ->
        InferenceSlice(
            streamingReply = gen[0] as String,
            lastUserUtterance = gen[1] as String,
            isGenerating = gen[2] as Boolean,
            isTranscribing = gen[3] as Boolean,
            hasMicPermission = gen[4] as Boolean,
            errorMessage = err,
            wakeAndMedia = wakeMedia,
            device = dev
        )
    }

    val uiState: StateFlow<KhizrUiState> = combine(
        coreSlice,
        audioSlice,
        speechSlice,
        ttsSlice,
        inferenceSlice
    ) { core, audio, speech, tts, inf ->
        val listening = audio.isRecording || speech.isSpeechListening
        val liveRms = if (audio.isRecording) audio.recorderRms else speech.speechRms
        val liveMicSignal = audio.micSignalActive ||
            (speech.isSpeechListening && speech.phase == SpeechRecognitionPhase.SPEECH_STARTED)

        val recognitionStatus = when {
            inf.isTranscribing -> "Transcribing recorded speech…"
            audio.isRecording -> {
                val timer = String.format(Locale.US, "00:%02d", audio.recordingSeconds)
                if (audio.micSignalActive) "$timer • Mic signal active — tap to transcribe"
                else "$timer • Recording audio… Speak clearly"
            }
            speech.isSpeechListening -> {
                val locale = speech.activeLocaleTag
                when (speech.phase) {
                    SpeechRecognitionPhase.INITIALIZING -> "Initializing speech recognition ($locale)…"
                    SpeechRecognitionPhase.READY -> "Listening ($locale)… Speak clearly"
                    SpeechRecognitionPhase.SPEECH_STARTED ->
                        if (speech.partialTranscript.isNotBlank()) "Capturing speech ($locale)…"
                        else "Hearing speech ($locale)…"
                    SpeechRecognitionPhase.FINALIZING -> "Finalizing transcript ($locale)…"
                    SpeechRecognitionPhase.IDLE -> "Listening ($locale)…"
                }
            }
            else -> ""
        }

        val derivedStatus = when {
            listening -> AssistantStatus.LISTENING
            inf.isTranscribing || inf.isGenerating -> AssistantStatus.THINKING
            tts.isSpeaking || tts.isPreparingSpeech -> AssistantStatus.SPEAKING
            inf.errorMessage != null -> AssistantStatus.ERROR
            else -> AssistantStatus.STANDBY
        }

        val mappedTab = when (core.destination) {
            KhizrDestination.AI_CHAT -> KhizrTab.CHAT
            KhizrDestination.HISTORY -> KhizrTab.HISTORY
            KhizrDestination.VOICE_SETTINGS -> KhizrTab.SETTINGS
            else -> KhizrTab.VOICE
        }

        KhizrUiState(
            currentDestination = core.destination,
            selectedTab = mappedTab,
            status = derivedStatus,
            rmsLevel = liveRms,
            micSignalActive = liveMicSignal,
            recordingSeconds = audio.recordingSeconds,
            recognitionStatusText = recognitionStatus,
            partialTranscript = speech.partialTranscript,
            lastUserUtterance = inf.lastUserUtterance,
            streamingReply = inf.streamingReply,
            activeSessionId = core.sessionId,
            messages = core.messages,
            sessions = core.sessions,
            preferences = core.prefs,
            activeVoiceName = tts.activeVoiceName,
            isListening = listening,
            isTranscribing = inf.isTranscribing,
            isSpeaking = tts.isSpeaking,
            isPreparingSpeech = tts.isPreparingSpeech,
            speakingText = tts.speakingText,
            isGenerating = inf.isGenerating,
            hasMicPermission = inf.hasMicPermission,
            isSpeechAvailable = speechRecognizer.isAvailable(),
            isWakeServiceRunning = inf.wakeAndMedia.isWakeRunning,
            wakeStatusNote = inf.wakeAndMedia.wakeNote,
            wakeLastHeard = inf.wakeAndMedia.wakeHeard,
            imageState = inf.wakeAndMedia.imgState,
            selectedSourceBitmap = inf.wakeAndMedia.sourceBitmap,
            installedApps = inf.device.apps,
            deviceTelemetry = inf.device.telemetry,
            errorMessage = inf.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = KhizrUiState(isSpeechAvailable = speechRecognizer.isAvailable())
    )

    fun completeSplash() {
        if (currentDestination.value == KhizrDestination.SPLASH) {
            backStack.clear()
            currentDestination.value = KhizrDestination.DASHBOARD
        }
    }

    fun navigateTo(destination: KhizrDestination) {
        if (destination == KhizrDestination.SPLASH) return
        val current = currentDestination.value
        if (current == destination) return
        if (current != KhizrDestination.SPLASH && current != KhizrDestination.LISTENING) {
            backStack.removeAll { it == destination }
            backStack.add(current)
            if (backStack.size > 16) backStack.removeAt(0)
        }
        currentDestination.value = destination
    }

    fun navigateBackToDashboard() {
        backStack.clear()
        currentDestination.value = KhizrDestination.DASHBOARD
    }

    fun navigateBack(): Boolean {
        val prev = backStack.removeLastOrNull()
        return if (prev != null) {
            currentDestination.value = prev
            true
        } else if (currentDestination.value != KhizrDestination.DASHBOARD &&
            currentDestination.value != KhizrDestination.SPLASH
        ) {
            currentDestination.value = KhizrDestination.DASHBOARD
            true
        } else {
            false
        }
    }

    fun selectTab(tab: KhizrTab) {
        val dest = when (tab) {
            KhizrTab.VOICE -> KhizrDestination.DASHBOARD
            KhizrTab.CHAT -> KhizrDestination.AI_CHAT
            KhizrTab.HISTORY -> KhizrDestination.HISTORY
            KhizrTab.SETTINGS -> KhizrDestination.VOICE_SETTINGS
        }
        navigateTo(dest)
    }

    fun updateMicPermission(granted: Boolean) {
        hasMicPermission.value = granted
        if (granted) errorMessage.value = null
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

    fun onVoiceCorePressed(openListeningScreen: Boolean = false) {
        errorMessage.value = null

        if (ttsEngine.isSpeaking.value || ttsEngine.isPreparingSpeech.value) {
            ttsEngine.stop()
            return
        }
        if (voiceStartJob?.isActive == true) {
            cancelVoiceInteraction()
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
        startVoiceListening(openListeningScreen = openListeningScreen)
    }

    fun cancelVoiceInteraction() {
        voiceStartJob?.cancel()
        activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        if (currentDestination.value == KhizrDestination.LISTENING) {
            val returnTarget = returnDestinationAfterListening.value ?: KhizrDestination.DASHBOARD
            returnDestinationAfterListening.value = null
            currentDestination.value = returnTarget
        }
    }

    fun startVoiceListening(openListeningScreen: Boolean = false) {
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
            Log.d(TAG, "Ignoring duplicate startVoiceListening call.")
            return
        }

        if (openListeningScreen && currentDestination.value != KhizrDestination.LISTENING) {
            returnDestinationAfterListening.value = currentDestination.value
            currentDestination.value = KhizrDestination.LISTENING
        }

        val wasSpeaking = ttsEngine.isSpeaking.value
        ttsEngine.stop()
        errorMessage.value = null

        val preferredEngine = preferences.value.voiceInputEngine
        val useGeminiAudio = preferredEngine == VoiceInputEngine.GEMINI_AUDIO || !speechRecognizer.isAvailable()

        voiceStartJob = viewModelScope.launch {
            if (wasSpeaking) delay(140L)

            if (useGeminiAudio) {
                audioRecorder.startRecording(
                    scope = viewModelScope,
                    onComplete = { capture -> handleCapturedAudio(capture) },
                    onError = { message ->
                        errorMessage.value = message
                        restoreFromListeningIfNeeded()
                    }
                )
            } else {
                speechRecognizer.startListening(
                    languageMode = preferences.value.languageMode,
                    onPartial = { partial -> lastUserUtterance.value = partial },
                    onFinalResult = { transcript ->
                        val cleaned = transcript.trim()
                        if (cleaned.isEmpty()) {
                            errorMessage.value = "Speech recognition returned an empty transcript."
                            restoreFromListeningIfNeeded()
                            return@startListening
                        }
                        lastUserUtterance.value = cleaned
                        restoreFromListeningIfNeeded()
                        sendMessage(cleaned, fromVoice = true)
                    },
                    onError = { message ->
                        errorMessage.value = message
                        restoreFromListeningIfNeeded()
                    }
                )
            }
        }
    }

    private fun restoreFromListeningIfNeeded() {
        if (currentDestination.value == KhizrDestination.LISTENING) {
            val target = returnDestinationAfterListening.value ?: KhizrDestination.VOICE_ASSISTANT
            returnDestinationAfterListening.value = null
            currentDestination.value = target
        }
    }

    private fun handleWakeWordTriggered(commandText: String) {
        if (commandText.isNotBlank()) {
            lastUserUtterance.value = commandText
            sendMessage(commandText, fromVoice = true)
        } else {
            startVoiceListening(openListeningScreen = true)
        }
    }

    private fun handleCapturedAudio(capture: AudioCaptureResult) {
        val durationSec = String.format(Locale.US, "%.1f", capture.durationMs / 1000f)
        if (capture.peakRms < 0.0002f) {
            errorMessage.value =
                "Audio capture error: Microphone returned digital silence (${durationSec}s, peak ${capture.peakDbfs} dBFS)."
            restoreFromListeningIfNeeded()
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
                val sttResult = aiRepo.transcribeAudio(capture.wavBytes, currentLang)
                val recognizedTranscript = sttResult.transcript.trim()
                if (recognizedTranscript.isEmpty()) {
                    val reason = sttResult.diagnosticReason.ifBlank {
                        "No intelligible words were recognized in the audio clip."
                    }
                    errorMessage.value = "Transcription error (${durationSec}s): $reason"
                    restoreFromListeningIfNeeded()
                    return@launch
                }
                isTranscribing.value = false
                lastUserUtterance.value = recognizedTranscript
                restoreFromListeningIfNeeded()
                sendMessage(recognizedTranscript, fromVoice = true)
            } catch (e: TimeoutCancellationException) {
                errorMessage.value = "Audio transcription timed out after ${durationSec}s."
                restoreFromListeningIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = "Transcription error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                restoreFromListeningIfNeeded()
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
                ).also { activeSessionId.value = it }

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
                    responseStyle = currentPrefs.responseStyle,
                    onPartialUpdate = { accumulated -> streamingReply.value = accumulated }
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

    fun generateAiImage(
        prompt: String,
        saveToChat: Boolean = false
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            imageState.value = KhizrImageState.Error("Please enter an image prompt first.")
            return
        }
        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            imageState.value = KhizrImageState.Loading
            try {
                val bitmap = imageRepo.generateImage(clean)
                val path = imageRepo.saveBitmapToInternalStorage(getApplication(), bitmap)
                imageState.value = KhizrImageState.Success(bitmap, path, clean)
                if (saveToChat) {
                    appendImageTurnToChat(
                        userText = "Generate image: $clean",
                        assistantText = "Generated image for \"$clean\" via Gemini Nano Banana 2.1.",
                        imagePath = path
                    )
                }
            } catch (e: TimeoutCancellationException) {
                imageState.value = KhizrImageState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image generation failed", e)
                imageState.value = KhizrImageState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun loadPickedPhoto(uri: Uri) {
        viewModelScope.launch {
            val bitmap = imageRepo.loadBitmapFromUri(getApplication(), uri)
            if (bitmap != null) {
                selectedSourceBitmap.value = bitmap
                imageState.value = KhizrImageState.Idle
            } else {
                errorMessage.value = "Unable to decode the selected photo."
            }
        }
    }

    fun clearPickedPhoto() {
        selectedSourceBitmap.value = null
    }

    fun editPickedPhoto(instruction: String, saveToChat: Boolean = false) {
        val source = selectedSourceBitmap.value ?: run {
            imageState.value = KhizrImageState.Error("Select a photo first using the Photo Picker.")
            return
        }
        val clean = instruction.trim()
        if (clean.isEmpty()) {
            imageState.value = KhizrImageState.Error("Enter photo editing instructions first.")
            return
        }
        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            imageState.value = KhizrImageState.Loading
            try {
                val edited = imageRepo.editImage(source, clean)
                val path = imageRepo.saveBitmapToInternalStorage(getApplication(), edited)
                imageState.value = KhizrImageState.Success(edited, path, clean)
                if (saveToChat) {
                    appendImageTurnToChat(
                        userText = "Edit photo: $clean",
                        assistantText = "Edited photo with instruction: \"$clean\".",
                        imagePath = path
                    )
                }
            } catch (e: TimeoutCancellationException) {
                imageState.value = KhizrImageState.Error("Photo editing timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI photo editing failed", e)
                imageState.value = KhizrImageState.Error(e.localizedMessage ?: "Photo editing failed.")
            }
        }
    }

    fun clearImageState() {
        imageState.value = KhizrImageState.Idle
    }

    private suspend fun appendImageTurnToChat(
        userText: String,
        assistantText: String,
        imagePath: String
    ) {
        val lang = preferences.value.languageMode
        val sessionId = activeSessionId.value ?: historyRepo.createSession(userText, lang).also {
            activeSessionId.value = it
        }
        historyRepo.appendMessage(sessionId, ChatMessageEntity.ROLE_USER, userText, lang.code)
        historyRepo.appendMessage(
            sessionId = sessionId,
            role = ChatMessageEntity.ROLE_MODEL,
            content = assistantText,
            languageTag = lang.code,
            imagePath = imagePath
        )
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
        startNewSession()
        activeSessionId.value = sessionId
        if (navigateToChat) {
            navigateTo(KhizrDestination.AI_CHAT)
        }
    }

    fun deleteSession(sessionId: Long) {
        if (activeSessionId.value == sessionId) {
            startNewSession()
        }
        viewModelScope.launch { historyRepo.deleteSession(sessionId) }
    }

    fun clearAllHistory() {
        startNewSession()
        viewModelScope.launch { historyRepo.clearAllSessions() }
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
                "Good day ${prefs.userName}. I am KHIZR, your personal A I assistant. All neural systems are online."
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
        viewModelScope.launch { prefsRepo.setLanguageMode(mode) }
    }

    fun setVoiceInputEngine(engine: VoiceInputEngine) {
        voiceStartJob?.cancel()
        activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        viewModelScope.launch { prefsRepo.setVoiceInputEngine(engine) }
    }

    fun setResponseStyle(style: ResponseStyle) {
        viewModelScope.launch { prefsRepo.setResponseStyle(style) }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { prefsRepo.setUserName(name) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSpeak(enabled) }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch { prefsRepo.setVoicePitch(pitch) }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch { prefsRepo.setVoiceRate(rate) }
    }

    fun setWakeWordEnabled(context: Context, enabled: Boolean) {
        if (enabled && !hasMicPermission.value) {
            errorMessage.value = "Microphone permission is required before starting Hey KHIZR."
            return
        }
        viewModelScope.launch {
            prefsRepo.setWakeWordEnabled(enabled)
        }
        if (enabled) {
            KhizrWakeWordService.start(context)
        } else {
            KhizrWakeWordService.stop(context)
        }
    }

    fun refreshSmartTelemetry(context: Context) {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                KhizrSmartActionsHelper.queryLaunchableApps(context)
            }
            installedApps.value = apps
            deviceTelemetry.value = KhizrSmartActionsHelper.readDeviceTelemetry(context)
        }
    }

    fun setMediaVolume(context: Context, percent: Int) {
        deviceTelemetry.value = KhizrSmartActionsHelper.setMediaVolumePercent(context, percent)
    }

    fun setRingVolume(context: Context, percent: Int) {
        deviceTelemetry.value = KhizrSmartActionsHelper.setRingVolumePercent(context, percent)
    }

    fun setScreenBrightness(context: Context, percent: Int) {
        KhizrSmartActionsHelper.setSystemBrightnessPercent(context, percent)
            .onSuccess { updated -> deviceTelemetry.value = updated }
            .onFailure { err -> errorMessage.value = err.localizedMessage }
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        activeImageJob?.cancel()
        voiceStartJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.release()
        ttsEngine.release()
    }
}
