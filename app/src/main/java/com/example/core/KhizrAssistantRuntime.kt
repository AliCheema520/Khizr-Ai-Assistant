package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.ai.AttachmentLoadResult
import com.example.data.ai.KhizrAiRepository
import com.example.data.ai.KhizrImageRepository
import com.example.data.ai.KhizrImageState
import com.example.data.ai.KhizrMediaDocumentHelper
import com.example.data.ai.KhizrPendingAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.KhizrDatabase
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrNotesRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.data.remote.KhizrEntitlementRepository
import com.example.data.remote.KhizrProfileRepository
import com.example.data.remote.KhizrRemoteAppConfig
import com.example.data.remote.KhizrRemoteConfigRepository
import com.example.ui.theme.KhizrEntitlementState
import com.example.intelligence.KhizrIntelligenceHub
import com.example.intelligence.SecurityActionOutcome
import com.example.live.KhizrAccessibilityStore
import com.example.live.KhizrSafetyGuard
import com.example.model.BuilderStudioState
import com.example.model.KhizrUserProfile
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.VoiceInputEngine
import com.example.smart.AppMatchResolution
import com.example.smart.AutomationActionType
import com.example.smart.AutomationRunSummary
import com.example.smart.AutomationStep
import com.example.smart.AutomationStepOutcome
import com.example.smart.ClarificationResolution
import com.example.smart.ContactDisambiguationPurpose
import com.example.smart.ContactResolution
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrAutomationEngine
import com.example.smart.KhizrContactResolver
import com.example.smart.KhizrSmartActionsHelper
import com.example.smart.PendingActionClarification
import com.example.smart.PendingContactDisambiguation
import com.example.smart.ResolvedContact
import com.example.smart.SmartActionCoordinator
import com.example.smart.SmartActionReportFormatter
import com.example.smart.VoiceActionHistoryEntry
import com.example.vision.KhizrScreenCaptureManager
import com.example.vision.ScreenUnderstandingUiState
import com.example.voice.AlwaysActiveGreetingPolicy
import com.example.voice.AlwaysActivePhase
import com.example.voice.AudioCaptureResult
import com.example.voice.BatteryOemReadinessState
import com.example.voice.KhizrAlwaysActivePolicy
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrBatteryOemHelper
import com.example.voice.KhizrBootUnlockReceiver
import com.example.voice.KhizrNotificationReaderService
import com.example.voice.KhizrNotificationStore
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine
import com.example.voice.KhizrWakeWordService
import com.example.voice.TrailingCommandCompleteness
import com.example.voice.UnlockAction
import com.example.voice.VoiceConfirmationDecision
import com.example.voice.VoiceConfirmationMatcher
import com.example.weather.KhizrWeatherRepository
import com.example.weather.WeatherIntentQuery
import com.example.weather.WeatherUiState
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

private const val TAG = "KhizrAssistantRuntime"

/**
 * Process-wide singleton runtime coordinating KHIZR's Gemini connection, Room memory,
 * NetworkConnectivity monitoring, Voice Recognition, Algenib TTS, Smart Automation,
 * and Always Active background/foreground execution without duplicating engines.
 */
class KhizrAssistantRuntime private constructor(context: Context) {

    val appContext: Context = context.applicationContext
    val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database = KhizrDatabase.getInstance(appContext)
    val historyRepo = KhizrHistoryRepository(database.khizrDao())
    val notesRepo = KhizrNotesRepository(database.khizrDao())
    val prefsRepo = KhizrPreferencesRepository(appContext)
    val profileRepo: KhizrProfileRepository by lazy { KhizrProfileRepository(appContext) }
    val entitlementRepo: KhizrEntitlementRepository by lazy { KhizrEntitlementRepository(appContext) }
    val remoteConfigRepo: KhizrRemoteConfigRepository by lazy { KhizrRemoteConfigRepository(appContext) }
    val aiRepo = KhizrAiRepository()
    val imageRepo = KhizrImageRepository()
    val networkMonitor = KhizrNetworkMonitor(appContext)
    val audioRecorder = KhizrAudioRecorder()
    val speechRecognizer = KhizrSpeechRecognizer(appContext)
    val automationEngine = KhizrAutomationEngine(appContext)
    val weatherRepo = KhizrWeatherRepository()
    val greetingPolicy = AlwaysActiveGreetingPolicy()

    val errorMessage = MutableStateFlow<String?>(null)

    val ttsEngine = KhizrTtsEngine(
        context = appContext,
        scope = runtimeScope,
        onError = { message -> errorMessage.value = message },
        onPlaybackFinished = { onTtsPlaybackFinished() }
    )

    val intelligenceHub: KhizrIntelligenceHub by lazy {
        KhizrIntelligenceHub(
            context = appContext,
            aiRepository = aiRepo,
            imageRepository = imageRepo,
            networkMonitor = networkMonitor,
            historyRepository = historyRepo,
            notesRepository = notesRepo,
            preferencesRepository = prefsRepo,
            speechRecognizer = speechRecognizer,
            audioRecorder = audioRecorder,
            ttsEngine = ttsEngine,
            automationEngine = automationEngine
        )
    }

    private val initialPrefsLoaded = CompletableDeferred<KhizrUserPreferences>()

    val preferences: StateFlow<KhizrUserPreferences> = prefsRepo.preferencesFlow
        .onEach { loaded ->
            if (!initialPrefsLoaded.isCompleted) {
                initialPrefsLoaded.complete(loaded)
            }
        }
        .stateIn(
            scope = runtimeScope,
            started = SharingStarted.Eagerly,
            initialValue = KhizrUserPreferences()
        )

    private suspend fun awaitPreferences(): KhizrUserPreferences {
        if (initialPrefsLoaded.isCompleted) {
            return preferences.value
        }
        val persisted = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
        if (persisted != null && !initialPrefsLoaded.isCompleted) {
            initialPrefsLoaded.complete(persisted)
        }
        return persisted ?: initialPrefsLoaded.await()
    }

    val activeSessionId = MutableStateFlow<Long?>(null)
    val streamingReply = MutableStateFlow("")
    val lastUserUtterance = MutableStateFlow("")
    val isGenerating = MutableStateFlow(false)
    val isTranscribing = MutableStateFlow(false)
    val hasMicPermission = MutableStateFlow(checkMicPermissionSync())
    val imageState = MutableStateFlow<KhizrImageState>(KhizrImageState.Idle)
    val selectedSourceBitmap = MutableStateFlow<Bitmap?>(null)
    val pendingAttachment = MutableStateFlow<KhizrPendingAttachment?>(null)
    val builderState = MutableStateFlow(BuilderStudioState())
    val creativeState = MutableStateFlow(com.example.creative.CreativeStudioState())
    var activeCreativeJob: Job? = null
    val sharedIncomingText = MutableStateFlow<String?>(null)
    val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val deviceTelemetry = MutableStateFlow(DeviceTelemetryState())
    val activeControlTask = MutableStateFlow<String?>(null)
    val pendingAppDisambiguation = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val pendingContactDisambiguation = MutableStateFlow<PendingContactDisambiguation?>(null)
    val pendingActionClarification = MutableStateFlow<PendingActionClarification?>(null)
    val continuousVoiceMode = MutableStateFlow(false)
    val voiceActionHistory = MutableStateFlow<List<VoiceActionHistoryEntry>>(emptyList())
    val weatherState = MutableStateFlow(WeatherUiState())
    val screenCaptureState: StateFlow<ScreenUnderstandingUiState> = KhizrScreenCaptureManager.state
    val needsScreenShareConsentPrompt = MutableStateFlow<String?>(null)
    val needsContactsPermissionPrompt = MutableStateFlow<String?>(null)
    val isTorchOn = MutableStateFlow(false)

    fun dismissPendingActionClarification() {
        val pending = pendingActionClarification.value ?: return
        pendingActionClarification.value = null
        intelligenceHub.security.recordAction(
            category = "CLARIFICATION",
            actionName = pending.actionType.name,
            outcome = SecurityActionOutcome.REJECTED_BY_USER,
            detail = "User dismissed clarification: ${pending.question}"
        )
    }

    private val _alwaysActivePhase = MutableStateFlow(AlwaysActivePhase.STOPPED)
    val alwaysActivePhase: StateFlow<AlwaysActivePhase> = _alwaysActivePhase.asStateFlow()

    private val _isPausedByUser = MutableStateFlow(false)
    val isPausedByUser: StateFlow<Boolean> = _isPausedByUser.asStateFlow()

    private val _geminiConnectionReady = MutableStateFlow(false)
    val geminiConnectionReady: StateFlow<Boolean> = _geminiConnectionReady.asStateFlow()

    private val _hasForegroundUi = MutableStateFlow(false)
    val hasForegroundUi: StateFlow<Boolean> = _hasForegroundUi.asStateFlow()

    val batteryOemReadiness = MutableStateFlow(KhizrBatteryOemHelper.readStatus(appContext))

    private val _listeningScreenRequested = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val listeningScreenRequested: kotlinx.coroutines.flow.SharedFlow<Unit> = _listeningScreenRequested

    private val _activeUserId = MutableStateFlow<String?>(null)
    val activeUserId: StateFlow<String?> = _activeUserId.asStateFlow()

    private val _activeProfile = MutableStateFlow<KhizrUserProfile?>(null)
    val activeProfile: StateFlow<KhizrUserProfile?> = _activeProfile.asStateFlow()

    private val _isProfileLoading = MutableStateFlow(false)
    val isProfileLoading: StateFlow<Boolean> = _isProfileLoading.asStateFlow()

    private val _entitlementState = MutableStateFlow(KhizrEntitlementState())
    val entitlementState: StateFlow<KhizrEntitlementState> = _entitlementState.asStateFlow()

