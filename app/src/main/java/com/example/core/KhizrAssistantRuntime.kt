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
import com.example.model.BuilderStudioState
import com.example.model.KhizrUserPreferences
import com.example.model.LanguageMode
import com.example.model.VoiceInputEngine
import com.example.smart.AppMatchResolution
import com.example.smart.AutomationRunSummary
import com.example.smart.AutomationStep
import com.example.smart.DeviceTelemetryState
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrAutomationEngine
import com.example.smart.KhizrSmartActionsHelper
import com.example.voice.AlwaysActiveGreetingPolicy
import com.example.voice.AlwaysActivePhase
import com.example.voice.AudioCaptureResult
import com.example.voice.KhizrAlwaysActivePolicy
import com.example.voice.KhizrAudioRecorder
import com.example.voice.KhizrBootUnlockReceiver
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.KhizrTtsEngine
import com.example.voice.KhizrWakeWordService
import com.example.voice.UnlockAction
import com.example.voice.VoiceConfirmationDecision
import com.example.voice.VoiceConfirmationMatcher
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
    val aiRepo = KhizrAiRepository()
    val imageRepo = KhizrImageRepository()
    val networkMonitor = KhizrNetworkMonitor(appContext)
    val audioRecorder = KhizrAudioRecorder()
    val speechRecognizer = KhizrSpeechRecognizer(appContext)
    val automationEngine = KhizrAutomationEngine(appContext)
    val greetingPolicy = AlwaysActiveGreetingPolicy()

    val errorMessage = MutableStateFlow<String?>(null)

    val ttsEngine = KhizrTtsEngine(
        context = appContext,
        scope = runtimeScope,
        onError = { message -> errorMessage.value = message },
        onPlaybackFinished = { onTtsPlaybackFinished() }
    )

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
    val sharedIncomingText = MutableStateFlow<String?>(null)
    val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val deviceTelemetry = MutableStateFlow(DeviceTelemetryState())
    val activeControlTask = MutableStateFlow<String?>(null)
    val pendingAppDisambiguation = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val isTorchOn = MutableStateFlow(false)

    private val _alwaysActivePhase = MutableStateFlow(AlwaysActivePhase.STOPPED)
    val alwaysActivePhase: StateFlow<AlwaysActivePhase> = _alwaysActivePhase.asStateFlow()

    private val _isPausedByUser = MutableStateFlow(false)
    val isPausedByUser: StateFlow<Boolean> = _isPausedByUser.asStateFlow()

    private val _geminiConnectionReady = MutableStateFlow(false)
    val geminiConnectionReady: StateFlow<Boolean> = _geminiConnectionReady.asStateFlow()

    private val _hasForegroundUi = MutableStateFlow(false)
    val hasForegroundUi: StateFlow<Boolean> = _hasForegroundUi.asStateFlow()

    private val _listeningScreenRequested = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val listeningScreenRequested: kotlinx.coroutines.flow.SharedFlow<Unit> = _listeningScreenRequested

    var activeGenerationJob: Job? = null
    var activeTranscriptionJob: Job? = null
    var activeImageJob: Job? = null
    var activeBuilderJob: Job? = null
    var voiceStartJob: Job? = null
    private var confirmationVoiceJob: Job? = null

    var inMemorySessionId: Long? = null
    val inMemoryMessages = mutableListOf<ChatMessageEntity>()
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedAtNs: Long = 0L

    @Volatile
    private var pendingPostVoiceCallback: (() -> Unit)? = null

    init {
        networkMonitor.start()
        speechRecognizer.warmUp()
        ttsEngine.warmUp()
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

    fun setForegroundUiVisible(visible: Boolean) {
        _hasForegroundUi.value = visible
    }

    fun warmUpGeminiConnection() {
        runtimeScope.launch {
            val initialized = runCatching { aiRepo.warmUp() }.getOrDefault(false)
            _geminiConnectionReady.value = initialized && networkMonitor.isOnline.value
        }
    }

    private fun onNetworkRestored() {
        Log.i(TAG, "Network restored (${networkMonitor.snapshot.value.networkLabel}); warming Gemini.")
        warmUpGeminiConnection()
        ttsEngine.warmUp()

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
            ttsEngine.warmUp()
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
        _isPausedByUser.value = false
        runtimeScope.launch {
            prefsRepo.setAlwaysActiveEnabled(enabled)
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
        }
        KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
        if (notifyService) {
            KhizrWakeWordService.stop(appContext)
        }
        _alwaysActivePhase.value = AlwaysActivePhase.STOPPED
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
        if (!greetingPolicy.shouldAnnounceGreeting(
                alwaysActiveEnabled = prefs.alwaysActiveEnabled,
                greetingEnabled = prefs.alwaysActiveGreetingEnabled,
                hasMicPermission = hasMic,
                isOnline = online,
                isUserPaused = _isPausedByUser.value,
                nowMs = System.currentTimeMillis()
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
            text = KhizrAlwaysActivePolicy.VOICE_GREETING_MESSAGE,
            languageMode = greetingLang,
            pitch = prefs.voicePitch,
            rate = prefs.voiceRate
        )
    }

    /**
     * Entry point called when "Hey KHIZR" wake phrase is recognized by [KhizrWakeWordService].
     * - Never activates if user paused Always Active or mic permission is missing.
     * - If the user only spoke "Hey KHIZR", starts full-command listening with end-of-speech detection.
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

        if (cleanedTrailing.isNotBlank()) {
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

    fun startCompleteCommandListening(
        fromHandsFreeWake: Boolean,
        onBeforeErrorOrFinish: () -> Unit = {}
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

        val wasSpeaking = ttsEngine.isSpeaking.value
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

                val priorHistory = if (existingSessionId == null) {
                    emptyList()
                } else {
                    withContext(Dispatchers.IO) {
                        historyRepo.getMessagesOnce(existingSessionId)
                    }
                }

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
                    val candidateQuery = directQuery ?: if (
                        networkMonitor.isOnline.value && KhizrAppCommandEngine.hasIndirectAppOpenCue(prompt)
                    ) {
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
                        val deterministicPlan = KhizrAppCommandEngine.parseAutomationPlan(prompt)
                        val automationPlan = deterministicPlan ?: if (
                            networkMonitor.isOnline.value && KhizrAppCommandEngine.hasIndirectAutomationCue(prompt)
                        ) {
                            activeControlTask.value = "Planning smart actions via Gemini…"
                            val appsNow = ensureInstalledAppsLoaded()
                            aiRepo.planAutomationSteps(prompt, appsNow.map { it.label })
                        } else {
                            null
                        }

                        if (!automationPlan.isNullOrEmpty()) {
                            val appsNow = ensureInstalledAppsLoaded()
                            val observerJob = if (fromVoice || fromHandsFreeWake) {
                                launchVoiceConfirmationWatcher(currentPrefs)
                            } else {
                                null
                            }
                            val summary = try {
                                automationEngine.executePlan(
                                    goal = prompt,
                                    initialSteps = automationPlan,
                                    installedApps = appsNow,
                                    onTorchStateChanged = { isTorchOn.value = it },
                                    onSaveNote = { title, content, isTodo ->
                                        notesRepo.addNote(title, content, isTodo)
                                    }
                                )
                            } finally {
                                observerJob?.cancel()
                                confirmationVoiceJob?.cancel()
                            }
                            deviceTelemetry.value = KhizrSmartActionsHelper.readDeviceTelemetry(appContext)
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
                                    when (VoiceConfirmationMatcher.evaluate(spoken)) {
                                        VoiceConfirmationDecision.APPROVED ->
                                            automationEngine.resolveConfirmation(true)
                                        VoiceConfirmationDecision.REJECTED ->
                                            automationEngine.resolveConfirmation(false)
                                        VoiceConfirmationDecision.UNCLEAR -> {
                                            // Leave UI dialog active if unclear; user can tap dialog button
                                            automationEngine.resolveConfirmation(false)
                                        }
                                    }
                                },
                                onError = {
                                    // Avoid hanging forever hands-free if no confirmation heard
                                    automationEngine.resolveConfirmation(false)
                                }
                            )
                        }
                    }
                    ttsEngine.speak(
                        text = promptText,
                        languageMode = prefs.languageMode,
                        pitch = prefs.voicePitch,
                        rate = prefs.voiceRate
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
            rate = prefs.voiceRate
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
                rate = prefs.voiceRate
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
        val launchRes = KhizrSmartActionsHelper.launchApp(appContext, app.packageName)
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
        speakReplyOrStandby(assistantReply, currentPrefs, fromVoice)
    }

    private fun formatAutomationReply(summary: AutomationRunSummary): String {
        val joined = summary.outputMessages.filter { it.isNotBlank() }.joinToString("\n")
        return if (joined.isNotBlank()) joined else "Smart action completed."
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
