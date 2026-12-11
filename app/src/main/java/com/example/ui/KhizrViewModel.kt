package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.KhizrLatencyTracker
import com.example.core.LatencyStage
import com.example.data.ai.AttachmentLoadResult
import com.example.data.ai.KhizrAiRepository
import com.example.data.ai.KhizrImageRepository
import com.example.data.ai.KhizrImageState
import com.example.data.ai.KhizrMediaDocumentHelper
import com.example.data.ai.KhizrPendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrDatabase
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrNoteEntity
import com.example.data.local.KhizrNotesRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.AssistantStatus
import com.example.model.BuilderStudioState
import com.example.model.BuilderTargetType
import com.example.model.KhizrDestination
import com.example.model.KhizrTab
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceInputEngine
import com.example.smart.AppMatchResolution
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationRunSummary
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrAutomationEngine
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
    private val notesRepo = KhizrNotesRepository(database.khizrDao())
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
    private val pendingAttachment = MutableStateFlow<KhizrPendingAttachment?>(null)
    private val builderState = MutableStateFlow(BuilderStudioState())
    private val sharedIncomingText = MutableStateFlow<String?>(null)
    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val deviceTelemetry = MutableStateFlow(DeviceTelemetryState())
    private val activeControlTask = MutableStateFlow<String?>(null)
    private val pendingAppDisambiguation = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isTorchOn = MutableStateFlow(false)
    private val automationEngine = KhizrAutomationEngine(application)

    private var activeGenerationJob: Job? = null
    private var activeTranscriptionJob: Job? = null
    private var activeImageJob: Job? = null
    private var activeBuilderJob: Job? = null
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

    private val allNotes = notesRepo.notes.stateIn(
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
        val telemetry: DeviceTelemetryState,
        val activeControlTask: String?,
        val pendingDisambiguation: List<InstalledAppInfo>,
        val automation: AutomationExecutionState,
        val torchOn: Boolean
    )

    private data class WorkspaceSlice(
        val notes: List<KhizrNoteEntity>,
        val sharedText: String?,
        val pendingAttachment: KhizrPendingAttachment?,
        val builder: BuilderStudioState
    )

    private data class InferenceSlice(
        val streamingReply: String,
        val lastUserUtterance: String,
        val isGenerating: Boolean,
        val isTranscribing: Boolean,
        val hasMicPermission: Boolean,
        val errorMessage: String?,
        val wakeAndMedia: WakeAndMediaSlice,
        val device: DeviceSlice,
        val workspace: WorkspaceSlice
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

    private val hardwareControlSlice = combine(
        automationEngine.state,
        isTorchOn
    ) { auto, torch -> auto to torch }

    private val deviceSlice = combine(
        installedApps,
        deviceTelemetry,
        activeControlTask,
        pendingAppDisambiguation,
        hardwareControlSlice
    ) { apps, tel, task, disambig, (auto, torch) ->
        DeviceSlice(
            apps = apps,
            telemetry = tel,
            activeControlTask = task,
            pendingDisambiguation = disambig,
            automation = auto,
            torchOn = torch
        )
    }

    private val generationSlice = combine(
        streamingReply,
        lastUserUtterance,
        isGenerating,
        isTranscribing,
        hasMicPermission
    ) { reply, lastUtt, gen, trans, mic ->
        listOf(reply, lastUtt, gen, trans, mic)
    }

    private val workspaceSlice = combine(
        allNotes,
        sharedIncomingText,
        pendingAttachment,
        builderState,
        ::WorkspaceSlice
    )

    private val inferenceSlice = combine(
        generationSlice,
        errorMessage,
        wakeAndMediaSlice,
        deviceSlice,
        workspaceSlice
    ) { gen, err, wakeMedia, dev, workspace ->
        InferenceSlice(
            streamingReply = gen[0] as String,
            lastUserUtterance = gen[1] as String,
            isGenerating = gen[2] as Boolean,
            isTranscribing = gen[3] as Boolean,
            hasMicPermission = gen[4] as Boolean,
            errorMessage = err,
            wakeAndMedia = wakeMedia,
            device = dev,
            workspace = workspace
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
            notes = inf.workspace.notes,
            sharedIncomingText = inf.workspace.sharedText,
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
            pendingAttachment = inf.workspace.pendingAttachment,
            builderState = inf.workspace.builder,
            installedApps = inf.device.apps,
            deviceTelemetry = inf.device.telemetry,
            activeControlTask = inf.device.activeControlTask,
            pendingAppDisambiguation = inf.device.pendingDisambiguation,
            automationState = inf.device.automation,
            isTorchOn = inf.device.torchOn,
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
        val currentAttachment = pendingAttachment.value
        if ((prompt.isEmpty() && currentAttachment == null) || isGenerating.value) return

        if (currentAttachment != null && explicitAppChoice == null) {
            analyzePendingAttachment(question = prompt, attachmentOverride = currentAttachment)
            return
        }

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
                        // Intent-Based Smart Automation & Device Controls (Option 3 — Play-safe across all builds)
                        val deterministicPlan = KhizrAppCommandEngine.parseAutomationPlan(prompt)
                        val automationPlan = deterministicPlan ?: if (
                            KhizrAppCommandEngine.hasIndirectAutomationCue(prompt)
                        ) {
                            activeControlTask.value = "Planning smart actions via Gemini…"
                            val appsNow = ensureInstalledAppsLoaded()
                            aiRepo.planAutomationSteps(prompt, appsNow.map { it.label })
                        } else {
                            null
                        }

                        if (!automationPlan.isNullOrEmpty()) {
                            val appsNow = ensureInstalledAppsLoaded()
                            val summary = automationEngine.executePlan(
                                goal = prompt,
                                initialSteps = automationPlan,
                                installedApps = appsNow,
                                onTorchStateChanged = { isTorchOn.value = it },
                                onSaveNote = { title, content, isTodo ->
                                    notesRepo.addNote(title, content, isTodo)
                                }
                            )
                            deviceTelemetry.value = KhizrSmartActionsHelper.readDeviceTelemetry(getApplication())
                            val replyText = formatAutomationReply(summary)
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

    fun attachVisionPhoto(uri: Uri) {
        viewModelScope.launch {
            val bitmap = imageRepo.loadBitmapFromUri(getApplication(), uri)
            if (bitmap != null) {
                selectedSourceBitmap.value = bitmap
                pendingAttachment.value = KhizrPendingAttachment.Photo(bitmap = bitmap)
                imageState.value = KhizrImageState.Idle
            } else {
                errorMessage.value = "Unable to decode the selected photo."
            }
        }
    }

    fun attachVideoUri(uri: Uri) {
        viewModelScope.launch {
            activeControlTask.value = "Loading selected video…"
            when (val res = KhizrMediaDocumentHelper.loadVideoFromUri(getApplication(), uri)) {
                is AttachmentLoadResult.Success -> {
                    pendingAttachment.value = res.attachment
                    errorMessage.value = null
                }
                is AttachmentLoadResult.Error -> {
                    errorMessage.value = res.message
                }
            }
            activeControlTask.value = null
        }
    }

    fun attachDocumentUri(uri: Uri) {
        viewModelScope.launch {
            activeControlTask.value = "Reading selected document…"
            when (val res = KhizrMediaDocumentHelper.loadDocumentFromUri(getApplication(), uri)) {
                is AttachmentLoadResult.Success -> {
                    pendingAttachment.value = res.attachment
                    errorMessage.value = null
                }
                is AttachmentLoadResult.Error -> {
                    errorMessage.value = res.message
                }
            }
            activeControlTask.value = null
        }
    }

    fun clearAttachment() {
        pendingAttachment.value = null
    }

    fun clearVisionPhoto() {
        clearAttachment()
    }

    fun askAboutAttachedPhoto(
        question: String,
        bitmapOverride: Bitmap? = null
    ) {
        val bitmap = bitmapOverride
            ?: (pendingAttachment.value as? KhizrPendingAttachment.Photo)?.bitmap
            ?: selectedSourceBitmap.value
            ?: run {
                errorMessage.value = "Attach a photo first to analyze it with KHIZR Vision."
                return
            }
        analyzePendingAttachment(
            question = question,
            attachmentOverride = KhizrPendingAttachment.Photo(bitmap = bitmap)
        )
    }

    fun analyzePendingAttachment(
        question: String,
        attachmentOverride: KhizrPendingAttachment? = null
    ) {
        val attachment = attachmentOverride ?: pendingAttachment.value ?: run {
            errorMessage.value = "Attach a photo, video, or document first."
            return
        }
        if (isGenerating.value) return

        val defaultQuestion = when (attachment) {
            is KhizrPendingAttachment.Photo ->
                "Analyze this photo or document and summarize its key information."
            is KhizrPendingAttachment.Video ->
                "Analyze this video (${attachment.fileName}) and explain what happens, spoken content, and key takeaways."
            is KhizrPendingAttachment.Document ->
                "Read and analyze the document \"${attachment.fileName}\" and summarize its key points clearly."
        }
        val cleanQuestion = question.trim().ifBlank { defaultQuestion }
        val userDisplayContent = when (attachment) {
            is KhizrPendingAttachment.Photo -> cleanQuestion
            is KhizrPendingAttachment.Video -> "[Video: ${attachment.fileName}]\n$cleanQuestion"
            is KhizrPendingAttachment.Document -> "[Document: ${attachment.fileName}]\n$cleanQuestion"
        }

        ttsEngine.stop()
        errorMessage.value = null
        lastUserUtterance.value = cleanQuestion
        isGenerating.value = true
        streamingReply.value = ""
        pendingAttachment.value = null

        val existingSessionId = activeSessionId.value
        val currentPrefs = preferences.value
        val currentLang = currentPrefs.languageMode

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                val savedImagePath = withContext(Dispatchers.IO) {
                    when (attachment) {
                        is KhizrPendingAttachment.Photo -> runCatching {
                            imageRepo.saveBitmapToInternalStorage(getApplication(), attachment.bitmap)
                        }.getOrNull()
                        is KhizrPendingAttachment.Video -> attachment.thumbnail?.let { thumb ->
                            runCatching {
                                imageRepo.saveBitmapToInternalStorage(getApplication(), thumb)
                            }.getOrNull()
                        }
                        is KhizrPendingAttachment.Document -> null
                    }
                }

                val priorHistory = if (existingSessionId == null) {
                    emptyList()
                } else {
                    withContext(Dispatchers.IO) {
                        historyRepo.getMessagesOnce(existingSessionId)
                    }
                }
                val resolvedSessionId = withContext(Dispatchers.IO) {
                    val id = existingSessionId ?: historyRepo.createSession(
                        firstUserMessage = userDisplayContent,
                        languageMode = currentLang
                    )
                    historyRepo.appendMessage(
                        sessionId = id,
                        role = ChatMessageEntity.ROLE_USER,
                        content = userDisplayContent,
                        languageTag = currentLang.code,
                        imagePath = savedImagePath
                    )
                    id
                }
                if (activeSessionId.value == null) {
                    activeSessionId.value = resolvedSessionId
                }

                val analysisReply = when (attachment) {
                    is KhizrPendingAttachment.Photo -> aiRepo.analyzeImageWithGemini(
                        bitmap = attachment.bitmap,
                        question = cleanQuestion,
                        languageMode = currentLang,
                        responseStyle = currentPrefs.responseStyle,
                        onPartialUpdate = { partial -> streamingReply.value = partial }
                    )
                    is KhizrPendingAttachment.Video -> {
                        activeControlTask.value = "Uploading & analyzing video via Gemini…"
                        val videoBytes = KhizrMediaDocumentHelper.readBoundedBytes(getApplication(), attachment.uri)
                            ?: throw IllegalStateException("Video exceeds 18 MB limit or could not be read.")
                        aiRepo.analyzeVideoWithGemini(
                            videoBytes = videoBytes,
                            mimeType = attachment.mimeType,
                            fileName = attachment.fileName,
                            question = cleanQuestion,
                            languageMode = currentLang,
                            responseStyle = currentPrefs.responseStyle,
                            onPartialUpdate = { partial -> streamingReply.value = partial }
                        )
                    }
                    is KhizrPendingAttachment.Document -> {
                        activeControlTask.value = "Reading & analyzing ${attachment.fileName}…"
                        val pdfBytes = if (attachment.isPdf) {
                            KhizrMediaDocumentHelper.readBoundedBytes(getApplication(), attachment.uri)
                                ?: throw IllegalStateException("PDF exceeds 18 MB limit or could not be read.")
                        } else {
                            null
                        }
                        aiRepo.analyzeDocumentWithGemini(
                            fileName = attachment.fileName,
                            mimeType = attachment.mimeType,
                            pdfBytes = pdfBytes,
                            extractedText = attachment.extractedText,
                            question = cleanQuestion,
                            languageMode = currentLang,
                            responseStyle = currentPrefs.responseStyle,
                            onPartialUpdate = { partial -> streamingReply.value = partial }
                        )
                    }
                }

                if (analysisReply.isBlank()) {
                    errorMessage.value = "KHIZR returned an empty analysis. Please try again."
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
                            content = userDisplayContent,
                            languageTag = currentLang.code,
                            imagePath = savedImagePath
                        )
                    )
                    inMemoryMessages.add(
                        ChatMessageEntity(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_MODEL,
                            content = analysisReply,
                            languageTag = currentLang.code
                        )
                    )
                    launch(Dispatchers.IO) {
                        historyRepo.appendMessage(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_MODEL,
                            content = analysisReply,
                            languageTag = currentLang.code
                        )
                    }
                    if (currentPrefs.autoSpeak) {
                        KhizrWakeWordService.pauseForActiveCapture()
                        ttsEngine.speak(
                            text = analysisReply,
                            languageMode = currentLang,
                            pitch = currentPrefs.voicePitch,
                            rate = currentPrefs.voiceRate
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                errorMessage.value = "Multimodal analysis timed out. Please try a shorter file or retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "KHIZR multimodal analysis failed", e)
                errorMessage.value = e.localizedMessage
                    ?: "Unable to analyze the selected file right now."
            } finally {
                activeControlTask.value = null
                streamingReply.value = ""
                isGenerating.value = false
            }
        }
    }

    fun selectBuilderTarget(targetType: BuilderTargetType) {
        val current = builderState.value
        if (current.targetType == targetType) return
        builderState.value = current.copy(
            targetType = targetType,
            error = null
        )
    }

    fun updateBuilderPrompt(prompt: String) {
        builderState.value = builderState.value.copy(prompt = prompt, error = null)
    }

    fun generateBuilderProject(
        targetType: BuilderTargetType = builderState.value.targetType,
        prompt: String = builderState.value.prompt
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            builderState.value = builderState.value.copy(
                error = "Please describe the website, game, or Android app screen you want KHIZR to build."
            )
            return
        }
        activeBuilderJob?.cancel()
        val cleanTitle = cleanPrompt.lineSequence().firstOrNull()?.take(42).orEmpty().ifBlank {
            targetType.displayName
        }
        builderState.value = builderState.value.copy(
            targetType = targetType,
            prompt = cleanPrompt,
            isGenerating = true,
            generatedTitle = cleanTitle,
            generatedCode = "",
            error = null
        )
        val currentLang = preferences.value.languageMode
        activeBuilderJob = viewModelScope.launch {
            try {
                val finalCode = aiRepo.generateBuilderProject(
                    targetType = targetType,
                    prompt = cleanPrompt,
                    languageMode = currentLang,
                    onPartialUpdate = { partial ->
                        builderState.value = builderState.value.copy(generatedCode = partial)
                    }
                )
                if (finalCode.isBlank()) {
                    builderState.value = builderState.value.copy(
                        isGenerating = false,
                        error = "Builder returned empty output. Please refine your prompt and try again."
                    )
                } else {
                    builderState.value = builderState.value.copy(
                        isGenerating = false,
                        generatedCode = finalCode,
                        error = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                builderState.value = builderState.value.copy(
                    isGenerating = false,
                    error = "Builder generation timed out. Try a simpler prompt or retry."
                )
            } catch (e: CancellationException) {
                builderState.value = builderState.value.copy(isGenerating = false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Builder project generation failed", e)
                builderState.value = builderState.value.copy(
                    isGenerating = false,
                    error = e.localizedMessage ?: "Failed to generate project code."
                )
            }
        }
    }

    fun stopBuilderGeneration() {
        activeBuilderJob?.cancel()
        builderState.value = builderState.value.copy(isGenerating = false)
    }

    fun clearBuilderProject() {
        activeBuilderJob?.cancel()
        builderState.value = BuilderStudioState(targetType = builderState.value.targetType)
    }

    fun saveBuilderProjectToNotes(onSaved: () -> Unit = {}) {
        val current = builderState.value
        if (current.generatedCode.isBlank()) return
        val title = "[${current.targetType.displayName}] ${current.generatedTitle}".take(64)
        viewModelScope.launch(Dispatchers.IO) {
            notesRepo.addNote(
                title = title,
                content = current.generatedCode,
                isTodo = false
            )
            withContext(Dispatchers.Main) {
                onSaved()
            }
        }
    }

    fun addNoteOrTodo(title: String, content: String, isTodo: Boolean) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            notesRepo.addNote(title = title, content = clean, isTodo = isTodo)
        }
    }

    fun toggleNoteDone(noteId: Long, isDone: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            notesRepo.toggleDone(noteId, isDone)
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            notesRepo.deleteNote(noteId)
        }
    }

    fun clearCompletedTodos() {
        viewModelScope.launch(Dispatchers.IO) {
            notesRepo.clearCompletedTodos()
        }
    }

    fun handleSharedIncomingText(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        sharedIncomingText.value = clean
        if (currentDestination.value == KhizrDestination.SPLASH) {
            backStack.clear()
            currentDestination.value = KhizrDestination.AI_CHAT
        } else {
            navigateTo(KhizrDestination.AI_CHAT)
        }
    }

    fun dismissSharedIncomingText() {
        sharedIncomingText.value = null
    }

    fun runSharedTextAction(instructionPrefix: String) {
        val shared = sharedIncomingText.value?.trim().orEmpty()
        sharedIncomingText.value = null
        if (shared.isEmpty()) return
        navigateTo(KhizrDestination.AI_CHAT)
        sendMessage("$instructionPrefix\n\n$shared")
    }

    fun saveSharedTextAsNote() {
        val shared = sharedIncomingText.value?.trim().orEmpty()
        sharedIncomingText.value = null
        if (shared.isEmpty()) return
        addNoteOrTodo(title = shared.lineSequence().firstOrNull()?.take(48).orEmpty(), content = shared, isTodo = false)
        navigateTo(KhizrDestination.NOTES)
    }

    fun handleWidgetLaunchAction(action: String) {
        if (currentDestination.value == KhizrDestination.SPLASH) {
            backStack.clear()
            currentDestination.value = KhizrDestination.DASHBOARD
        }
        val micGranted = ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasMicPermission.value = micGranted

        when (action.lowercase(Locale.ROOT)) {
            "voice" -> {
                navigateTo(KhizrDestination.VOICE_ASSISTANT)
                if (micGranted) {
                    startVoiceListening(openListeningScreen = false)
                }
            }
            "chat" -> navigateTo(KhizrDestination.AI_CHAT)
            "smart_actions" -> navigateTo(KhizrDestination.SMART_ACTIONS)
            "notes" -> navigateTo(KhizrDestination.NOTES)
            else -> navigateTo(KhizrDestination.DASHBOARD)
        }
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
        pendingAttachment.value = null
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

    fun resolveAutomationConfirmation(approved: Boolean) {
        automationEngine.resolveConfirmation(approved)
    }

    fun stopAutomationImmediately() {
        automationEngine.cancelImmediately()
        activeControlTask.value = null
    }

    private fun formatAutomationReply(summary: AutomationRunSummary): String {
        val joined = summary.outputMessages.filter { it.isNotBlank() }.joinToString("\n")
        return if (joined.isNotBlank()) joined else "Smart action completed."
    }

    override fun onCleared() {
        super.onCleared()
        automationEngine.cancelImmediately()
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        activeImageJob?.cancel()
        activeBuilderJob?.cancel()
        voiceStartJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.release()
        ttsEngine.release()
    }
}