    private val _remoteConfig = MutableStateFlow(KhizrRemoteAppConfig())
    val remoteConfig: StateFlow<KhizrRemoteAppConfig> = _remoteConfig.asStateFlow()

    private val _activeDeviceCount = MutableStateFlow(1)
    val activeDeviceCount: StateFlow<Int> = _activeDeviceCount.asStateFlow()

    var activeGenerationJob: Job? = null
    var activeTranscriptionJob: Job? = null
    var activeImageJob: Job? = null
    var activeBuilderJob: Job? = null
    var voiceStartJob: Job? = null
    private var confirmationVoiceJob: Job? = null
    private var profileObserverJob: Job? = null
    private var entitlementObserverJob: Job? = null
    private var remoteConfigObserverJob: Job? = null

    var inMemorySessionId: Long? = null
    val inMemoryMessages = mutableListOf<ChatMessageEntity>()
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedAtNs: Long = 0L

    @Volatile
    private var pendingPostVoiceCallback: (() -> Unit)? = null

    @Volatile
    private var pendingAlwaysActiveOptIn: Boolean? = null

    init {
        networkMonitor.start()
        speechRecognizer.warmUp()
        ttsEngine.warmUp(preferences.value.selectedVoice)
        if (networkMonitor.isOnline.value) {
            warmUpGeminiConnection()
        }

        runtimeScope.launch(Dispatchers.IO) {
            val fastList = KhizrSmartActionsHelper.queryLaunchableApps(appContext, includeIcons = false)
            installedApps.value = fastList
            installedApps.value = KhizrSmartActionsHelper.queryLaunchableApps(appContext, includeIcons = true)
        }

        runtimeScope.launch {
            networkMonitor.isOnline
                .collect { online ->
                    if (online) {
                        onNetworkRestored()
                    } else {
                        onNetworkLost()
                    }
                }
        }
    }

