package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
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
import com.example.smart.AccessibilityBridgeState
import com.example.smart.AppMatchResolution
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationRunSummary
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAccessibilityBridge
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrAutomationEngine
import com.example.smart.KhizrNotificationBridge
import com.example.smart.KhizrNotificationItem
import com.example.smart.KhizrSmartActionsHelper
import com.example.smart.PendingNotificationReply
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
import kotlinx.coroutines.async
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
        onError = { message -> errorMessage.value = message },
        onPlaybackFinished = { resumeWakeServiceIfEnabled() }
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
    private val activeControlTask = MutableStateFlow<String?>(null)
    private val pendingAppDisambiguation = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val pendingNotificationReply = MutableStateFlow<PendingNotificationReply?>(null)
    private val isTorchOn = MutableStateFlow(false)
    private val automationEngine = KhizrAutomationEngine(application)

    private var activeGenerationJob: Job? = null
    private var activeTranscriptionJob: Job? = null
    private var activeImageJob: Job? = null
    private var voiceStartJob: Job? = null

    private var inMemorySessionId: Long? = null
    private val inMemoryMessages = mutableListOf<ChatMessageEntity>()
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedAtNs: Long = 0L

    init {
        viewModelScope.launch { aiRepo.warmUp() }
        ttsEngine.warmUp()
        speechRecognizer.warmUp()
        viewModelScope.launch(Dispatchers.IO) {
            val fastList = KhizrSmartActionsHelper.queryLaunchableApps(getApplication(), includeIcons = false)
            installedApps.value = fastList
            installedApps.value = KhizrSmartActionsHelper.queryLaunchableApps(getApplication(), includeIcons = true)
        }
        viewModelScope.launch {
            KhizrWakeWordService.wakeEvents.collect { event ->
                handleWakeWordTriggered(event.commandText)
            }
        }
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                KhizrNotificationBridge.updateAllowedPackages(prefs.allowedNotificationPackages)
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

    private data class SmartBridgeSlice(
        val accessibility: AccessibilityBridgeState,
        val notifications: List<KhizrNotificationItem>,
        val automation: AutomationExecutionState,
        val pendingReply: PendingNotificationReply?,
        val torchOn: Boolean
    )

    private data class DeviceSlice(
        val apps: List<InstalledAppInfo>,
        val telemetry: DeviceTelemetryState,
        val activeControlTask: String?,
        val pendingDisambiguation: List<InstalledAppInfo>,
        val smartBridge: SmartBridgeSlice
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

    private val smartBridgeSlice = combine(
        KhizrAccessibilityBridge.state,
        KhizrNotificationBridge.notifications,
        automationEngine.state,
        pendingNotificationReply,
        isTorchOn,
        ::SmartBridgeSlice
    )

    private val deviceSlice = combine(
        installedApps,
        deviceTelemetry,
        activeControlTask,
        pendingAppDisambiguation,
        smartBridgeSlice,
        ::DeviceSlice
    )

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
            activeControlTask = inf.device.activeControlTask,
            pendingAppDisambiguation = inf.device.pendingDisambiguation,
            accessibilityState = inf.device.smartBridge.accessibility,
            notifications = inf.device.smartBridge.notifications,
            automationState = inf.device.smartBridge.automation,
            pendingNotificationReply = inf.device.smartBridge.pendingReply,
            isTorchOn = inf.device.smartBridge.torchOn,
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
        resumeWakeServiceIfEnabled()
    }

    private fun resumeWakeServiceIfEnabled() {
        if (preferences.value.wakeWordEnabled &&
            hasMicPermission.value &&
            !audioRecorder.isRecording.value &&
            !speechRecognizer.isListening.value &&
            !ttsEngine.isSpeaking.value &&
            !ttsEngine.isPreparingSpeech.value
        ) {
            KhizrWakeWordService.resumeAfterActiveCapture()
        }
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
        resumeWakeServiceIfEnabled()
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
        val wakeWasRunning = KhizrWakeWordService.isServiceRunning.value
        if (wakeWasRunning) {
            KhizrWakeWordService.pauseForActiveCapture()
        }
        ttsEngine.stop()
        errorMessage.value = null

        val preferredEngine = preferences.value.voiceInputEngine
        val useGeminiAudio = preferredEngine == VoiceInputEngine.GEMINI_AUDIO || !speechRecognizer.isAvailable()

        voiceStartJob = viewModelScope.launch {
            if (wasSpeaking || wakeWasRunning) delay(120L)

            if (useGeminiAudio) {
                audioRecorder.startRecording(
                    scope = viewModelScope,
                    onComplete = { capture -> handleCapturedAudio(capture) },
                    onError = { message ->
                        errorMessage.value = message
                        restoreFromListeningIfNeeded()
                        resumeWakeServiceIfEnabled()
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
                            resumeWakeServiceIfEnabled()
                            return@startListening
                        }
                        lastUserUtterance.value = cleaned
                        restoreFromListeningIfNeeded()
                        sendMessage(cleaned, fromVoice = true)
                    },
                    onError = { message ->
                        errorMessage.value = message
                        restoreFromListeningIfNeeded()
                        resumeWakeServiceIfEnabled()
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
            KhizrLatencyTracker.markStart(LatencyStage.SPEECH_RECOGNITION)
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
                    resumeWakeServiceIfEnabled()
                    return@launch
                }
                KhizrLatencyTracker.markEnd(LatencyStage.SPEECH_RECOGNITION)
                isTranscribing.value = false
                lastUserUtterance.value = recognizedTranscript
                restoreFromListeningIfNeeded()
                sendMessage(recognizedTranscript, fromVoice = true)
            } catch (e: TimeoutCancellationException) {
                errorMessage.value = "Audio transcription timed out after ${durationSec}s."
                restoreFromListeningIfNeeded()
                resumeWakeServiceIfEnabled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = "Transcription error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                restoreFromListeningIfNeeded()
                resumeWakeServiceIfEnabled()
            } finally {
                isTranscribing.value = false
            }
        }
    }

    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        submitMessageInternal(rawPrompt = rawText, fromVoice = fromVoice, explicitAppChoice = null)
    }

    private fun submitMessageInternal(
        rawPrompt: String,
        fromVoice: Boolean,
        explicitAppChoice: InstalledAppInfo?
    ) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || isGenerating.value) return

        val nowNs = System.nanoTime()
        if (prompt == lastSubmittedPrompt && (nowNs - lastSubmittedAtNs) < 1_200_000_000L) {
            Log.d(TAG, "Ignoring duplicate rapid submission.")
            return
        }
        lastSubmittedPrompt = prompt
        lastSubmittedAtNs = nowNs

        KhizrLatencyTracker.markStart(LatencyStage.COMMAND_SUBMISSION)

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
        isGenerating.value = true
        streamingReply.value = ""

        val existingSessionId = activeSessionId.value
        val currentPrefs = preferences.value
        val currentLang = currentPrefs.languageMode

        val fastMemoryHistory: List<ChatMessageEntity>? = when {
            existingSessionId == null -> emptyList()
            inMemorySessionId == existingSessionId -> inMemoryMessages.toList()
            activeMessages.value.firstOrNull()?.sessionId == existingSessionId -> activeMessages.value
            else -> null
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                val priorHistory = fastMemoryHistory ?: withContext(Dispatchers.IO) {
                    historyRepo.getMessagesOnce(existingSessionId!!)
                }

                // Persist Room session + user message asynchronously on Dispatchers.IO so Gemini starts immediately
                val sessionPersistDeferred = async(Dispatchers.IO) {
                    val resolvedId = existingSessionId ?: historyRepo.createSession(
                        firstUserMessage = prompt,
                        languageMode = currentLang
                    )
                    historyRepo.appendMessage(
                        sessionId = resolvedId,
                        role = ChatMessageEntity.ROLE_USER,
                        content = prompt,
                        languageTag = currentLang.code
                    )
                    resolvedId
                }

                KhizrLatencyTracker.markEnd(LatencyStage.COMMAND_SUBMISSION)

                // Phase 1 Mobile App Manager: handle disambiguation selection or natural-language app launch
                val pendingCandidates = pendingAppDisambiguation.value
                val clarifiedApp = explicitAppChoice ?: if (pendingCandidates.isNotEmpty()) {
                    KhizrAppCommandEngine.parseClarificationSelection(prompt, pendingCandidates)
                } else {
                    null
                }
                if (pendingCandidates.isNotEmpty() || explicitAppChoice != null) {
                    pendingAppDisambiguation.value = emptyList()
                }

                val handledLocally = if (clarifiedApp != null) {
                    executeResolvedAppLaunch(
                        app = clarifiedApp,
                        prompt = prompt,
                        priorHistory = priorHistory,
                        existingSessionId = existingSessionId,
                        sessionPersistDeferred = sessionPersistDeferred,
                        currentPrefs = currentPrefs,
                        fromVoice = fromVoice
                    )
                    true
                } else {
                    val directQuery = KhizrAppCommandEngine.parseAppOpenCommand(prompt)?.rawQuery
                    val candidateQuery = directQuery ?: if (KhizrAppCommandEngine.hasIndirectAppOpenCue(prompt)) {
                        activeControlTask.value = "Analyzing app launch intent via Gemini…"
                        val appsNow = ensureInstalledAppsLoaded()
                        aiRepo.classifyAppLaunchIntent(prompt, appsNow.map { it.label })?.appQuery
                    } else {
                        null
                    }

                    if (!candidateQuery.isNullOrBlank()) {
                        activeControlTask.value = "Locating \"$candidateQuery\" on device…"
                        val appsNow = ensureInstalledAppsLoaded()
                        when (val resolution = KhizrAppCommandEngine.resolveAppMatch(candidateQuery, appsNow)) {
                            is AppMatchResolution.ExactMatch -> executeResolvedAppLaunch(
                                app = resolution.app,
                                prompt = prompt,
                                priorHistory = priorHistory,
                                existingSessionId = existingSessionId,
                                sessionPersistDeferred = sessionPersistDeferred,
                                currentPrefs = currentPrefs,
                                fromVoice = fromVoice
                            )
                            is AppMatchResolution.Ambiguous -> {
                                pendingAppDisambiguation.value = resolution.candidates
                                val clarifyText = KhizrAppCommandEngine.formatClarificationPrompt(
                                    resolution = resolution,
                                    languageMode = currentLang
                                )
                                commitLocalAssistantTurn(
                                    prompt = prompt,
                                    assistantReply = clarifyText,
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice
                                )
                            }
                            is AppMatchResolution.NotFound -> {
                                val notFoundText = KhizrAppCommandEngine.formatNotFoundMessage(
                                    query = resolution.query,
                                    languageMode = currentLang,
                                    userText = prompt
                                )
                                commitLocalAssistantTurn(
                                    prompt = prompt,
                                    assistantReply = notFoundText,
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice
                                )
                            }
                        }
                        true
                    } else {
                        // Phase 2–5: Deterministic or Gemini-planned multi-step / screen / notification / device controls
                        val allowPersonalAccess = BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS
                        val deterministicPlan = KhizrAppCommandEngine.parseAutomationPlan(
                            prompt,
                            allowPersonalDeviceAccess = allowPersonalAccess
                        )
                        val automationPlan = deterministicPlan ?: if (
                            KhizrAppCommandEngine.hasIndirectAutomationCue(
                                prompt,
                                allowPersonalDeviceAccess = allowPersonalAccess
                            )
                        ) {
                            activeControlTask.value = "Planning assistant actions via Gemini…"
                            val appsNow = ensureInstalledAppsLoaded()
                            aiRepo.planAutomationSteps(
                                prompt,
                                appsNow.map { it.label },
                                allowPersonalDeviceAccess = allowPersonalAccess
                            )
                        } else {
                            null
                        }

                        if (!automationPlan.isNullOrEmpty()) {
                            val appsNow = ensureInstalledAppsLoaded()
                            val summary = automationEngine.executePlan(
                                goal = prompt,
                                initialSteps = automationPlan,
                                installedApps = appsNow,
                                onTorchStateChanged = { isTorchOn.value = it }
                            )
                            deviceTelemetry.value = KhizrSmartActionsHelper.readDeviceTelemetry(getApplication())
                            val replyText = formatAutomationReply(
                                summary = summary,
                                userPrompt = prompt,
                                languageMode = currentLang
                            )
                            commitLocalAssistantTurn(
                                prompt = prompt,
                                assistantReply = replyText,
                                priorHistory = priorHistory,
                                existingSessionId = existingSessionId,
                                sessionPersistDeferred = sessionPersistDeferred,
                                currentPrefs = currentPrefs,
                                fromVoice = fromVoice
                            )
                            true
                        } else {
                            false
                        }
                    }
                }

                if (handledLocally) {
                    return@launch
                }

                val finalResponse = aiRepo.generateReply(
                    sessionId = existingSessionId,
                    history = priorHistory,
                    userPrompt = prompt,
                    languageMode = currentLang,
                    responseStyle = currentPrefs.responseStyle,
                    onPartialUpdate = { accumulated -> streamingReply.value = accumulated }
                )

                val resolvedSessionId = sessionPersistDeferred.await()
                if (activeSessionId.value == null) {
                    activeSessionId.value = resolvedSessionId
                }
                if (existingSessionId == null) {
                    aiRepo.adoptLastChatSession(resolvedSessionId, turnMessageCount = 2)
                }

                if (finalResponse.isBlank()) {
                    errorMessage.value = "KHIZR received an empty response. Please try again."
                    if (fromVoice) resumeWakeServiceIfEnabled()
                } else {
                    if (inMemorySessionId != resolvedSessionId) {
                        inMemorySessionId = resolvedSessionId
                        inMemoryMessages.clear()
                        inMemoryMessages.addAll(priorHistory)
                    }
                    inMemoryMessages.add(
                        ChatMessageEntity(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_USER,
                            content = prompt,
                            languageTag = currentLang.code
                        )
                    )
                    inMemoryMessages.add(
                        ChatMessageEntity(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_MODEL,
                            content = finalResponse,
                            languageTag = currentLang.code
                        )
                    )

                    // Save assistant response to Room concurrently while TTS prepares immediately
                    launch(Dispatchers.IO) {
                        historyRepo.appendMessage(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_MODEL,
                            content = finalResponse,
                            languageTag = currentLang.code
                        )
                    }

                    if (currentPrefs.autoSpeak) {
                        KhizrWakeWordService.pauseForActiveCapture()
                        ttsEngine.speak(
                            text = finalResponse,
                            languageMode = currentLang,
                            pitch = currentPrefs.voicePitch,
                            rate = currentPrefs.voiceRate
                        )
                    } else if (fromVoice) {
                        resumeWakeServiceIfEnabled()
                    }
                }
            } catch (e: TimeoutCancellationException) {
                errorMessage.value = "Connection timed out. Please try again."
                if (fromVoice) resumeWakeServiceIfEnabled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "KHIZR AI inference failed", e)
                errorMessage.value = e.localizedMessage
                    ?: "Unable to reach KHIZR Neural Core. Check network and retry."
                if (fromVoice) resumeWakeServiceIfEnabled()
            } finally {
                activeControlTask.value = null
                streamingReply.value = ""
                isGenerating.value = false
            }
        }
    }

    private suspend fun ensureInstalledAppsLoaded(): List<InstalledAppInfo> {
        val existing = installedApps.value
        if (existing.isNotEmpty()) return existing
        val loaded = withContext(Dispatchers.IO) {
            KhizrSmartActionsHelper.queryLaunchableApps(getApplication(), includeIcons = false)
        }
        installedApps.value = loaded
        viewModelScope.launch(Dispatchers.IO) {
            installedApps.value = KhizrSmartActionsHelper.queryLaunchableApps(getApplication(), includeIcons = true)
        }
        return loaded
    }

    private suspend fun executeResolvedAppLaunch(
        app: InstalledAppInfo,
        prompt: String,
        priorHistory: List<ChatMessageEntity>,
        existingSessionId: Long?,
        sessionPersistDeferred: kotlinx.coroutines.Deferred<Long>,
        currentPrefs: KhizrUserPreferences,
        fromVoice: Boolean
    ) {
        activeControlTask.value = "Opening ${app.label}…"
        val launchRes = KhizrSmartActionsHelper.launchApp(getApplication(), app.packageName)
        val replyText = launchRes.fold(
            onSuccess = {
                KhizrAppCommandEngine.formatLaunchConfirmation(
                    app = app,
                    languageMode = currentPrefs.languageMode,
                    userText = prompt
                )
            },
            onFailure = { err ->
                "Unable to open ${app.label}: ${err.localizedMessage ?: "Android rejected the launch intent."}"
            }
        )
        commitLocalAssistantTurn(
            prompt = prompt,
            assistantReply = replyText,
            priorHistory = priorHistory,
            existingSessionId = existingSessionId,
            sessionPersistDeferred = sessionPersistDeferred,
            currentPrefs = currentPrefs,
            fromVoice = fromVoice
        )
    }

    private suspend fun commitLocalAssistantTurn(
        prompt: String,
        assistantReply: String,
        priorHistory: List<ChatMessageEntity>,
        existingSessionId: Long?,
        sessionPersistDeferred: kotlinx.coroutines.Deferred<Long>,
        currentPrefs: KhizrUserPreferences,
        fromVoice: Boolean
    ) {
        val currentLang = currentPrefs.languageMode
        val resolvedSessionId = sessionPersistDeferred.await()
        if (activeSessionId.value == null) {
            activeSessionId.value = resolvedSessionId
        }
        if (existingSessionId == null) {
            aiRepo.adoptLastChatSession(resolvedSessionId, turnMessageCount = 2)
        }
        if (inMemorySessionId != resolvedSessionId) {
            inMemorySessionId = resolvedSessionId
            inMemoryMessages.clear()
            inMemoryMessages.addAll(priorHistory)
        }
        inMemoryMessages.add(
            ChatMessageEntity(
                sessionId = resolvedSessionId,
                role = ChatMessageEntity.ROLE_USER,
                content = prompt,
                languageTag = currentLang.code
            )
        )
        inMemoryMessages.add(
            ChatMessageEntity(
                sessionId = resolvedSessionId,
                role = ChatMessageEntity.ROLE_MODEL,
                content = assistantReply,
                languageTag = currentLang.code
            )
        )
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.appendMessage(
                sessionId = resolvedSessionId,
                role = ChatMessageEntity.ROLE_MODEL,
                content = assistantReply,
                languageTag = currentLang.code
            )
        }
        if (currentPrefs.autoSpeak) {
            KhizrWakeWordService.pauseForActiveCapture()
            ttsEngine.speak(
                text = assistantReply,
                languageMode = currentLang,
                pitch = currentPrefs.voicePitch,
                rate = currentPrefs.voiceRate
            )
        } else if (fromVoice) {
            resumeWakeServiceIfEnabled()
        }
    }

    fun selectDisambiguationApp(app: InstalledAppInfo) {
        pendingAppDisambiguation.value = emptyList()
        submitMessageInternal(
            rawPrompt = "Open ${app.label}",
            fromVoice = false,
            explicitAppChoice = app
        )
    }

    fun launchInstalledApp(context: Context, app: InstalledAppInfo): Result<Unit> {
        activeControlTask.value = "Launching ${app.label}…"
        val result = KhizrSmartActionsHelper.launchApp(context, app.packageName)
        result.onFailure { err ->
            errorMessage.value = err.localizedMessage ?: "Failed to launch ${app.label}"
        }
        activeControlTask.value = null
        return result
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
        aiRepo.resetChatSession()
        inMemorySessionId = null
        inMemoryMessages.clear()
        pendingAppDisambiguation.value = emptyList()
        activeControlTask.value = null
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
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = historyRepo.getMessagesOnce(sessionId)
            withContext(Dispatchers.Main) {
                if (activeSessionId.value == sessionId) {
                    inMemorySessionId = sessionId
                    inMemoryMessages.clear()
                    inMemoryMessages.addAll(loaded)
                }
            }
        }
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
        KhizrWakeWordService.pauseForActiveCapture()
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
        resumeWakeServiceIfEnabled()
    }

    fun testVoice() {
        errorMessage.value = null
        KhizrWakeWordService.pauseForActiveCapture()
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

    fun setDoNotDisturb(context: Context, enable: Boolean) {
        KhizrSmartActionsHelper.setDoNotDisturbEnabled(context, enable)
            .onSuccess { updated -> deviceTelemetry.value = updated }
            .onFailure { err ->
                errorMessage.value = err.localizedMessage
                if (err is SecurityException) {
                    KhizrSmartActionsHelper.openDndPolicySettings(context)
                }
            }
    }

    fun toggleFlashlight(context: Context, enable: Boolean) {
        KhizrSmartActionsHelper.setTorchEnabled(context, enable)
            .onSuccess { state -> isTorchOn.value = state }
            .onFailure { err -> errorMessage.value = err.localizedMessage ?: "Flashlight unavailable." }
    }

    fun toggleAccessibilityPause(paused: Boolean) {
        KhizrAccessibilityBridge.setPausedByUser(paused)
    }

    fun stopAccessibilityImmediately(context: Context) {
        KhizrAccessibilityBridge.stopImmediately()
        deviceTelemetry.value = KhizrSmartActionsHelper.readDeviceTelemetry(context)
    }

    fun toggleAllowedNotificationPackage(packageName: String, allowed: Boolean) {
        viewModelScope.launch {
            prefsRepo.toggleAllowedNotificationPackage(packageName, allowed)
        }
    }

    fun requestNotificationReplyConfirmation(item: KhizrNotificationItem, draftText: String) {
        val clean = draftText.trim()
        if (clean.isEmpty()) return
        pendingNotificationReply.value = PendingNotificationReply(
            notificationKey = item.key,
            appName = item.appName,
            title = item.title,
            replyText = clean
        )
    }

    fun cancelNotificationReplyConfirmation() {
        pendingNotificationReply.value = null
    }

    fun confirmAndSendNotificationReply() {
        val pending = pendingNotificationReply.value ?: return
        pendingNotificationReply.value = null
        KhizrNotificationBridge.sendConfirmedReply(pending.notificationKey, pending.replyText)
            .onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to send notification reply."
            }
    }

    fun summarizeSelectedNotificationsInChat(context: Context) {
        refreshSmartTelemetry(context)
        navigateTo(KhizrDestination.AI_CHAT)
        sendMessage("Read my notifications")
    }

    fun resolveAutomationConfirmation(approved: Boolean) {
        automationEngine.resolveConfirmation(approved)
    }

    fun stopAutomationImmediately() {
        automationEngine.cancelImmediately()
        activeControlTask.value = null
    }

    private suspend fun formatAutomationReply(
        summary: AutomationRunSummary,
        userPrompt: String,
        languageMode: LanguageMode
    ): String {
        if (summary.capturedScreenText != null) {
            return aiRepo.summarizeScreenContent(
                screenContent = summary.capturedScreenText,
                userRequest = userPrompt,
                languageMode = languageMode
            )
        }
        if (summary.requestedNotificationSummary) {
            return buildNotificationSummaryReply(languageMode)
        }
        val joined = summary.outputMessages.filter { it.isNotBlank() }.joinToString("\n")
        return if (joined.isNotBlank()) joined else "Assistant task completed."
    }

    private suspend fun buildNotificationSummaryReply(languageMode: LanguageMode): String {
        val isListenerEnabled = deviceTelemetry.value.isNotificationListenerEnabled ||
            KhizrNotificationBridge.isServiceConnected.value
        if (!isListenerEnabled) {
            return when (languageMode) {
                LanguageMode.URDU ->
                    "نوٹیفیکیشن پڑھنے کے لیے براہِ کرم Mobile Control > Alerts میں جا کر Notification Access کی اجازت آن کریں۔"
                LanguageMode.ROMAN_URDU ->
                    "Notifications parhne ke liye pehle Mobile Control > Alerts mein ja kar Notification Access allow karein."
                LanguageMode.ENGLISH, LanguageMode.AUTO ->
                    "Notification Access is not enabled yet. Open Mobile Control > Alerts to grant Notification Listener permission."
            }
        }
        val allowed = preferences.value.allowedNotificationPackages
        if (allowed.isEmpty()) {
            return when (languageMode) {
                LanguageMode.URDU ->
                    "آپ نے ابھی کسی ایپ کی نوٹیفیکیشن منتخب نہیں کی۔ براہِ کرم Mobile Control > Alerts میں مطلوبہ ایپس منتخب کریں۔"
                LanguageMode.ROMAN_URDU ->
                    "Aap ne abhi koi app monitor karne ke liye select nahi ki. Mobile Control > Alerts mein ja kar allowed apps select karein."
                LanguageMode.ENGLISH, LanguageMode.AUTO ->
                    "No apps are selected for notification monitoring yet. Choose which apps KHIZR can summarize under Mobile Control > Alerts."
            }
        }
        val items = KhizrNotificationBridge.notifications.value
        if (items.isEmpty()) {
            return when (languageMode) {
                LanguageMode.URDU -> "آپ کی منتخب کردہ ایپس کی اس وقت کوئی فعال نوٹیفیکیشن موجود نہیں ہے۔"
                LanguageMode.ROMAN_URDU -> "Aap ki selected apps ki is waqt koi active notification nahi hai."
                LanguageMode.ENGLISH, LanguageMode.AUTO ->
                    "There are no active notifications from your selected apps right now."
            }
        }
        return aiRepo.summarizeNotifications(items, languageMode)
    }

    override fun onCleared() {
        super.onCleared()
        automationEngine.cancelImmediately()
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        activeImageJob?.cancel()
        voiceStartJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.release()
        ttsEngine.release()
    }
}
