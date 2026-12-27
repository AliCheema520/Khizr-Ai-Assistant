package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.KhizrAuthManager
import com.example.core.KhizrAssistantRuntime
import com.example.core.KhizrConnectivitySnapshot
import com.example.data.ai.AttachmentLoadResult
import com.example.data.ai.KhizrImageState
import com.example.data.ai.KhizrMediaDocumentHelper
import com.example.data.ai.KhizrPendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.KhizrNoteEntity
import com.example.model.AssistantStatus
import com.example.model.BuilderStudioState
import com.example.model.BuilderTargetType
import com.example.model.KhizrDestination
import com.example.model.KhizrTab
import com.example.model.KhizrUserPreferences
import com.example.model.KhizrUserProfile
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceGender
import com.example.model.VoiceInputEngine
import com.example.intelligence.SecurityActionAuditEntry
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationTaskRecord
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrContactResolver
import com.example.smart.KhizrSmartActionsHelper
import com.example.smart.PendingActionClarification
import com.example.smart.PendingContactDisambiguation
import com.example.smart.ResolvedContact
import com.example.smart.VoiceActionHistoryEntry
import com.example.vision.ScreenUnderstandingUiState
import com.example.voice.AlwaysActivePhase
import com.example.voice.BatteryOemReadinessState
import com.example.voice.KhizrBatteryOemHelper
import com.example.voice.KhizrNotificationReaderService
import com.example.voice.KhizrWakeWordService
import com.example.voice.SpeechRecognitionPhase
import com.example.weather.WeatherUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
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
class KhizrViewModel(
    application: Application,
    val currentUserId: String = ""
) : AndroidViewModel(application) {

    private val runtime = KhizrAssistantRuntime.getInstance(application)

    private val historyRepo = runtime.historyRepo
    private val notesRepo = runtime.notesRepo
    private val prefsRepo = runtime.prefsRepo
    private val profileRepo = runtime.profileRepo
    private val aiRepo = runtime.aiRepo
    private val imageRepo = runtime.imageRepo
    private val audioRecorder = runtime.audioRecorder
    private val speechRecognizer = runtime.speechRecognizer
    private val ttsEngine = runtime.ttsEngine
    private val automationEngine = runtime.automationEngine

    private val errorMessage = runtime.errorMessage
    private val currentDestination = MutableStateFlow(KhizrDestination.DASHBOARD)
    private val backStack = mutableListOf<KhizrDestination>()
    private val returnDestinationAfterListening = MutableStateFlow<KhizrDestination?>(null)

    private val _isSavingProfile = MutableStateFlow(false)
    private val _profileSaveError = MutableStateFlow<String?>(null)
    private val _voicePreviewId = MutableStateFlow<String?>(null)
    private val _previewThemeCustomization = MutableStateFlow<com.example.ui.theme.KhizrThemeCustomization?>(null)

    private val activeSessionId = runtime.activeSessionId
    private val streamingReply = runtime.streamingReply
    private val lastUserUtterance = runtime.lastUserUtterance
    private val isGenerating = runtime.isGenerating
    private val isTranscribing = runtime.isTranscribing
    private val hasMicPermission = runtime.hasMicPermission
    private val imageState = runtime.imageState
    private val selectedSourceBitmap = runtime.selectedSourceBitmap
    private val pendingAttachment = runtime.pendingAttachment
    private val builderState = runtime.builderState
    private val sharedIncomingText = runtime.sharedIncomingText
    private val installedApps = runtime.installedApps
    private val deviceTelemetry = runtime.deviceTelemetry
    private val activeControlTask = runtime.activeControlTask
    private val pendingAppDisambiguation = runtime.pendingAppDisambiguation
    private val pendingContactDisambiguation = runtime.pendingContactDisambiguation
    private val pendingActionClarification = runtime.pendingActionClarification
    private val actionHistory = runtime.intelligenceHub.security.actionHistory
    private val isTorchOn = runtime.isTorchOn
    private val hasContactsPermissionState = MutableStateFlow(KhizrContactResolver.hasContactsPermission(application))
    private val notificationReaderEnabledState = MutableStateFlow(KhizrNotificationReaderService.isListenerEnabled(application))

    init {
        if (currentUserId.isNotBlank()) {
            runtime.bindAuthenticatedUser(currentUserId)
        }
        viewModelScope.launch {
            runtime.listeningScreenRequested.collect {
                if (currentDestination.value != KhizrDestination.LISTENING &&
                    currentDestination.value != KhizrDestination.SPLASH
                ) {
                    returnDestinationAfterListening.value = currentDestination.value
                    currentDestination.value = KhizrDestination.LISTENING
                }
            }
        }
        viewModelScope.launch {
            combine(speechRecognizer.isListening, audioRecorder.isRecording) { sr, rec -> sr || rec }
                .collect { active ->
                    if (!active && currentDestination.value == KhizrDestination.LISTENING) {
                        restoreFromListeningIfNeeded()
                    }
                }
        }
        viewModelScope.launch {
            combine(ttsEngine.isSpeaking, ttsEngine.isPreparingSpeech) { speaking, preparing ->
                speaking || preparing
            }.collect { busy ->
                if (!busy) {
                    _voicePreviewId.value = null
                }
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

    private val allSessions = (
        if (currentUserId.isNotBlank()) historyRepo.observeSessionsForUser(currentUserId)
        else historyRepo.sessions
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val allNotes = (
        if (currentUserId.isNotBlank()) notesRepo.observeNotesForUser(currentUserId)
        else notesRepo.notes
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val preferences = runtime.preferences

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

    private data class AlwaysActiveSlice(
        val connectivity: KhizrConnectivitySnapshot,
        val geminiConnected: Boolean,
        val phase: AlwaysActivePhase,
        val isPaused: Boolean,
        val batteryOem: BatteryOemReadinessState
    )

    private data class WakeAndMediaSlice(
        val isWakeRunning: Boolean,
        val wakeNote: String,
        val wakeHeard: String,
        val imgState: KhizrImageState,
        val sourceBitmap: Bitmap?,
        val alwaysActive: AlwaysActiveSlice
    )

    private data class DeviceSlice(
        val apps: List<InstalledAppInfo>,
        val telemetry: DeviceTelemetryState,
        val activeControlTask: String?,
        val pendingDisambiguation: List<InstalledAppInfo>,
        val pendingClarification: PendingActionClarification?,
        val recentAudit: List<SecurityActionAuditEntry>,
        val automation: AutomationExecutionState,
        val torchOn: Boolean,
        val pendingContactDisambiguation: PendingContactDisambiguation?,
        val taskHistory: List<AutomationTaskRecord>,
        val weatherState: WeatherUiState,
        val screenCaptureState: ScreenUnderstandingUiState,
        val continuousVoiceMode: Boolean,
        val voiceActionHistory: List<VoiceActionHistoryEntry>,
        val pendingScreenConsentQuestion: String?,
        val pendingContactsPermissionPrompt: String?,
        val hasContactsPermission: Boolean,
        val isNotificationReaderEnabled: Boolean
    )

    private data class ProfileSlice(
        val activeProfile: KhizrUserProfile?,
        val isProfileLoading: Boolean,
        val isSavingProfile: Boolean,
        val profileSaveError: String?,
        val voicePreviewId: String?,
        val entitlementState: com.example.ui.theme.KhizrEntitlementState,
        val previewThemeCustomization: com.example.ui.theme.KhizrThemeCustomization?
    )

    private data class WorkspaceSlice(
        val notes: List<KhizrNoteEntity>,
        val sharedText: String?,
        val pendingAttachment: KhizrPendingAttachment?,
        val builder: BuilderStudioState,
        val profile: ProfileSlice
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

    private val alwaysActiveSlice = combine(
        runtime.networkMonitor.snapshot,
        runtime.geminiConnectionReady,
        runtime.alwaysActivePhase,
        runtime.isPausedByUser,
        runtime.batteryOemReadiness,
        ::AlwaysActiveSlice
    )

    private val wakeBaseSlice = combine(
        KhizrWakeWordService.isServiceRunning,
        KhizrWakeWordService.lastStatusNote,
        KhizrWakeWordService.lastHeardSnippet,
        imageState,
        selectedSourceBitmap
    ) { running, note, heard, img, bmp ->
        listOf<Any?>(running, note, heard, img, bmp)
    }

    private val wakeAndMediaSlice = combine(
        wakeBaseSlice,
        alwaysActiveSlice
    ) { base, aa ->
        WakeAndMediaSlice(
            isWakeRunning = base[0] as Boolean,
            wakeNote = base[1] as String,
            wakeHeard = base[2] as String,
            imgState = base[3] as KhizrImageState,
            sourceBitmap = base[4] as Bitmap?,
            alwaysActive = aa
        )
    }

    private val extendedFeatureSliceA = combine(
        pendingContactDisambiguation,
        automationEngine.taskHistory,
        runtime.weatherState,
        runtime.screenCaptureState,
        runtime.continuousVoiceMode
    ) { contactDisambig, tasks, weather, screen, continuous ->
        listOf<Any?>(contactDisambig, tasks, weather, screen, continuous)
    }

    private val extendedFeatureSliceB = combine(
        runtime.voiceActionHistory,
        runtime.needsScreenShareConsentPrompt,
        runtime.needsContactsPermissionPrompt,
        hasContactsPermissionState,
        notificationReaderEnabledState
    ) { voiceHist, screenPrompt, contactsPrompt, contactsGranted, notifEnabled ->
        listOf<Any?>(voiceHist, screenPrompt, contactsPrompt, contactsGranted, notifEnabled)
    }

    private val hardwareControlSlice = combine(
        automationEngine.state,
        isTorchOn,
        pendingActionClarification,
        actionHistory,
        combine(extendedFeatureSliceA, extendedFeatureSliceB) { a, b -> a + b }
    ) { auto, torch, clarification, audit, ext ->
        listOf<Any?>(auto, torch, clarification, audit) + ext
    }

    @Suppress("UNCHECKED_CAST")
    private val deviceSlice = combine(
        installedApps,
        deviceTelemetry,
        activeControlTask,
        pendingAppDisambiguation,
        hardwareControlSlice
    ) { apps, tel, task, disambig, hw ->
        DeviceSlice(
            apps = apps,
            telemetry = tel,
            activeControlTask = task,
            pendingDisambiguation = disambig,
            pendingClarification = hw[2] as PendingActionClarification?,
            recentAudit = hw[3] as List<SecurityActionAuditEntry>,
            automation = hw[0] as AutomationExecutionState,
            torchOn = hw[1] as Boolean,
            pendingContactDisambiguation = hw[4] as PendingContactDisambiguation?,
            taskHistory = hw[5] as List<AutomationTaskRecord>,
            weatherState = hw[6] as WeatherUiState,
            screenCaptureState = hw[7] as ScreenUnderstandingUiState,
            continuousVoiceMode = hw[8] as Boolean,
            voiceActionHistory = hw[9] as List<VoiceActionHistoryEntry>,
            pendingScreenConsentQuestion = hw[10] as String?,
            pendingContactsPermissionPrompt = hw[11] as String?,
            hasContactsPermission = hw[12] as Boolean,
            isNotificationReaderEnabled = hw[13] as Boolean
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

    private val profileBaseSlice = combine(
        runtime.activeProfile,
        runtime.isProfileLoading,
        _isSavingProfile,
        _profileSaveError,
        _voicePreviewId
    ) { profile, loading, saving, saveErr, previewId ->
        listOf<Any?>(profile, loading, saving, saveErr, previewId)
    }

    private val profileSlice = combine(
        profileBaseSlice,
        runtime.entitlementState,
        _previewThemeCustomization
    ) { base, entitlement, previewTheme ->
        ProfileSlice(
            activeProfile = base[0] as KhizrUserProfile?,
            isProfileLoading = base[1] as Boolean,
            isSavingProfile = base[2] as Boolean,
            profileSaveError = base[3] as String?,
            voicePreviewId = base[4] as String?,
            entitlementState = entitlement,
            previewThemeCustomization = previewTheme
        )
    }

    private val workspaceSlice = combine(
        allNotes,
        sharedIncomingText,
        pendingAttachment,
        builderState,
        profileSlice,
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

        val aa = inf.wakeAndMedia.alwaysActive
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
            activeProfile = inf.workspace.profile.activeProfile,
            isProfileLoading = inf.workspace.profile.isProfileLoading,
            isSavingProfile = inf.workspace.profile.isSavingProfile,
            profileSaveError = inf.workspace.profile.profileSaveError,
            voicePreviewId = inf.workspace.profile.voicePreviewId,
            entitlementState = inf.workspace.profile.entitlementState,
            previewThemeCustomization = inf.workspace.profile.previewThemeCustomization,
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
            isOnline = aa.connectivity.isOnline,
            networkLabel = aa.connectivity.networkLabel,
            isGeminiConnected = aa.geminiConnected,
            alwaysActivePhase = aa.phase,
            isAlwaysActivePaused = aa.isPaused,
            batteryOemReadiness = aa.batteryOem,
            continuousVoiceMode = inf.device.continuousVoiceMode,
            voiceActionHistory = inf.device.voiceActionHistory,
            imageState = inf.wakeAndMedia.imgState,
            selectedSourceBitmap = inf.wakeAndMedia.sourceBitmap,
            pendingAttachment = inf.workspace.pendingAttachment,
            builderState = inf.workspace.builder,
            installedApps = inf.device.apps,
            deviceTelemetry = inf.device.telemetry,
            activeControlTask = inf.device.activeControlTask,
            pendingAppDisambiguation = inf.device.pendingDisambiguation,
            pendingContactDisambiguation = inf.device.pendingContactDisambiguation,
            pendingActionClarification = inf.device.pendingClarification,
            recentActionHistory = inf.device.recentAudit,
            automationState = inf.device.automation,
            taskHistory = inf.device.taskHistory,
            weatherState = inf.device.weatherState,
            screenCaptureState = inf.device.screenCaptureState,
            pendingScreenConsentQuestion = inf.device.pendingScreenConsentQuestion,
            pendingContactsPermissionPrompt = inf.device.pendingContactsPermissionPrompt,
            hasContactsPermission = inf.device.hasContactsPermission,
            isNotificationReaderEnabled = inf.device.isNotificationReaderEnabled,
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
        runtime.updateMicPermission(granted)
    }

    fun notifyNotificationPermissionMissing() {
        runtime.notifyNotificationPermissionMissing()
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun onAppResumed(context: Context) {
        runtime.onAppResumed()
        runtime.refreshBatteryOemStatus()
        refreshSmartTelemetry(context)
        refreshPrivacyPermissionStates(context)
    }

    fun refreshPrivacyPermissionStates(context: Context) {
        hasContactsPermissionState.value = KhizrContactResolver.hasContactsPermission(context)
        notificationReaderEnabledState.value = KhizrNotificationReaderService.isListenerEnabled(context)
        runtime.updateMicPermission(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    fun onAppBackgrounded() {
        runtime.setForegroundUiVisible(false)
        // Preserve Always Active background voice cycles / TTS if user opted into Always Active!
        val alwaysActiveOn = preferences.value.alwaysActiveEnabled || preferences.value.wakeWordEnabled
        if (!alwaysActiveOn) {
            runtime.voiceStartJob?.cancel()
            runtime.activeTranscriptionJob?.cancel()
            isTranscribing.value = false
            audioRecorder.cancel()
            speechRecognizer.cancel()
            ttsEngine.stop()
        } else {
            runtime.resumeWakeServiceIfEnabled()
        }
    }

    fun onVoiceCorePressed(openListeningScreen: Boolean = false) {
        errorMessage.value = null

        if (ttsEngine.isSpeaking.value || ttsEngine.isPreparingSpeech.value) {
            ttsEngine.stop()
            runtime.resumeWakeServiceIfEnabled()
            return
        }
        if (runtime.voiceStartJob?.isActive == true) {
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
            runtime.activeTranscriptionJob?.cancel()
            isTranscribing.value = false
            return
        }
        if (isGenerating.value) {
            runtime.activeGenerationJob?.cancel()
            isGenerating.value = false
            streamingReply.value = ""
            return
        }
        startVoiceListening(openListeningScreen = openListeningScreen)
    }

    fun cancelVoiceInteraction() {
        runtime.voiceStartJob?.cancel()
        runtime.activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        restoreFromListeningIfNeeded()
        runtime.resumeWakeServiceIfEnabled()
    }

    fun startVoiceListening(openListeningScreen: Boolean = false) {
        if (!hasMicPermission.value) {
            errorMessage.value = "Microphone permission is required for voice commands."
            return
        }
        if (runtime.voiceStartJob?.isActive == true ||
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

        runtime.startCompleteCommandListening(
            fromHandsFreeWake = false,
            onBeforeErrorOrFinish = { restoreFromListeningIfNeeded() }
        )
    }

    private fun restoreFromListeningIfNeeded() {
        if (currentDestination.value == KhizrDestination.LISTENING) {
            val target = returnDestinationAfterListening.value ?: KhizrDestination.VOICE_ASSISTANT
            returnDestinationAfterListening.value = null
            currentDestination.value = target
        }
    }

    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        val currentAttachment = pendingAttachment.value
        if (currentAttachment != null) {
            analyzePendingAttachment(question = rawText.trim(), attachmentOverride = currentAttachment)
            return
        }
        runtime.submitMessageInternal(
            rawPrompt = rawText,
            fromVoice = fromVoice,
            fromHandsFreeWake = false,
            explicitAppChoice = null
        )
    }

    fun selectDisambiguationApp(app: InstalledAppInfo) {
        pendingAppDisambiguation.value = emptyList()
        runtime.submitMessageInternal(
            rawPrompt = "Open ${app.label}",
            fromVoice = false,
            fromHandsFreeWake = false,
            explicitAppChoice = app
        )
    }

    fun dismissPendingActionClarification() {
        runtime.dismissPendingActionClarification()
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
        runtime.activeImageJob?.cancel()
        runtime.activeImageJob = viewModelScope.launch {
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
        runtime.activeImageJob?.cancel()
        runtime.activeImageJob = viewModelScope.launch {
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

        runtime.activeGenerationJob?.cancel()
        runtime.activeGenerationJob = viewModelScope.launch {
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
                        languageMode = currentLang,
                        ownerUid = currentUserId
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
                    if (runtime.inMemorySessionId != resolvedSessionId) {
                        runtime.inMemorySessionId = resolvedSessionId
                        runtime.inMemoryMessages.clear()
                        runtime.inMemoryMessages.addAll(priorHistory)
                    }
                    runtime.inMemoryMessages.add(
                        ChatMessageEntity(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_USER,
                            content = userDisplayContent,
                            languageTag = currentLang.code,
                            imagePath = savedImagePath
                        )
                    )
                    runtime.inMemoryMessages.add(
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
                            rate = currentPrefs.voiceRate,
                            voiceOption = currentPrefs.selectedVoice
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
        runtime.activeBuilderJob?.cancel()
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
        runtime.activeBuilderJob = viewModelScope.launch {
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
        runtime.activeBuilderJob?.cancel()
        builderState.value = builderState.value.copy(isGenerating = false)
    }

    fun clearBuilderProject() {
        runtime.activeBuilderJob?.cancel()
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
                isTodo = false,
                ownerUid = currentUserId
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
            notesRepo.addNote(
                title = title,
                content = clean,
                isTodo = isTodo,
                ownerUid = currentUserId
            )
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
            if (currentUserId.isNotBlank()) {
                notesRepo.clearCompletedTodosForUser(currentUserId)
            } else {
                notesRepo.clearCompletedTodos()
            }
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
        val sessionId = activeSessionId.value ?: historyRepo.createSession(
            firstUserMessage = userText,
            languageMode = lang,
            ownerUid = currentUserId
        ).also {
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
        runtime.activeGenerationJob?.cancel()
        runtime.activeTranscriptionJob?.cancel()
        runtime.voiceStartJob?.cancel()
        ttsEngine.stop()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        aiRepo.resetChatSession()
        runtime.inMemorySessionId = null
        runtime.inMemoryMessages.clear()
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
                    runtime.inMemorySessionId = sessionId
                    runtime.inMemoryMessages.clear()
                    runtime.inMemoryMessages.addAll(loaded)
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
        viewModelScope.launch {
            if (currentUserId.isNotBlank()) {
                historyRepo.clearAllSessionsForUser(currentUserId)
            } else {
                historyRepo.clearAllSessions()
            }
        }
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
            voiceOption = prefs.selectedVoice,
            userInitiated = true
        )
    }

    fun stopSpeaking() {
        _voicePreviewId.value = null
        ttsEngine.stop()
        runtime.resumeWakeServiceIfEnabled()
    }

    fun testVoice() {
        previewVoice(preferences.value.selectedVoice)
    }

    fun previewVoice(
        voiceOption: KhizrVoiceOption,
        overrideLanguage: LanguageMode? = null,
        overrideDisplayName: String? = null
    ) {
        errorMessage.value = null
        KhizrWakeWordService.pauseForActiveCapture()
        val prefs = preferences.value
        val targetLang = overrideLanguage ?: prefs.languageMode
        val targetName = overrideDisplayName?.trim()?.ifBlank { null } ?: prefs.userName
        val genderWord = voiceOption.gender.displayName.lowercase(Locale.ROOT)

        val sampleLine = when (targetLang) {
            LanguageMode.URDU ->
                "السلام علیکم $targetName، میں خِضر ہوں۔ میں ${voiceOption.displayName} کی آواز میں بول رہا ہوں۔ تمام نظام فعال ہیں۔"
            LanguageMode.ROMAN_URDU ->
                "Assalam-o-Alaikum $targetName. Main Khizr hoon, aur yeh meri ${voiceOption.displayName} $genderWord voice hai. Tamaam systems online hain."
            LanguageMode.ENGLISH, LanguageMode.AUTO ->
                "Good day $targetName. I am KHIZR speaking in my ${voiceOption.displayName} $genderWord voice. All neural systems are online."
        }
        val pitch = if (voiceOption.id == prefs.preferredVoiceId && voiceOption.gender == VoiceGender.MALE) {
            prefs.voicePitch
        } else {
            voiceOption.defaultFallbackPitch
        }
        _voicePreviewId.value = voiceOption.id
        ttsEngine.speak(
            text = sampleLine,
            languageMode = targetLang,
            pitch = pitch,
            rate = prefs.voiceRate,
            voiceOption = voiceOption,
            userInitiated = true
        )
    }

    fun saveVoiceSelection(voiceOption: KhizrVoiceOption, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            prefsRepo.saveVoiceSelection(voiceOption)
            ttsEngine.warmUp(voiceOption)
            syncPreferencesToCloud(voiceOverride = voiceOption)
            onSaved()
        }
    }

    fun clearProfileSaveError() {
        _profileSaveError.value = null
    }

    fun saveUserProfile(
        fullName: String,
        preferredDisplayName: String,
        profilePictureData: String?,
        clearProfilePicture: Boolean,
        languageMode: LanguageMode,
        voiceOption: KhizrVoiceOption,
        onSaved: () -> Unit = {}
    ) {
        val cleanFull = fullName.trim()
        val cleanDisplay = preferredDisplayName.trim()
        if (cleanFull.isEmpty()) {
            _profileSaveError.value = "Please enter your full name."
            return
        }
        if (cleanDisplay.isEmpty()) {
            _profileSaveError.value = "Please enter the display name KHIZR should call you."
            return
        }
        val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) {
            _profileSaveError.value = "Please sign in with Google before saving your profile."
            return
        }

        val currentPrefs = preferences.value
        val existingProfile = runtime.activeProfile.value
        val email = existingProfile?.email ?: Firebase.auth.currentUser?.email
        val adjustedPitch = if (voiceOption.id != currentPrefs.preferredVoiceId) {
            voiceOption.defaultFallbackPitch
        } else {
            currentPrefs.voicePitch
        }

        val profile = KhizrUserProfile(
            userId = uid,
            email = email,
            fullName = cleanFull.take(80),
            preferredDisplayName = cleanDisplay.take(40),
            profilePictureData = if (clearProfilePicture) null else profilePictureData,
            preferredLanguage = languageMode.code,
            preferredVoiceId = voiceOption.id,
            preferredVoiceGender = voiceOption.gender.code,
            voiceRate = currentPrefs.voiceRate.toDouble(),
            voicePitch = adjustedPitch.toDouble(),
            autoSpeak = currentPrefs.autoSpeak,
            responseStyle = currentPrefs.responseStyle.code,
            profileCompleted = true,
            themeConfig = existingProfile?.themeConfig
        )

        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileSaveError.value = null
            val wasFirstTime = !currentPrefs.profileCompleted
            val result = profileRepo.saveUserProfile(
                profile = profile,
                clearProfilePicture = clearProfilePicture
            )
            result.onSuccess {
                prefsRepo.syncFromCloudProfile(profile)
                ttsEngine.warmUp(voiceOption)
                _isSavingProfile.value = false
                if (wasFirstTime || currentDestination.value == KhizrDestination.PROFILE_SETUP) {
                    backStack.clear()
                    currentDestination.value = KhizrDestination.DASHBOARD
                } else if (currentDestination.value == KhizrDestination.PROFILE_EDIT) {
                    navigateBack()
                }
                onSaved()
            }.onFailure { err ->
                _isSavingProfile.value = false
                val msg = err.localizedMessage ?: "Failed to save profile. Check your internet connection and try again."
                _profileSaveError.value = msg
                errorMessage.value = msg
            }
        }
    }

    fun previewThemeCustomization(customization: com.example.ui.theme.KhizrThemeCustomization) {
        val sanitized = customization.copy(
            preferLightSurface = customization.preferLightSurface && customization.themeId.supportsLightMode,
            fontScale = customization.fontScale.coerceIn(0.85f, 1.25f)
        )
        _previewThemeCustomization.value = sanitized
    }

    fun cancelThemePreview() {
        _previewThemeCustomization.value = null
    }

    fun applyThemeCustomization(
        customization: com.example.ui.theme.KhizrThemeCustomization,
        onApplied: () -> Unit = {}
    ) {
        val entitlement = runtime.entitlementState.value
        val sanitized = customization.copy(
            preferLightSurface = customization.preferLightSurface && customization.themeId.supportsLightMode,
            fontScale = customization.fontScale.coerceIn(0.85f, 1.25f)
        )
        if (!entitlement.isThemeUnlocked(sanitized.themeId)) {
            errorMessage.value = "${sanitized.themeId.displayName} is a Premium theme. Active server entitlement is required to save it."
            return
        }
        viewModelScope.launch {
            prefsRepo.saveThemeCustomization(sanitized)
            _previewThemeCustomization.value = null
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            if (uid.isNotBlank() && Firebase.auth.currentUser?.uid == uid) {
                profileRepo.updateThemeCustomization(uid, sanitized, entitlement)
                    .onFailure { err ->
                        Log.w(TAG, "Cloud theme sync failed (${err::class.java.simpleName})")
                    }
            }
            onApplied()
        }
    }

    fun resetThemeCustomization() {
        val currentId = runtime.entitlementState.value.resolvedActiveTheme(
            preferences.value.themeCustomization.themeId
        )
        val defaults = com.example.ui.theme.KhizrThemeCustomization(themeId = currentId)
        _previewThemeCustomization.value = null
        applyThemeCustomization(defaults)
    }

    fun refreshEntitlement() {
        val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) return
        viewModelScope.launch {
            runtime.refreshEntitlement(uid)
                .onFailure { err ->
                    errorMessage.value = err.localizedMessage ?: "Unable to verify theme entitlement right now."
                }
        }
    }

    fun signOut(credentialManager: CredentialManager, onSignOutComplete: () -> Unit = {}) {
        _previewThemeCustomization.value = null
        KhizrAuthManager.signOut(
            credentialManager = credentialManager,
            scope = runtime.runtimeScope,
            beforeFirebaseSignOut = { runtime.clearSessionForSignOut() },
            onSignOutComplete = onSignOutComplete
        )
    }

    private suspend fun syncPreferencesToCloud(
        languageOverride: LanguageMode? = null,
        voiceOverride: KhizrVoiceOption? = null,
        rateOverride: Float? = null,
        pitchOverride: Float? = null,
        autoSpeakOverride: Boolean? = null,
        styleOverride: ResponseStyle? = null
    ) {
        val uid = currentUserId
        if (uid.isBlank() || Firebase.auth.currentUser?.uid != uid) return
        val prefs = preferences.value
        val voice = voiceOverride ?: prefs.selectedVoice
        val result = profileRepo.updateVoiceAndLanguagePreferences(
            userId = uid,
            languageMode = languageOverride ?: prefs.languageMode,
            voiceId = voice.id,
            voiceGender = voice.gender,
            voiceRate = rateOverride ?: prefs.voiceRate,
            voicePitch = pitchOverride ?: prefs.voicePitch,
            autoSpeak = autoSpeakOverride ?: prefs.autoSpeak,
            responseStyle = styleOverride ?: prefs.responseStyle
        )
        result.onFailure { err ->
            Log.w(TAG, "Cloud preference sync failed (${err::class.java.simpleName})")
        }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch {
            prefsRepo.setLanguageMode(mode)
            syncPreferencesToCloud(languageOverride = mode)
        }
    }

    fun setVoiceInputEngine(engine: VoiceInputEngine) {
        runtime.voiceStartJob?.cancel()
        runtime.activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        audioRecorder.cancel()
        speechRecognizer.cancel()
        viewModelScope.launch { prefsRepo.setVoiceInputEngine(engine) }
    }

    fun setResponseStyle(style: ResponseStyle) {
        viewModelScope.launch {
            prefsRepo.setResponseStyle(style)
            syncPreferencesToCloud(styleOverride = style)
        }
    }

    fun setUserName(name: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            prefsRepo.setUserName(clean)
            val profile = runtime.activeProfile.value
            if (profile != null && currentUserId.isNotBlank()) {
                profileRepo.saveUserProfile(
                    profile = profile.copy(preferredDisplayName = clean),
                    clearProfilePicture = false
                )
            }
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoSpeak(enabled)
            syncPreferencesToCloud(autoSpeakOverride = enabled)
        }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch {
            prefsRepo.setVoicePitch(pitch)
            syncPreferencesToCloud(pitchOverride = pitch)
        }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch {
            prefsRepo.setVoiceRate(rate)
            syncPreferencesToCloud(rateOverride = rate)
        }
    }

    fun setWakeWordEnabled(context: Context, enabled: Boolean) {
        runtime.setAlwaysActiveEnabled(enabled)
    }

    fun setAlwaysActiveEnabled(enabled: Boolean) {
        runtime.setAlwaysActiveEnabled(enabled)
    }

    fun setAlwaysActiveGreetingEnabled(enabled: Boolean) {
        runtime.setAlwaysActiveGreetingEnabled(enabled)
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        runtime.setQuietHoursEnabled(enabled)
    }

    fun adjustQuietStartHour(deltaHours: Int) {
        val prefs = preferences.value
        val nextStart = ((prefs.quietHoursStartHour + deltaHours) % 24 + 24) % 24
        runtime.setQuietHoursWindow(nextStart, prefs.quietHoursEndHour)
    }

    fun adjustQuietEndHour(deltaHours: Int) {
        val prefs = preferences.value
        val nextEnd = ((prefs.quietHoursEndHour + deltaHours) % 24 + 24) % 24
        runtime.setQuietHoursWindow(prefs.quietHoursStartHour, nextEnd)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        KhizrBatteryOemHelper.openBatteryOptimizationSettings(context)
    }

    fun pauseAlwaysActive() {
        runtime.pauseAlwaysActive()
    }

    fun resumeAlwaysActive() {
        runtime.resumeAlwaysActive()
    }

    fun stopAlwaysActive() {
        runtime.stopAlwaysActiveCompletely()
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

    // Continuous Voice Mode (Part 2)
    fun startContinuousVoiceMode() = runtime.startContinuousVoiceMode()
    fun pauseContinuousVoiceMode() = runtime.pauseContinuousVoiceMode()
    fun resumeContinuousVoiceMode() = runtime.resumeContinuousVoiceMode()
    fun stopContinuousVoiceMode() = runtime.stopContinuousVoiceMode()

    // Contact Disambiguation & Permission Prompts (Part 1 & 13)
    fun selectContactDisambiguation(contact: ResolvedContact) = runtime.selectContactDisambiguation(contact)
    fun dismissContactDisambiguation() = runtime.dismissContactDisambiguation()
    fun dismissContactsPermissionPrompt() = runtime.dismissContactsPermissionPrompt()
    fun retryAfterContactsPermissionGranted() {
        refreshPrivacyPermissionStates(getApplication())
        runtime.retryAfterContactsPermissionGranted()
    }

    // Live Screen Understanding (Part 3)
    fun startScreenCaptureFromConsent(context: Context, resultCode: Int, data: android.content.Intent?) {
        runtime.startScreenCaptureFromConsent(context, resultCode, data)
    }
    fun stopScreenCapture(context: Context) = runtime.stopScreenCapture(context)
    fun requestScreenUnderstanding(question: String = "Meri screen ko samjho") = runtime.requestScreenQuestion(question)
    fun dismissScreenShareConsentPrompt() = runtime.dismissScreenShareConsentPrompt()

    // Live Weather Intelligence (Part 6)
    fun loadWeatherForCity(city: String) = runtime.loadWeatherForCity(city)
    fun loadWeatherForMyArea() = runtime.loadWeatherForMyArea()
    fun compareWeatherCities(firstCity: String, secondCity: String) = runtime.compareWeatherCities(firstCity, secondCity)
    fun speakActiveWeatherBrief() {
        val brief = runtime.weatherState.value.spokenSummary.orEmpty()
        if (brief.isNotBlank()) {
            speakMessage(brief)
        }
    }
}