    fun checkMicPermissionSync(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun updateMicPermission(granted: Boolean) {
        hasMicPermission.value = granted
        if (granted) {
            errorMessage.value = null
        }
    }

    fun notifyNotificationPermissionMissing() {
        errorMessage.value =
            "Notifications permission was denied — Android may hide KHIZR's status bar notification and Stop/Pause controls until you allow Notifications in App Info."
    }

    fun setForegroundUiVisible(visible: Boolean) {
        _hasForegroundUi.value = visible
    }

    fun refreshBatteryOemStatus() {
        batteryOemReadiness.value = KhizrBatteryOemHelper.readStatus(appContext)
    }

    fun warmUpGeminiConnection() {
        runtimeScope.launch {
            val initialized = runCatching { aiRepo.warmUp() }.getOrDefault(false)
            _geminiConnectionReady.value = initialized && networkMonitor.isOnline.value
        }
    }

    fun bindAuthenticatedUser(uid: String) {
        if (uid.isBlank()) return
        if (_activeUserId.value == uid && profileObserverJob?.isActive == true) return

        profileObserverJob?.cancel()
        entitlementObserverJob?.cancel()
        remoteConfigObserverJob?.cancel()
        if (_activeUserId.value != null && _activeUserId.value != uid) {
            resetTransientConversationState()
        }
        _activeUserId.value = uid
        _activeProfile.value = null
        _isProfileLoading.value = true
        _entitlementState.value = KhizrEntitlementState(isLoading = true)

        remoteConfigObserverJob = runtimeScope.launch {
            remoteConfigRepo.observeConfig().collect { cfg ->
                _remoteConfig.value = cfg
            }
        }

        entitlementObserverJob = runtimeScope.launch {
            entitlementRepo.observeEntitlement(uid).collect { entitlement ->
                _entitlementState.value = entitlement.copy(activeDeviceCount = _activeDeviceCount.value)
                // Enforce server-side gating on cached local theme if entitlement revoked or expired
                val currentTheme = preferences.value.themeCustomization
                if (!entitlement.isThemeUnlocked(currentTheme.themeId)) {
                    prefsRepo.saveThemeCustomization(
                        currentTheme.copy(
                            themeId = com.example.ui.theme.KhizrThemeId.CLASSIC_BLUE,
                            preferLightSurface = false
                        )
                    )
                }
            }
        }
        runtimeScope.launch {
            entitlementRepo.syncCurrentDevice(appContext, uid).onSuccess { count ->
                _activeDeviceCount.value = count
                _entitlementState.value = _entitlementState.value.copy(activeDeviceCount = count)
            }
        }

        profileObserverJob = runtimeScope.launch {
            prefsRepo.prepareUserSession(uid)
            withContext(Dispatchers.IO) {
                if (prefsRepo.claimLegacyDataIfUnclaimed(uid)) {
                    historyRepo.claimLegacySessionsForUser(uid)
                    notesRepo.claimLegacyNotesForUser(uid)
                }
            }
            try {
                profileRepo.observeUserProfile(uid).collect { remoteProfile ->
                    _activeProfile.value = remoteProfile
                    _isProfileLoading.value = false
                    if (remoteProfile != null) {
                        val cloudTheme = remoteProfile.resolvedThemeCustomization()
                        val safeProfile = if (_entitlementState.value.isThemeUnlocked(cloudTheme.themeId)) {
                            remoteProfile
                        } else {
                            remoteProfile.copy(themeConfig = null)
                        }
                        prefsRepo.syncFromCloudProfile(safeProfile)
                        ttsEngine.warmUp(remoteProfile.resolvedVoiceOption())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Profile sync stream ended: ${e.message}")
                _isProfileLoading.value = false
            }
        }
    }

    suspend fun refreshEntitlement(uid: String): Result<KhizrEntitlementState> {
        _entitlementState.value = _entitlementState.value.copy(isLoading = true, errorMessage = null)
        return entitlementRepo.refreshEntitlement(uid)
            .onSuccess { updated ->
                _entitlementState.value = updated
            }
            .onFailure { err ->
                _entitlementState.value = _entitlementState.value.copy(
                    isLoading = false,
                    errorMessage = err.localizedMessage
                )
            }
    }

    suspend fun clearSessionForSignOut() {
        profileObserverJob?.cancel()
        profileObserverJob = null
        entitlementObserverJob?.cancel()
        entitlementObserverJob = null
        remoteConfigObserverJob?.cancel()
        remoteConfigObserverJob = null
        stopAlwaysActiveCompletely(notifyService = true)
        resetTransientConversationState()
        _activeUserId.value = null
        _activeProfile.value = null
        _isProfileLoading.value = false
        _entitlementState.value = KhizrEntitlementState()
        _remoteConfig.value = KhizrRemoteAppConfig()
        prefsRepo.clearSessionOnSignOut()
    }

    private fun resetTransientConversationState() {
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        voiceStartJob?.cancel()
        confirmationVoiceJob?.cancel()
        ttsEngine.stop()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        aiRepo.resetChatSession()
        inMemorySessionId = null
        inMemoryMessages.clear()
        activeSessionId.value = null
        streamingReply.value = ""
        lastUserUtterance.value = ""
        pendingAppDisambiguation.value = emptyList()
        pendingContactDisambiguation.value = null
        pendingActionClarification.value = null
        needsScreenShareConsentPrompt.value = null
        needsContactsPermissionPrompt.value = null
        continuousVoiceMode.value = false
        pendingAttachment.value = null
        activeControlTask.value = null
        errorMessage.value = null
    }

    private fun onNetworkRestored() {
        Log.i(TAG, "Network restored (${networkMonitor.snapshot.value.networkLabel}); warming Gemini.")
        warmUpGeminiConnection()
        ttsEngine.warmUp(preferences.value.selectedVoice)

        val wakeRunning = KhizrWakeWordService.isServiceRunning.value
        if (wakeRunning && !_isPausedByUser.value) {
            _alwaysActivePhase.value = AlwaysActivePhase.STANDBY_WAKE
            KhizrWakeWordService.onConnectivityChanged(isOnline = true)
        }
        maybeAnnounceGreeting()
    }

    private fun onNetworkLost() {
        Log.i(TAG, "Network lost; pausing cloud Gemini warm link & battery-saving wake standby.")
        _geminiConnectionReady.value = false
        greetingPolicy.markOffline(System.currentTimeMillis())
        KhizrWakeWordService.onConnectivityChanged(isOnline = false)
        if (KhizrWakeWordService.isServiceRunning.value && !_isPausedByUser.value) {
            _alwaysActivePhase.value = AlwaysActivePhase.WAITING_NETWORK
        }
    }

    fun onWakeServiceStarted(reason: String) {
        _isPausedByUser.value = false
        if (reason == "user_opt_in" || reason == "user_resume" || reason == "notification") {
            pendingAlwaysActiveOptIn = true
        }
        val online = networkMonitor.refreshNow().isOnline
        _alwaysActivePhase.value = if (online) {
            AlwaysActivePhase.STANDBY_WAKE
        } else {
            AlwaysActivePhase.WAITING_NETWORK
        }
        KhizrWakeWordService.onConnectivityChanged(online)
        if (reason == "boot" || reason == "unlock" || reason == "notification" || reason == "user_opt_in" || reason == "user_resume") {
            greetingPolicy.resetForActivation(clearCooldown = (reason == "user_opt_in"))
        }
        if (online) {
            warmUpGeminiConnection()
            ttsEngine.warmUp(preferences.value.selectedVoice)
            maybeAnnounceGreeting()
        }
    }

    fun onWakeServiceStopped(disablePreference: Boolean = false) {
        confirmationVoiceJob?.cancel()
        _alwaysActivePhase.value = AlwaysActivePhase.STOPPED
        if (!disablePreference) {
            _isPausedByUser.value = false
        }
    }

    fun onDeviceUnlockedEvent() {
        runtimeScope.launch {
            val micGranted = checkMicPermissionSync()
            hasMicPermission.value = micGranted
            val online = networkMonitor.refreshNow().isOnline
            val prefs = awaitPreferences()
            val action = KhizrAlwaysActivePolicy.decideUnlockAction(
                sdkInt = Build.VERSION.SDK_INT,
                alwaysActiveOptIn = prefs.alwaysActiveEnabled || prefs.wakeWordEnabled,
                hasMicPermission = micGranted,
                isUserPaused = _isPausedByUser.value,
                isServiceRunning = KhizrWakeWordService.isServiceRunning.value,
                hasForegroundUi = _hasForegroundUi.value
            )

            when (action) {
                UnlockAction.DO_NOTHING -> Unit
                UnlockAction.POST_STANDBY_NOTIFICATION -> {
                    KhizrBootUnlockReceiver.postStandbyResumeNotification(appContext)
                }
                UnlockAction.RESUME_SERVICE_AND_GREET -> {
                    greetingPolicy.resetForActivation(clearCooldown = false)
                    if (!KhizrWakeWordService.isServiceRunning.value) {
                        KhizrWakeWordService.startSafely(appContext, reason = "unlock")
                    } else {
                        KhizrWakeWordService.onDeviceUnlocked()
                        if (online) {
                            warmUpGeminiConnection()
                            maybeAnnounceGreetingInternal(prefs)
                        }
                    }
                }
            }
        }
    }

    fun onAppResumed() {
        setForegroundUiVisible(true)
        runtimeScope.launch {
            val micGranted = checkMicPermissionSync()
            hasMicPermission.value = micGranted
            val online = networkMonitor.refreshNow().isOnline
            val prefs = awaitPreferences()
            if (online) {
                warmUpGeminiConnection()
            }
            if ((prefs.alwaysActiveEnabled || prefs.wakeWordEnabled) &&
                micGranted &&
                !_isPausedByUser.value &&
                !KhizrWakeWordService.isServiceRunning.value
            ) {
                KhizrWakeWordService.startSafely(appContext, reason = "app_resume")
                KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
            } else if (online) {
                maybeAnnounceGreetingInternal(prefs)
            }
        }
    }

    fun setAlwaysActiveEnabled(enabled: Boolean) {
        val micGranted = checkMicPermissionSync()
        hasMicPermission.value = micGranted
        if (enabled && !micGranted) {
            errorMessage.value = "Microphone permission is required before activating Always Active mode."
            return
        }
        pendingAlwaysActiveOptIn = enabled
        _isPausedByUser.value = false
        runtimeScope.launch {
            prefsRepo.setAlwaysActiveEnabled(enabled)
            pendingAlwaysActiveOptIn = null
        }
        if (enabled) {
            KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
            greetingPolicy.resetForActivation(clearCooldown = true)
            KhizrWakeWordService.startSafely(appContext, reason = "user_opt_in")
        } else {
            stopAlwaysActiveCompletely(notifyService = true)
        }
    }

    fun setAlwaysActiveGreetingEnabled(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setAlwaysActiveGreetingEnabled(enabled)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        runtimeScope.launch {
            prefsRepo.setQuietHoursEnabled(enabled)
        }
    }

    fun setQuietHoursWindow(startHour: Int, endHour: Int) {
        runtimeScope.launch {
            prefsRepo.setQuietHoursWindow(startHour, endHour)
        }
    }

    fun pauseAlwaysActive(notifyService: Boolean = true) {
        _isPausedByUser.value = true
        voiceStartJob?.cancel()
        confirmationVoiceJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
        _alwaysActivePhase.value = AlwaysActivePhase.PAUSED
        if (notifyService) {
            KhizrWakeWordService.pauseByUser(appContext)
        }
    }

    fun resumeAlwaysActive(notifyService: Boolean = true) {
        val micGranted = checkMicPermissionSync()
        hasMicPermission.value = micGranted
        if (!micGranted) {
            errorMessage.value = "Microphone permission is required to resume KHIZR."
            return
        }
        _isPausedByUser.value = false
        val online = networkMonitor.refreshNow().isOnline
        greetingPolicy.resetForActivation(clearCooldown = false)

        if (!KhizrWakeWordService.isServiceRunning.value) {
            if (notifyService) {
                KhizrWakeWordService.startSafely(appContext, reason = "user_resume")
            }
        } else {
            if (notifyService) {
                KhizrWakeWordService.resumeByUser(appContext, isOnline = online)
            }
            _alwaysActivePhase.value = if (online) {
                AlwaysActivePhase.STANDBY_WAKE
            } else {
                AlwaysActivePhase.WAITING_NETWORK
            }
            if (online) {
                warmUpGeminiConnection()
                maybeAnnounceGreeting()
            }
        }
    }

    fun stopAlwaysActiveCompletely(notifyService: Boolean = true) {
        pendingAlwaysActiveOptIn = false
        continuousVoiceMode.value = false
        _isPausedByUser.value = false
        voiceStartJob?.cancel()
        confirmationVoiceJob?.cancel()
        activeGenerationJob?.cancel()
        activeTranscriptionJob?.cancel()
        isTranscribing.value = false
        isGenerating.value = false
        streamingReply.value = ""
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
        automationEngine.cancelImmediately()
        runtimeScope.launch {
            prefsRepo.setAlwaysActiveEnabled(false)
            prefsRepo.setWakeWordEnabled(false)
            pendingAlwaysActiveOptIn = null
        }
        KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
        if (notifyService) {
            KhizrWakeWordService.stop(appContext)
        }
        _alwaysActivePhase.value = AlwaysActivePhase.STOPPED
    }

    fun startContinuousVoiceMode() {
        if (!checkMicPermissionSync()) {
            errorMessage.value = "Microphone permission is required for Continuous Voice Mode."
            return
        }
        continuousVoiceMode.value = true
        _isPausedByUser.value = false
        startCompleteCommandListening(fromHandsFreeWake = false)
    }

    fun pauseContinuousVoiceMode() {
        _isPausedByUser.value = true
        voiceStartJob?.cancel()
        confirmationVoiceJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
        updateActivePhase(AlwaysActivePhase.PAUSED, "Continuous voice paused.")
    }

    fun resumeContinuousVoiceMode() {
        if (!checkMicPermissionSync()) {
            errorMessage.value = "Microphone permission is required to resume Continuous Voice Mode."
            return
        }
        continuousVoiceMode.value = true
        _isPausedByUser.value = false
        startCompleteCommandListening(fromHandsFreeWake = false)
    }

    fun stopContinuousVoiceMode() {
        continuousVoiceMode.value = false
        _isPausedByUser.value = false
        voiceStartJob?.cancel()
        confirmationVoiceJob?.cancel()
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
        automationEngine.cancelImmediately()
        resumeWakeServiceIfEnabled()
    }

    fun recordVoiceHistory(command: String, summary: String, status: String) {
        val cleanCmd = command.trim()
        if (cleanCmd.isEmpty()) return
        val entry = VoiceActionHistoryEntry(
            id = System.nanoTime(),
            commandText = cleanCmd.take(120),
            actionSummary = summary.trim().take(200),
            status = status,
            timestampMillis = System.currentTimeMillis()
        )
        voiceActionHistory.value = (listOf(entry) + voiceActionHistory.value).take(25)
    }

    fun maybeAnnounceGreeting() {
        runtimeScope.launch {
            val prefs = awaitPreferences()
            maybeAnnounceGreetingInternal(prefs)
        }
    }

    private fun maybeAnnounceGreetingInternal(prefs: KhizrUserPreferences) {
        val online = networkMonitor.isOnline.value
        val hasMic = checkMicPermissionSync()
        val effectiveAlwaysActive = pendingAlwaysActiveOptIn ?: prefs.alwaysActiveEnabled
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val inQuietHours = KhizrAlwaysActivePolicy.isWithinQuietHours(
            hourOfDay = currentHour,
            startHour = prefs.quietHoursStartHour,
            endHour = prefs.quietHoursEndHour,
            quietHoursEnabled = prefs.quietHoursEnabled
        )
        if (!greetingPolicy.shouldAnnounceGreeting(
                alwaysActiveEnabled = effectiveAlwaysActive,
                greetingEnabled = prefs.alwaysActiveGreetingEnabled,
                hasMicPermission = hasMic,
                isOnline = online,
                isUserPaused = _isPausedByUser.value,
                nowMs = System.currentTimeMillis(),
                inQuietHours = inQuietHours
            )
        ) {
            return
        }
        if (isGenerating.value ||
            audioRecorder.isRecording.value ||
            speechRecognizer.isListening.value ||
            ttsEngine.isSpeaking.value ||
            ttsEngine.isPreparingSpeech.value
        ) {
            return
        }

        val now = System.currentTimeMillis()
        greetingPolicy.recordGreetingSpoken(now)
        KhizrWakeWordService.pauseForActiveCapture()
        updateActivePhase(AlwaysActivePhase.SPEAKING, "Announcing active greeting…")

        val greetingLang = if (prefs.languageMode == LanguageMode.URDU) {
            LanguageMode.ROMAN_URDU
        } else {
            prefs.languageMode
        }
        ttsEngine.speak(
            text = KhizrAlwaysActivePolicy.buildPersonalizedVoiceGreeting(prefs.userName),
            languageMode = greetingLang,
            pitch = prefs.voicePitch,
            rate = prefs.voiceRate,
            voiceOption = prefs.selectedVoice
        )
    }

    /**
     * Entry point called when "Hey KHIZR" wake phrase is recognized by [KhizrWakeWordService].
     * - Never activates if user paused Always Active or mic permission is missing.
     * - Rejects incomplete trailing fragments (e.g. just "Hey KHIZR open") so KHIZR listens for
     *   the full command before calling Gemini.
     */
    fun onWakeWordTriggered(
        rawTranscript: String,
        trailingCommand: String,
        onOpenListeningUiIfVisible: () -> Unit = {}
    ) {
        if (_isPausedByUser.value || !checkMicPermissionSync()) {
            Log.d(TAG, "Ignoring wake trigger while paused or without mic permission.")
            return
        }
        val cleanedTrailing = KhizrAlwaysActivePolicy.stripLeadingWakePhrase(trailingCommand)
            .ifBlank { KhizrAlwaysActivePolicy.stripLeadingWakePhrase(rawTranscript) }

        val completeness = KhizrAlwaysActivePolicy.evaluateTrailingCommand(cleanedTrailing)
        if (completeness == TrailingCommandCompleteness.COMPLETE) {
            lastUserUtterance.value = cleanedTrailing
            submitMessageInternal(
                rawPrompt = cleanedTrailing,
                fromVoice = true,
                fromHandsFreeWake = true,
                explicitAppChoice = null
            )
        } else {
            if (_hasForegroundUi.value) {
                _listeningScreenRequested.tryEmit(Unit)
                onOpenListeningUiIfVisible()
            }
            startCompleteCommandListening(fromHandsFreeWake = true)
        }
    }

    /**
     * Interrupts any in-flight speech synthesis (including buffering), generation, transcription,
     * or capture, then immediately opens voice listening for a barge-in turn.
     */
    fun interruptAndListen(
        fromHandsFreeWake: Boolean = false,
        onBeforeErrorOrFinish: () -> Unit = {}
    ) {
        if (!checkMicPermissionSync()) {
            errorMessage.value = "Microphone permission is required for voice commands."
            onBeforeErrorOrFinish()
            return
        }
        val hadActiveAudio = ttsEngine.isAudioActive() ||
            audioRecorder.isRecording.value ||
            speechRecognizer.isListening.value
        voiceStartJob?.cancel()
        voiceStartJob = null
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        activeTranscriptionJob?.cancel()
        activeTranscriptionJob = null
        isGenerating.value = false
        isTranscribing.value = false
        streamingReply.value = ""
        audioRecorder.cancel()
        speechRecognizer.cancel()
        ttsEngine.stop()
        startCompleteCommandListening(
            fromHandsFreeWake = fromHandsFreeWake,
            onBeforeErrorOrFinish = onBeforeErrorOrFinish,
            forceAudioReleaseDelay = hadActiveAudio
        )
    }

    fun startCompleteCommandListening(
        fromHandsFreeWake: Boolean,
        onBeforeErrorOrFinish: () -> Unit = {},
        forceAudioReleaseDelay: Boolean = false
    ) {
        if (!checkMicPermissionSync()) {
            errorMessage.value = "Microphone permission is required for voice commands."
            onBeforeErrorOrFinish()
            return
        }
        if (_isPausedByUser.value && fromHandsFreeWake) return
        if (voiceStartJob?.isActive == true ||
            audioRecorder.isRecording.value ||
            speechRecognizer.isListening.value ||
            isTranscribing.value ||
            isGenerating.value
        ) {
            return
        }

        val wasSpeaking = ttsEngine.isAudioActive() || forceAudioReleaseDelay
        val wakeWasRunning = KhizrWakeWordService.isServiceRunning.value
        if (wakeWasRunning) {
            KhizrWakeWordService.pauseForActiveCapture()
        }
        ttsEngine.stop()
        errorMessage.value = null
        updateActivePhase(AlwaysActivePhase.CAPTURING_COMMAND, "Listening for your complete command…")

        val preferredEngine = preferences.value.voiceInputEngine
        val useGeminiAudio = preferredEngine == VoiceInputEngine.GEMINI_AUDIO || !speechRecognizer.isAvailable()

        voiceStartJob = runtimeScope.launch {
            if (wasSpeaking || wakeWasRunning) delay(100L)
            if (fromHandsFreeWake) {
                playWakeReadyChime()
            }

            if (useGeminiAudio) {
                audioRecorder.startRecording(
                    scope = runtimeScope,
                    onComplete = { capture ->
                        handleCapturedAudio(capture, fromHandsFreeWake, onBeforeErrorOrFinish)
                    },
                    onError = { message ->
                        errorMessage.value = message
                        onBeforeErrorOrFinish()
                        resumeWakeServiceIfEnabled()
                    }
                )
            } else {
                speechRecognizer.startListening(
                    languageMode = preferences.value.languageMode,
                    completeSilenceMs = if (fromHandsFreeWake) 1_500L else KhizrSpeechRecognizer.COMPLETE_SILENCE_MS,
                    possibleSilenceMs = if (fromHandsFreeWake) 1_100L else KhizrSpeechRecognizer.POSSIBLE_SILENCE_MS,
                    minSpeechMs = if (fromHandsFreeWake) 900L else KhizrSpeechRecognizer.MIN_SPEECH_INPUT_MS,
                    onPartial = { partial ->
                        val cleaned = KhizrAlwaysActivePolicy.stripLeadingWakePhrase(partial)
                        if (cleaned.isNotBlank()) {
                            lastUserUtterance.value = cleaned
                        }
                    },
                    onFinalResult = { transcript ->
                        val cleaned = KhizrAlwaysActivePolicy.stripLeadingWakePhrase(transcript).trim()
                        if (cleaned.isEmpty()) {
                            if (fromHandsFreeWake) {
                                speakShortNoticeAndStandby("I heard Hey KHIZR, please repeat your command.")
                            } else {
                                errorMessage.value = "Speech recognition returned an empty transcript."
                                onBeforeErrorOrFinish()
                                resumeWakeServiceIfEnabled()
                            }
                            return@startListening
                        }
                        lastUserUtterance.value = cleaned
                        onBeforeErrorOrFinish()
                        submitMessageInternal(
                            rawPrompt = cleaned,
                            fromVoice = true,
                            fromHandsFreeWake = fromHandsFreeWake,
                            explicitAppChoice = null
                        )
                    },
                    onError = { message ->
                        if (!fromHandsFreeWake) {
                            errorMessage.value = message
                        } else {
                            KhizrWakeWordService.updateLivePhase(
                                AlwaysActivePhase.STANDBY_WAKE,
                                "Standby • No command heard after Hey KHIZR"
                            )
                        }
                        onBeforeErrorOrFinish()
                        resumeWakeServiceIfEnabled()
                    }
                )
            }
        }
    }

    private fun playWakeReadyChime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 95)
            runtimeScope.launch {
                delay(140L)
                runCatching { tone.release() }
            }
        }
    }

    fun handleCapturedAudio(
        capture: AudioCaptureResult,
        fromHandsFreeWake: Boolean = false,
        onRestoreUi: () -> Unit = {}
    ) {
        val durationSec = String.format(Locale.US, "%.1f", capture.durationMs / 1000f)
        if (capture.peakRms < 0.0002f) {
            errorMessage.value =
                "Audio capture error: Microphone returned digital silence (${durationSec}s, peak ${capture.peakDbfs} dBFS)."
            onRestoreUi()
            resumeWakeServiceIfEnabled()
            return
        }
        if (isTranscribing.value || isGenerating.value) return

        ttsEngine.stop()
        errorMessage.value = null
        updateActivePhase(AlwaysActivePhase.THINKING, "Transcribing audio…")
        activeTranscriptionJob?.cancel()
        activeTranscriptionJob = runtimeScope.launch {
            isTranscribing.value = true
            KhizrLatencyTracker.markStart(LatencyStage.SPEECH_RECOGNITION)
            val currentLang = preferences.value.languageMode
            try {
                val sttResult = aiRepo.transcribeAudio(capture.wavBytes, currentLang)
                val recognizedTranscript = KhizrAlwaysActivePolicy.stripLeadingWakePhrase(sttResult.transcript).trim()
                if (recognizedTranscript.isEmpty()) {
                    val reason = sttResult.diagnosticReason.ifBlank {
                        "No intelligible words were recognized in the audio clip."
                    }
                    errorMessage.value = "Transcription error (${durationSec}s): $reason"
                    onRestoreUi()
                    resumeWakeServiceIfEnabled()
                    return@launch
                }
                KhizrLatencyTracker.markEnd(LatencyStage.SPEECH_RECOGNITION)
                isTranscribing.value = false
                lastUserUtterance.value = recognizedTranscript
                onRestoreUi()
                submitMessageInternal(
                    rawPrompt = recognizedTranscript,
                    fromVoice = true,
                    fromHandsFreeWake = fromHandsFreeWake,
                    explicitAppChoice = null
                )
            } catch (e: TimeoutCancellationException) {
                errorMessage.value = "Audio transcription timed out after ${durationSec}s."
                onRestoreUi()
                resumeWakeServiceIfEnabled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage.value = "Transcription error: ${e.localizedMessage ?: e.javaClass.simpleName}"
                onRestoreUi()
                resumeWakeServiceIfEnabled()
            } finally {
                isTranscribing.value = false
            }
        }
    }

    fun submitMessageInternal(
        rawPrompt: String,
        fromVoice: Boolean,
        fromHandsFreeWake: Boolean = false,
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
        updateActivePhase(AlwaysActivePhase.THINKING, "Thinking via Gemini…")

        val existingSessionId = activeSessionId.value
        val currentPrefs = preferences.value
        val currentLang = currentPrefs.languageMode

        activeGenerationJob?.cancel()
        activeGenerationJob = runtimeScope.launch {
            try {
                if (!networkMonitor.isOnline.value) {
                    val offlineReply = when (currentLang) {
                        LanguageMode.URDU -> "انٹرنیٹ دستیاب نہیں ہے۔ انٹرنیٹ بحال ہوتے ہی خِضر جیمنائی سے رابطہ کر لے گا۔"
                        LanguageMode.ROMAN_URDU -> "Internet abhi offline hai. Jaise hi internet wapas aayega, KHIZR Gemini connection restore kar lega."
                        else -> "Internet is currently offline. Local device actions work, and KHIZR will restore Gemini automatically once reconnected."
                    }
                    // Allow local device commands/apps to still run offline before falling back to offline reply!
                    val localApps = ensureInstalledAppsLoaded()
                    val directQuery = KhizrAppCommandEngine.parseAppOpenCommand(prompt)?.rawQuery
                    val deterministicPlan = KhizrAppCommandEngine.parseAutomationPlan(prompt)
                    if (directQuery == null && deterministicPlan == null) {
                        speakReplyOrStandby(offlineReply, currentPrefs, fromVoice)
                        return@launch
                    } else if (localApps.isEmpty() && deterministicPlan == null) {
                        speakReplyOrStandby(offlineReply, currentPrefs, fromVoice)
                        return@launch
                    }
                }

                val priorHistory = when {
                    existingSessionId == null -> emptyList()
                    inMemorySessionId == existingSessionId && inMemoryMessages.isNotEmpty() ->
                        inMemoryMessages.toList()
                    else -> withContext(Dispatchers.IO) {
                        historyRepo.getMessagesOnce(existingSessionId)
                    }
                }

                val activeUid = _activeUserId.value ?: currentPrefs.activeUserId
                val sessionPersistDeferred = async(Dispatchers.IO) {
                    val resolvedId = existingSessionId ?: historyRepo.createSession(
                        firstUserMessage = prompt,
                        languageMode = currentLang,
                        ownerUid = activeUid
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

                val pendingContact = pendingContactDisambiguation.value
                val selectedContact = if (pendingContact != null) {
                    KhizrContactResolver.parseDisambiguationReply(prompt, pendingContact.candidates)
                } else {
                    null
                }
                val isCancelDisambiguation = pendingContact != null &&
                    prompt.trim().lowercase(Locale.ROOT) in setOf("cancel", "stop", "nahi", "abort", "نہیں", "منسوخ")

                val pendingClarification = pendingActionClarification.value
                val pendingCandidates = pendingAppDisambiguation.value
                val clarifiedApp = explicitAppChoice ?: if (pendingCandidates.isNotEmpty()) {
                    KhizrAppCommandEngine.parseClarificationSelection(prompt, pendingCandidates)
                } else {
                    null
                }
                if (pendingCandidates.isNotEmpty() || explicitAppChoice != null) {
                    pendingAppDisambiguation.value = emptyList()
                }

                val handledLocally = when {
                    isCancelDisambiguation && pendingContact != null -> {
                        pendingContactDisambiguation.value = null
                        commitLocalAssistantTurn(
                            prompt = prompt,
                            assistantReply = "Cancelled contact selection for \"${pendingContact.query}\".",
                            priorHistory = priorHistory,
                            existingSessionId = existingSessionId,
                            sessionPersistDeferred = sessionPersistDeferred,
                            currentPrefs = currentPrefs,
                            fromVoice = fromVoice
                        )
                        true
                    }

                    selectedContact != null && pendingContact != null -> {
                        pendingContactDisambiguation.value = null
                        val resumedSteps = buildDisambiguatedSteps(selectedContact, pendingContact)
                        executeSmartAutomationPlan(
                            goal = pendingContact.originalGoal.ifBlank { prompt },
                            steps = resumedSteps,
                            priorHistory = priorHistory,
                            existingSessionId = existingSessionId,
                            sessionPersistDeferred = sessionPersistDeferred,
                            currentPrefs = currentPrefs,
                            fromVoice = fromVoice,
                            fromHandsFreeWake = fromHandsFreeWake
                        )
                        true
                    }

                    clarifiedApp != null -> {
                        pendingActionClarification.value = null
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
                    }

                    pendingClarification != null -> {
                        when (
                            val resolution = SmartActionCoordinator.resolveClarificationReply(
                                pending = pendingClarification,
                                rawReply = prompt,
                                languageMode = currentLang
                            )
                        ) {
                            is ClarificationResolution.Cancelled -> {
                                pendingActionClarification.value = null
                                intelligenceHub.security.recordAction(
                                    category = "CLARIFICATION",
                                    actionName = pendingClarification.actionType.name,
                                    outcome = SecurityActionOutcome.REJECTED_BY_USER,
                                    detail = "Clarification cancelled by user"
                                )
                                commitLocalAssistantTurn(
                                    prompt = prompt,
                                    assistantReply = resolution.reply,
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice
                                )
                            }

                            is ClarificationResolution.StillNeedsDetail -> {
                                commitLocalAssistantTurn(
                                    prompt = prompt,
                                    assistantReply = resolution.prompt,
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice
                                )
                            }

                            is ClarificationResolution.Resolved -> {
                                pendingActionClarification.value = null
                                executeSmartAutomationPlan(
                                    goal = "${pendingClarification.originalPrompt} ($prompt)",
                                    steps = listOf(resolution.step),
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice,
                                    fromHandsFreeWake = fromHandsFreeWake
                                )
                            }
                        }
                        true
                    }

                    else -> {
                        val directQuery = KhizrAppCommandEngine.parseAppOpenCommand(prompt)?.rawQuery
                        val candidateQuery = directQuery ?: if (
                            networkMonitor.isOnline.value && KhizrAppCommandEngine.hasIndirectAppOpenCue(prompt)
                        ) {
                            activeControlTask.value = "Analyzing app launch intent via Gemini…"
                            val appsNow = ensureInstalledAppsLoaded()
                            intelligenceHub.brain.classifyAppLaunch(prompt, appsNow.map { it.label })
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
                            val deterministicPlan = KhizrAppCommandEngine.parseAutomationPlan(prompt)
                                ?: SmartActionCoordinator.expandSmartRoutinePlan(prompt)

                            if (!deterministicPlan.isNullOrEmpty()) {
                                executeSmartAutomationPlan(
                                    goal = prompt,
                                    steps = deterministicPlan,
                                    priorHistory = priorHistory,
                                    existingSessionId = existingSessionId,
                                    sessionPersistDeferred = sessionPersistDeferred,
                                    currentPrefs = currentPrefs,
                                    fromVoice = fromVoice,
                                    fromHandsFreeWake = fromHandsFreeWake
                                )
                                true
                            } else {
                                val localClarification = SmartActionCoordinator.detectUnderspecifiedAction(
                                    rawPrompt = prompt,
                                    languageMode = currentLang
                                )
                                if (localClarification != null) {
                                    pendingActionClarification.value = localClarification
                                    intelligenceHub.security.recordAction(
                                        category = "CLARIFICATION",
                                        actionName = localClarification.actionType.name,
                                        outcome = SecurityActionOutcome.AWAITING_CONFIRMATION,
                                        detail = localClarification.question
                                    )
                                    commitLocalAssistantTurn(
                                        prompt = prompt,
                                        assistantReply = localClarification.question,
                                        priorHistory = priorHistory,
                                        existingSessionId = existingSessionId,
                                        sessionPersistDeferred = sessionPersistDeferred,
                                        currentPrefs = currentPrefs,
                                        fromVoice = fromVoice
                                    )
                                    true
                                } else if (networkMonitor.isOnline.value && KhizrAppCommandEngine.hasIndirectAutomationCue(prompt)) {
                                    activeControlTask.value = "Planning smart actions via Gemini…"
                                    val appsNow = ensureInstalledAppsLoaded()
                                    val plannerResult = intelligenceHub.brain.planAutomationWithClarification(
                                        prompt = prompt,
                                        installedAppNames = appsNow.map { it.label }
                                    )
                                    val geminiQuestion = plannerResult.clarificationQuestion
                                    if (!geminiQuestion.isNullOrBlank()) {
                                        val actionType = plannerResult.clarifyingActionType
                                            ?: AutomationActionType.OPEN_APP
                                        pendingActionClarification.value = PendingActionClarification(
                                            actionType = actionType,
                                            originalPrompt = prompt,
                                            question = geminiQuestion,
                                            exampleHint = ""
                                        )
                                        intelligenceHub.security.recordAction(
                                            category = "CLARIFICATION",
                                            actionName = actionType.name,
                                            outcome = SecurityActionOutcome.AWAITING_CONFIRMATION,
                                            detail = geminiQuestion
                                        )
                                        commitLocalAssistantTurn(
                                            prompt = prompt,
                                            assistantReply = geminiQuestion,
                                            priorHistory = priorHistory,
                                            existingSessionId = existingSessionId,
                                            sessionPersistDeferred = sessionPersistDeferred,
                                            currentPrefs = currentPrefs,
                                            fromVoice = fromVoice
                                        )
                                        true
                                    } else if (plannerResult.steps.isNotEmpty()) {
                                        executeSmartAutomationPlan(
                                            goal = prompt,
                                            steps = plannerResult.steps,
                                            priorHistory = priorHistory,
                                            existingSessionId = existingSessionId,
                                            sessionPersistDeferred = sessionPersistDeferred,
                                            currentPrefs = currentPrefs,
                                            fromVoice = fromVoice,
                                            fromHandsFreeWake = fromHandsFreeWake
                                        )
                                        true
                                    } else {
                                        false
                                    }
                                } else {
                                    false
                                }
                            }
                        }
                    }
                }

                if (handledLocally) {
                    return@launch
                }

                val currentEntitlement = _entitlementState.value
                if (currentEntitlement.aiOperationsPaused) {
                    val pausedText = when (currentLang) {
                        LanguageMode.URDU -> "آپ کے KHIZR کریڈٹس ختم ہو چکے ہیں۔ AI کارروائیاں عارضی طور پر روک دی گئی ہیں؛ براہ کرم Subscription & Plans میں اپنا اکاؤنٹ سنک کریں۔"
                        LanguageMode.ROMAN_URDU -> "Aap ke KHIZR credits khatam ho chuke hain. AI operations temporarily pause kar diye gaye hain; barah-e-karam Subscription & Plans mein status sync karein."
                        else -> currentEntitlement.aiPauseReason
                            ?: "KHIZR AI operations are paused because your server credits are exhausted. Please sync your plan in Subscription & Plans."
                    }
                    commitLocalAssistantTurn(
                        prompt = prompt,
                        assistantReply = pausedText,
                        priorHistory = priorHistory,
                        existingSessionId = existingSessionId,
                        sessionPersistDeferred = sessionPersistDeferred,
                        currentPrefs = currentPrefs,
                        fromVoice = fromVoice
                    )
                    return@launch
                }

                val finalResponse = aiRepo.generateReply(
                    sessionId = existingSessionId,
                    history = priorHistory,
                    userPrompt = prompt,
                    languageMode = currentLang,
                    responseStyle = currentPrefs.responseStyle,
                    userDisplayName = currentPrefs.userName,
                    isVoiceTurn = fromVoice,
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
                    _geminiConnectionReady.value = true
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
                    launch(Dispatchers.IO) {
                        historyRepo.appendMessage(
                            sessionId = resolvedSessionId,
                            role = ChatMessageEntity.ROLE_MODEL,
                            content = finalResponse,
                            languageTag = currentLang.code
                        )
                    }

                    if (fromVoice || continuousVoiceMode.value) {
                        recordVoiceHistory(
                            command = prompt,
                            summary = finalResponse.take(160),
                            status = "AI Reply"
                        )
                    }
                    speakReplyOrStandby(finalResponse, currentPrefs, fromVoice)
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
                if (fromVoice) {
                    speakShortNoticeAndStandby("Network error reaching Gemini. Returning to standby.")
                }
            } finally {
                activeControlTask.value = null
                streamingReply.value = ""
                isGenerating.value = false
            }
        }
    }

    private fun launchVoiceConfirmationWatcher(prefs: KhizrUserPreferences): Job {
        return runtimeScope.launch {
            var promptedStepId: Int? = null
            automationEngine.state.collect { autoState ->
                val pending = autoState.pendingConfirmationStep
                if (pending == null) {
                    promptedStepId = null
                    confirmationVoiceJob?.cancel()
                    return@collect
                }
                if (promptedStepId == pending.id) return@collect
                promptedStepId = pending.id

                updateActivePhase(
                    AlwaysActivePhase.AWAITING_CONFIRMATION,
                    "Confirm step: ${pending.description}"
                )

                val promptText = when (prefs.languageMode) {
                    LanguageMode.URDU -> "کیا میں یہ عمل کروں: ${pending.description}؟ تصدیق کے لیے ہاں یا منسوخ کہیں۔"
                    LanguageMode.ROMAN_URDU -> "Sir, kya main yeh action proceed karoon: ${pending.description}? Confirm karne ke liye Haan ya Cancel bolein."
                    else -> "Should I proceed to ${pending.description}? Please say Confirm or Cancel."
                }

                confirmationVoiceJob?.cancel()
                confirmationVoiceJob = launch {
                    KhizrWakeWordService.pauseForActiveCapture()
                    pendingPostVoiceCallback = {
                        if (automationEngine.state.value.pendingConfirmationStep?.id == pending.id &&
                            checkMicPermissionSync() &&
                            !_isPausedByUser.value
                        ) {
                            speechRecognizer.startListening(
                                languageMode = prefs.languageMode,
                                completeSilenceMs = 950L,
                                possibleSilenceMs = 700L,
                                onPartial = {},
                                onFinalResult = { spoken ->
                                    when (intelligenceHub.voice.evaluateSpokenConfirmation(spoken)) {
                                        VoiceConfirmationDecision.APPROVED ->
                                            intelligenceHub.tasks.resolveConfirmation(true)
                                        VoiceConfirmationDecision.REJECTED ->
                                            intelligenceHub.tasks.resolveConfirmation(false)
                                        VoiceConfirmationDecision.UNCLEAR -> {
                                            // Leave UI dialog active if unclear; user can tap dialog button
                                            intelligenceHub.tasks.resolveConfirmation(false)
                                        }
                                    }
                                },
                                onError = {
                                    // Avoid hanging forever hands-free if no confirmation heard
                                    intelligenceHub.tasks.resolveConfirmation(false)
                                }
                            )
                        }
                    }
                    ttsEngine.speak(
                        text = promptText,
                        languageMode = prefs.languageMode,
                        pitch = prefs.voicePitch,
                        rate = prefs.voiceRate,
                        voiceOption = prefs.selectedVoice
                    )
                }
            }
        }
    }

    private fun speakShortNoticeAndStandby(text: String) {
        val prefs = preferences.value
        KhizrWakeWordService.pauseForActiveCapture()
        updateActivePhase(AlwaysActivePhase.SPEAKING, text)
        ttsEngine.speak(
            text = text,
            languageMode = prefs.languageMode,
            pitch = prefs.voicePitch,
            rate = prefs.voiceRate,
            voiceOption = prefs.selectedVoice
        )
    }

    private fun speakReplyOrStandby(
        reply: String,
        prefs: KhizrUserPreferences,
        fromVoice: Boolean
    ) {
        if (prefs.autoSpeak || fromVoice) {
            KhizrWakeWordService.pauseForActiveCapture()
            updateActivePhase(AlwaysActivePhase.SPEAKING, "Speaking KHIZR reply…")
            ttsEngine.speak(
                text = reply,
                languageMode = prefs.languageMode,
                pitch = prefs.voicePitch,
                rate = prefs.voiceRate,
                voiceOption = prefs.selectedVoice
            )
        } else {
            resumeWakeServiceIfEnabled()
        }
    }

    private fun onTtsPlaybackFinished() {
        val postCallback = pendingPostVoiceCallback
        pendingPostVoiceCallback = null
        if (postCallback != null) {
            postCallback.invoke()
            return
        }
        if (continuousVoiceMode.value && !_isPausedByUser.value && checkMicPermissionSync()) {
            runtimeScope.launch {
                delay(380L)
                if (continuousVoiceMode.value &&
                    !_isPausedByUser.value &&
                    !isGenerating.value &&
                    !isTranscribing.value &&
                    !audioRecorder.isRecording.value &&
                    !speechRecognizer.isListening.value &&
                    !ttsEngine.isSpeaking.value &&
                    !ttsEngine.isPreparingSpeech.value
                ) {
                    startCompleteCommandListening(fromHandsFreeWake = false)
                }
            }
            return
        }
        resumeWakeServiceIfEnabled()
    }

    fun resumeWakeServiceIfEnabled() {
        val prefs = preferences.value
        val shouldRun = (prefs.alwaysActiveEnabled || prefs.wakeWordEnabled) &&
            !_isPausedByUser.value &&
            checkMicPermissionSync() &&
            !audioRecorder.isRecording.value &&
            !speechRecognizer.isListening.value &&
            !ttsEngine.isSpeaking.value &&
            !ttsEngine.isPreparingSpeech.value

        if (shouldRun) {
            val online = networkMonitor.isOnline.value
            _alwaysActivePhase.value = if (online) {
                AlwaysActivePhase.STANDBY_WAKE
            } else {
                AlwaysActivePhase.WAITING_NETWORK
            }
            KhizrWakeWordService.resumeAfterActiveCapture()
        } else if (_isPausedByUser.value) {
            _alwaysActivePhase.value = AlwaysActivePhase.PAUSED
        } else if (!KhizrWakeWordService.isServiceRunning.value) {
            _alwaysActivePhase.value = AlwaysActivePhase.STOPPED
        }
    }

    private fun updateActivePhase(phase: AlwaysActivePhase, note: String) {
        _alwaysActivePhase.value = phase
        KhizrWakeWordService.updateLivePhase(phase, note)
    }

    suspend fun ensureInstalledAppsLoaded(): List<InstalledAppInfo> {
        val existing = installedApps.value
        if (existing.isNotEmpty()) return existing
        val loaded = withContext(Dispatchers.IO) {
            KhizrSmartActionsHelper.queryLaunchableApps(appContext, includeIcons = false)
        }
        installedApps.value = loaded
        runtimeScope.launch(Dispatchers.IO) {
            installedApps.value = KhizrSmartActionsHelper.queryLaunchableApps(appContext, includeIcons = true)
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
        val launchRes = intelligenceHub.androidControl.launchApp(app)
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
        runtimeScope.launch(Dispatchers.IO) {
            historyRepo.appendMessage(
                sessionId = resolvedSessionId,
                role = ChatMessageEntity.ROLE_MODEL,
                content = assistantReply,
                languageTag = currentLang.code
            )
        }
        if (fromVoice || continuousVoiceMode.value) {
            recordVoiceHistory(
                command = prompt,
                summary = assistantReply,
                status = if (pendingContactDisambiguation.value != null) "Waiting Selection" else "Completed"
            )
        }
        speakReplyOrStandby(assistantReply, currentPrefs, fromVoice)
    }

    fun selectContactDisambiguation(contact: ResolvedContact) {
        val pending = pendingContactDisambiguation.value ?: return
        pendingContactDisambiguation.value = null
        val steps = buildDisambiguatedSteps(contact, pending)
        submitResolvedSteps(
            goal = pending.originalGoal.ifBlank { "${pending.query} (${contact.displayName})" },
            steps = steps
        )
    }

    fun dismissContactDisambiguation() {
        pendingContactDisambiguation.value = null
    }

    fun dismissScreenShareConsentPrompt() {
        needsScreenShareConsentPrompt.value = null
    }

    fun dismissContactsPermissionPrompt() {
        needsContactsPermissionPrompt.value = null
    }

    fun retryAfterContactsPermissionGranted() {
        val queuedGoal = needsContactsPermissionPrompt.value ?: return
        needsContactsPermissionPrompt.value = null
        submitMessageInternal(
            rawPrompt = queuedGoal,
            fromVoice = false,
            fromHandsFreeWake = false,
            explicitAppChoice = null
        )
    }

    fun startScreenCaptureFromConsent(context: Context, resultCode: Int, data: android.content.Intent?) {
        val queuedQuestion = needsScreenShareConsentPrompt.value
        needsScreenShareConsentPrompt.value = null
        KhizrScreenCaptureManager.startWithConsentResult(context, resultCode, data)
        if (!queuedQuestion.isNullOrBlank()) {
            runtimeScope.launch {
                delay(700L)
                if (KhizrScreenCaptureManager.state.value.isSessionActive) {
                    submitMessageInternal(
                        rawPrompt = queuedQuestion,
                        fromVoice = false,
                        fromHandsFreeWake = false,
                        explicitAppChoice = null
                    )
                }
            }
        }
    }

    fun stopScreenCapture(context: Context) {
        KhizrScreenCaptureManager.stopSession(context)
    }

    fun requestScreenQuestion(question: String) {
        val clean = question.trim().ifBlank { "Meri screen ko samjho" }
        if (!KhizrScreenCaptureManager.state.value.isSessionActive) {
            needsScreenShareConsentPrompt.value = clean
            return
        }
        submitMessageInternal(
            rawPrompt = clean,
            fromVoice = false,
            fromHandsFreeWake = false,
            explicitAppChoice = null
        )
    }

    fun loadWeatherForCity(cityQuery: String) {
        val clean = cityQuery.trim()
        if (clean.isEmpty()) return
        runtimeScope.launch {
            weatherState.value = weatherState.value.copy(isLoading = true, errorMessage = null)
            weatherRepo.fetchWeatherForCity(clean).fold(
                onSuccess = { report ->
                    val spoken = KhizrWeatherRepository.formatSpokenWeatherBrief(
                        report = report,
                        languageMode = preferences.value.languageMode
                    )
                    val recents = (listOf(report.location.name) + weatherState.value.recentCities)
                        .distinctBy { it.lowercase(Locale.ROOT) }
                        .take(8)
                    weatherState.value = weatherState.value.copy(
                        isLoading = false,
                        report = report,
                        recentCities = recents,
                        errorMessage = null,
                        spokenSummary = spoken
                    )
                },
                onFailure = { err ->
                    weatherState.value = weatherState.value.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to load weather for \"$clean\"."
                    )
                }
            )
        }
    }

    fun loadWeatherForMyArea() {
        runtimeScope.launch {
            weatherState.value = weatherState.value.copy(isLoading = true, errorMessage = null)
            weatherRepo.fetchWeatherForCurrentArea(appContext).fold(
                onSuccess = { report ->
                    val spoken = KhizrWeatherRepository.formatSpokenWeatherBrief(
                        report = report,
                        languageMode = preferences.value.languageMode
                    )
                    weatherState.value = weatherState.value.copy(
                        isLoading = false,
                        report = report,
                        errorMessage = null,
                        spokenSummary = spoken
                    )
                },
                onFailure = { err ->
                    weatherState.value = weatherState.value.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Unable to fetch local area weather."
                    )
                }
            )
        }
    }

    fun compareWeatherCities(firstCity: String, secondCity: String) {
        val c1 = firstCity.trim()
        val c2 = secondCity.trim()
        if (c1.isEmpty() || c2.isEmpty()) return
        runtimeScope.launch {
            weatherState.value = weatherState.value.copy(isLoading = true, errorMessage = null)
            val r1 = weatherRepo.fetchWeatherForCity(c1)
            val r2 = weatherRepo.fetchWeatherForCity(c2)
            if (r1.isSuccess && r2.isSuccess) {
                val rep1 = r1.getOrThrow()
                val rep2 = r2.getOrThrow()
                val brief = KhizrWeatherRepository.formatComparisonBrief(
                    first = rep1,
                    second = rep2,
                    languageMode = preferences.value.languageMode
                )
                weatherState.value = weatherState.value.copy(
                    isLoading = false,
                    report = rep1,
                    comparisonReport = rep2,
                    errorMessage = null,
                    spokenSummary = brief
                )
            } else {
                val err = r1.exceptionOrNull() ?: r2.exceptionOrNull()
                weatherState.value = weatherState.value.copy(
                    isLoading = false,
                    errorMessage = err?.localizedMessage ?: "Unable to compare $c1 and $c2 weather."
                )
            }
        }
    }

    private fun buildDisambiguatedSteps(
        selected: ResolvedContact,
        pending: PendingContactDisambiguation
    ): List<AutomationStep> {
        val firstStep = when (pending.purpose) {
            ContactDisambiguationPurpose.OPEN_WHATSAPP_CHAT -> AutomationStep(
                id = 1,
                type = AutomationActionType.OPEN_CONTACT_WHATSAPP,
                description = "Open WhatsApp chat with ${selected.displayName}",
                argument = "${selected.displayName}|${selected.phoneNumber}"
            )
            ContactDisambiguationPurpose.CALL_CONTACT -> AutomationStep(
                id = 1,
                type = AutomationActionType.CALL_CONTACT,
                description = "Call ${selected.displayName} (${selected.phoneNumber}) via Android Dialer",
                argument = "${selected.displayName}|${selected.phoneNumber}",
                requiresConfirmation = true
            )
            ContactDisambiguationPurpose.PREPARE_WHATSAPP_REPLY -> AutomationStep(
                id = 1,
                type = AutomationActionType.PREPARE_CONTACT_REPLY,
                description = "Prepare WhatsApp reply to ${selected.displayName} (${selected.phoneNumber}): \"${pending.draftMessage}\"",
                argument = "WA|${selected.displayName}|${selected.phoneNumber}|${pending.draftMessage}",
                requiresConfirmation = true
            )
        }
        val tail = pending.remainingSteps.mapIndexed { idx, step -> step.copy(id = idx + 2) }
        return listOf(firstStep) + tail
    }

    private fun submitResolvedSteps(goal: String, steps: List<AutomationStep>) {
        val currentPrefs = preferences.value
        val existingSessionId = activeSessionId.value
        val activeUid = _activeUserId.value ?: currentPrefs.activeUserId
        activeGenerationJob?.cancel()
        activeGenerationJob = runtimeScope.launch {
            isGenerating.value = true
            try {
                val priorHistory = if (existingSessionId == null) {
                    emptyList()
                } else {
                    withContext(Dispatchers.IO) { historyRepo.getMessagesOnce(existingSessionId) }
                }
                val sessionPersistDeferred = async(Dispatchers.IO) {
                    val resolvedId = existingSessionId ?: historyRepo.createSession(
                        firstUserMessage = goal,
                        languageMode = currentPrefs.languageMode,
                        ownerUid = activeUid
                    )
                    historyRepo.appendMessage(
                        sessionId = resolvedId,
                        role = ChatMessageEntity.ROLE_USER,
                        content = goal,
                        languageTag = currentPrefs.languageMode.code
                    )
                    resolvedId
                }
                executeSmartAutomationPlan(
                    goal = goal,
                    steps = steps,
                    priorHistory = priorHistory,
                    existingSessionId = existingSessionId,
                    sessionPersistDeferred = sessionPersistDeferred,
                    currentPrefs = currentPrefs,
                    fromVoice = false,
                    fromHandsFreeWake = false
                )
            } finally {
                activeControlTask.value = null
                isGenerating.value = false
            }
        }
    }

    private suspend fun executeLiveScreenAnalysis(question: String): AutomationStepOutcome {
        if (!KhizrScreenCaptureManager.state.value.isSessionActive) {
            needsScreenShareConsentPrompt.value = question
            return AutomationStepOutcome(
                success = false,
                message = "Screen sharing is not active yet. Approve the screen-sharing consent dialog so KHIZR can view and explain your screen."
            )
        }
        if (!networkMonitor.isOnline.value) {
            return AutomationStepOutcome(
                success = false,
                message = "Internet is offline. Screen visual analysis requires a live Gemini connection."
            )
        }
        if (KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                activePackage = KhizrAccessibilityStore.activePackage.value
            )
        ) {
            return AutomationStepOutcome(
                success = false,
                message = "Protected banking, wallet, authenticator, or password screen detected. Screen capture is paused for your privacy."
            )
        }
        activeControlTask.value = "Inspecting current screen via Gemini Vision…"
        val frameResult = KhizrScreenCaptureManager.captureSingleFrame()
        val bitmap = frameResult.getOrElse { err ->
            return AutomationStepOutcome(
                success = false,
                message = err.localizedMessage ?: "Could not capture a live frame from your screen."
            )
        }
        if (KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                activePackage = KhizrAccessibilityStore.activePackage.value
            )
        ) {
            runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
            return AutomationStepOutcome(
                success = false,
                message = "Protected banking, wallet, authenticator, or password screen detected. Frame was discarded without uploading."
            )
        }
        return try {
            val prefs = preferences.value
            val prompt = KhizrScreenCaptureManager.buildScreenQuestionPrompt(question)
            val answer = aiRepo.analyzeImageWithGemini(
                bitmap = bitmap,
                question = prompt,
                languageMode = prefs.languageMode,
                responseStyle = prefs.responseStyle,
                onPartialUpdate = { partial -> streamingReply.value = partial }
            )
            if (answer.isBlank()) {
                AutomationStepOutcome(false, "Gemini returned an empty screen analysis. Please try again.")
            } else {
                AutomationStepOutcome(true, answer)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Screen analysis failed."
            KhizrScreenCaptureManager.reportError(msg)
            AutomationStepOutcome(false, msg)
        } finally {
            runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
        }
    }

    private suspend fun executeWeatherQueryOutcome(rawQuery: String): AutomationStepOutcome {
        if (!networkMonitor.isOnline.value) {
            return AutomationStepOutcome(
                success = false,
                message = "Internet is offline. Connect to Wi-Fi or mobile data to fetch live weather forecasts."
            )
        }
        val parsed = KhizrWeatherRepository.parseWeatherCommand(rawQuery)
        val lang = preferences.value.languageMode
        activeControlTask.value = "Fetching live Open-Meteo weather…"
        weatherState.value = weatherState.value.copy(isLoading = true, errorMessage = null)

        val result = when (parsed) {
            is WeatherIntentQuery.UseCurrentArea -> weatherRepo.fetchWeatherForCurrentArea(appContext)
            is WeatherIntentQuery.SingleCity -> {
                val targetCity = parsed.cityQuery?.takeIf { it.isNotBlank() }
                    ?: weatherState.value.report?.location?.name
                    ?: "Lahore"
                weatherRepo.fetchWeatherForCity(targetCity)
            }
            is WeatherIntentQuery.CompareCities -> {
                return executeWeatherCompareOutcome(parsed.firstCity, parsed.secondCity)
            }
            null -> weatherRepo.fetchWeatherForCity(rawQuery)
        }

        return result.fold(
            onSuccess = { report ->
                val brief = KhizrWeatherRepository.formatSpokenWeatherBrief(
                    report = report,
                    languageMode = lang,
                    askTomorrow = (parsed as? WeatherIntentQuery.SingleCity)?.askTomorrow == true,
                    askWeekly = (parsed as? WeatherIntentQuery.SingleCity)?.askWeekly == true ||
                        (parsed as? WeatherIntentQuery.UseCurrentArea)?.askWeekly == true,
                    askRain = (parsed as? WeatherIntentQuery.SingleCity)?.askRain == true ||
                        (parsed as? WeatherIntentQuery.UseCurrentArea)?.askRain == true
                )
                val recents = (listOf(report.location.name) + weatherState.value.recentCities)
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .take(8)
                weatherState.value = weatherState.value.copy(
                    isLoading = false,
                    report = report,
                    recentCities = recents,
                    errorMessage = null,
                    spokenSummary = brief
                )
                AutomationStepOutcome(true, brief)
            },
            onFailure = { err ->
                val msg = err.localizedMessage ?: "Unable to fetch live weather."
                weatherState.value = weatherState.value.copy(isLoading = false, errorMessage = msg)
                AutomationStepOutcome(false, msg)
            }
        )
    }

    private suspend fun executeWeatherCompareOutcome(
        firstCity: String,
        secondCity: String
    ): AutomationStepOutcome {
        if (!networkMonitor.isOnline.value) {
            return AutomationStepOutcome(
                success = false,
                message = "Internet is offline. Connect to compare live city forecasts."
            )
        }
        activeControlTask.value = "Comparing $firstCity vs $secondCity weather…"
        weatherState.value = weatherState.value.copy(isLoading = true, errorMessage = null)
        val r1 = weatherRepo.fetchWeatherForCity(firstCity)
        val r2 = weatherRepo.fetchWeatherForCity(secondCity)
        return if (r1.isSuccess && r2.isSuccess) {
            val rep1 = r1.getOrThrow()
            val rep2 = r2.getOrThrow()
            val brief = KhizrWeatherRepository.formatComparisonBrief(
                first = rep1,
                second = rep2,
                languageMode = preferences.value.languageMode
            )
            weatherState.value = weatherState.value.copy(
                isLoading = false,
                report = rep1,
                comparisonReport = rep2,
                errorMessage = null,
                spokenSummary = brief
            )
            AutomationStepOutcome(true, brief)
        } else {
            val msg = (r1.exceptionOrNull() ?: r2.exceptionOrNull())?.localizedMessage
                ?: "Unable to compare $firstCity and $secondCity weather."
            weatherState.value = weatherState.value.copy(isLoading = false, errorMessage = msg)
            AutomationStepOutcome(false, msg)
        }
    }

    private fun readLatestNotificationOutcome(filter: String): AutomationStepOutcome {
        if (!KhizrNotificationReaderService.isListenerEnabled(appContext)) {
            return AutomationStepOutcome(
                success = false,
                message = "Notification Reader access is off. Enable 'KHIZR Notification Reader' in Android Notification Access (Privacy & Security) to let KHIZR read incoming messages."
            )
        }
        val latest = KhizrNotificationStore.findLatestMessage(senderFilter = filter.takeIf { it.isNotBlank() })
            ?: return AutomationStepOutcome(
                success = true,
                message = if (filter.isNotBlank()) {
                    "No recent messages from \"$filter\" were received while Notification Reader was active."
                } else {
                    "No recent message notifications were received while Notification Reader was active."
                }
            )
        val timeLabel = runCatching {
            SimpleDateFormat("h:mm a", Locale.US).format(Date(latest.timestampMillis))
        }.getOrDefault("")
        val lang = preferences.value.languageMode
        val msg = if (latest.isHiddenOrSummaryOnly) {
            when (lang) {
                LanguageMode.URDU -> "${latest.appLabel} پر ${latest.senderTitle} کا نوٹیفکیشن ($timeLabel) چھپا ہوا ہے: \"${latest.messageBody}\""
                LanguageMode.ROMAN_URDU -> "${latest.appLabel} par ${latest.senderTitle} ka notification ($timeLabel) summary/hidden hai: \"${latest.messageBody}\"."
                else -> "Latest ${latest.appLabel} notification from ${latest.senderTitle} ($timeLabel) hides its body: \"${latest.messageBody}\"."
            }
        } else {
            when (lang) {
                LanguageMode.URDU -> "${latest.appLabel} پر ${latest.senderTitle} کا تازہ پیغام ($timeLabel): \"${latest.messageBody}\""
                LanguageMode.ROMAN_URDU -> "${latest.appLabel} par ${latest.senderTitle} ka latest message ($timeLabel): \"${latest.messageBody}\""
                else -> "Latest ${latest.appLabel} message from ${latest.senderTitle} ($timeLabel): \"${latest.messageBody}\""
            }
        }
        return AutomationStepOutcome(true, msg)
    }

    private suspend fun executeSmartAutomationPlan(
        goal: String,
        steps: List<AutomationStep>,
        priorHistory: List<ChatMessageEntity>,
        existingSessionId: Long?,
        sessionPersistDeferred: kotlinx.coroutines.Deferred<Long>,
        currentPrefs: KhizrUserPreferences,
        fromVoice: Boolean,
        fromHandsFreeWake: Boolean
    ) {
        val appsNow = ensureInstalledAppsLoaded()
        val observerJob = if (fromVoice || fromHandsFreeWake || continuousVoiceMode.value) {
            launchVoiceConfirmationWatcher(currentPrefs)
        } else {
            null
        }
        val summary = try {
            intelligenceHub.tasks.executeTaskPlan(
                goal = goal,
                steps = steps,
                installedApps = appsNow,
                ownerUid = _activeUserId.value ?: currentPrefs.activeUserId,
                onTorchStateChanged = { isTorchOn.value = it },
                onResolveContact = { query ->
                    val res = KhizrContactResolver.lookupAndResolve(appContext, query)
                    if (res is ContactResolution.PermissionMissing) {
                        needsContactsPermissionPrompt.value = goal
                    }
                    res
                },
                onAmbiguousContact = { disambig ->
                    pendingContactDisambiguation.value = disambig
                },
                onReadLatestMessage = { filter ->
                    readLatestNotificationOutcome(filter)
                },
                onUnderstandScreen = { question ->
                    executeLiveScreenAnalysis(question)
                },
                onWeatherQuery = { rawQ ->
                    executeWeatherQueryOutcome(rawQ)
                },
                onWeatherCompare = { c1, c2 ->
                    executeWeatherCompareOutcome(c1, c2)
                }
            )
        } finally {
            observerJob?.cancel()
            confirmationVoiceJob?.cancel()
        }
        val telemetryAfter = intelligenceHub.androidControl.readTelemetry()
        deviceTelemetry.value = telemetryAfter
        val replyText = if (summary.pausedForDisambiguation) {
            summary.outputMessages.lastOrNull() ?: "Multiple matching contacts found. Please select one."
        } else {
            SmartActionReportFormatter.formatSummaryReply(
                summary = summary,
                telemetry = telemetryAfter,
                isOnline = networkMonitor.isOnline.value
            )
        }
        commitLocalAssistantTurn(
            prompt = goal,
            assistantReply = replyText,
            priorHistory = priorHistory,
            existingSessionId = existingSessionId,
            sessionPersistDeferred = sessionPersistDeferred,
            currentPrefs = currentPrefs,
            fromVoice = fromVoice
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: KhizrAssistantRuntime? = null

        fun getInstance(context: Context): KhizrAssistantRuntime {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: KhizrAssistantRuntime(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
