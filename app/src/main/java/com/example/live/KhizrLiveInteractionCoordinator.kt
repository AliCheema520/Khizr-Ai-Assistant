package com.example.live

import android.content.Context
import android.graphics.Bitmap
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrSmartActionsHelper
import com.example.vision.KhizrScreenCaptureManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Synchronized multimodal Live Interaction coordinator combining:
 * - Opt-in MediaProjection frame streaming ([KhizrLiveScreenStreamEngine])
 * - Opt-in Accessibility actions & manual interruption detection ([KhizrAccessibilityStore])
 * - Non-blocking visual pointer & annotation overlays ([KhizrFloatingOverlayController])
 * - Pre-action safety gating ([KhizrSafetyGuard])
 * - Latency tracking, timeline history, and voice/text mode switching without restart.
 */
class KhizrLiveInteractionCoordinator(
    private val context: Context,
    private val visionAnalyzer: KhizrLiveVisionAnalyzer = KhizrLiveVisionAnalyzer(),
    private val onSpeakReply: (String) -> Unit = {},
    private val onStopSpeech: () -> Unit = {},
    private val onOpenAppByName: (String) -> Boolean = { false },
    private val onExecuteTaskCommand: (String) -> Boolean = { false }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LiveInteractionUiState())
    val state: StateFlow<LiveInteractionUiState> = _state.asStateFlow()

    private val _latestFramePreview = MutableStateFlow<Bitmap?>(null)
    val latestFramePreview: StateFlow<Bitmap?> = _latestFramePreview.asStateFlow()

    private val recentCompletedActions = mutableListOf<String>()
    private var streamingLoopJob: Job? = null
    private var activeTurnJob: Job? = null
    private var interruptionCollectorJob: Job? = null
    private var stepIdCounter = 1L
    private var lastSubmittedInstruction: LastInstructionParams? = null

    private data class LastInstructionParams(
        val text: String,
        val languageMode: LanguageMode,
        val responseStyle: ResponseStyle,
        val userDisplayName: String?,
        val isOnline: Boolean,
        val autoSpeak: Boolean
    )

    init {
        interruptionCollectorJob = scope.launch {
            KhizrAccessibilityStore.manualInterruptionEvents.collect { note ->
                if (_state.value.phase == LiveSessionPhase.EXECUTING_ACTION ||
                    _state.value.phase == LiveSessionPhase.STREAMING_ACTIVE ||
                    _state.value.phase == LiveSessionPhase.THINKING
                ) {
                    activeTurnJob?.cancel()
                    KhizrLiveScreenStreamEngine.pause()
                    appendTimeline("Manual Control", note, "WAITING")
                    _state.value = _state.value.copy(
                        phase = LiveSessionPhase.MANUAL_CONTROL,
                        isScreenStreamPaused = true,
                        pendingConfirmationAction = null,
                        currentActionLabel = "Paused — user took manual control",
                        lastProactiveHint = note
                    )
                }
            }
        }
    }

    fun refreshPermissions() {
        val accEnabled = KhizrAccessibilityStore.isAccessibilityEnabledInSettings(context) ||
            KhizrAccessibilityStore.isConnected.value
        val overlayGranted = KhizrFloatingOverlayController.canDrawOverlays(context)
        val screenActive = KhizrScreenCaptureManager.state.value.isSessionActive
        _state.value = _state.value.copy(
            isAccessibilityEnabled = accEnabled,
            isFloatingOverlayPermissionGranted = overlayGranted,
            isScreenStreamActive = screenActive
        )
    }

    fun setInputMode(mode: LiveInputMode) {
        // Switching Voice <-> Text preserves active session, screen context, and timeline
        _state.value = _state.value.copy(inputMode = mode)
    }

    fun setFrameQuality(quality: LiveFrameQuality) {
        _state.value = _state.value.copy(quality = quality)
    }

    fun setOverlayVisible(visible: Boolean) {
        _state.value = _state.value.copy(isOverlayVisible = visible)
        KhizrPresenceStateManager.setOverlayHiddenByUser(!visible)
        if (!visible) {
            KhizrFloatingOverlayController.hide()
            KhizrFloatingLogoController.hide()
        } else {
            KhizrFloatingOverlayController.showOrUpdate(
                context = context,
                annotations = _state.value.annotations,
                cursor = _state.value.cursor,
                visible = true
            )
        }
    }

    fun setMuted(muted: Boolean) {
        if (muted) onStopSpeech()
        _state.value = _state.value.copy(isMuted = muted)
        appendTimeline(
            title = if (muted) "Muted" else "Unmuted",
            detail = if (muted) "Voice replies & mic indicator muted" else "Voice interaction unmuted",
            status = "DONE"
        )
    }

    fun toggleMute() {
        setMuted(!_state.value.isMuted)
    }

    fun retryLastInstruction() {
        val last = lastSubmittedInstruction ?: return
        submitLiveInstruction(
            instruction = last.text,
            languageMode = last.languageMode,
            responseStyle = last.responseStyle,
            userDisplayName = last.userDisplayName,
            isOnline = last.isOnline,
            autoSpeak = last.autoSpeak
        )
    }

    fun startLiveSession(isOnline: Boolean = true, isMetered: Boolean = false) {
        refreshPermissions()
        val adaptedQuality = KhizrLiveScreenStreamEngine.adaptQualityForNetwork(isOnline, isMetered)
        KhizrLiveScreenStreamEngine.startSession()
        KhizrAccessibilityStore.isLiveSessionMonitoring = true
        recentCompletedActions.clear()

        val screenActive = KhizrScreenCaptureManager.state.value.isSessionActive
        _state.value = _state.value.copy(
            phase = if (screenActive) LiveSessionPhase.STREAMING_ACTIVE else LiveSessionPhase.REQUESTING_PERMISSION,
            quality = adaptedQuality,
            isScreenStreamActive = screenActive,
            isScreenStreamPaused = false,
            isVoiceSessionActive = true,
            lastError = null,
            streamStats = KhizrLiveScreenStreamEngine.stats.value,
            currentScreenSummary = if (screenActive) {
                "Live screen session active. Listening for voice or text instructions."
            } else {
                "Grant screen sharing permission to begin live visual understanding."
            }
        )
        appendTimeline("Session Started", "Quality: ${adaptedQuality.displayName}", "DONE")
        if (screenActive) {
            startObservationLoop()
        }
    }

    fun onScreenCaptureReady() {
        refreshPermissions()
        if (!KhizrScreenCaptureManager.state.value.isSessionActive) return
        KhizrAccessibilityStore.isLiveSessionMonitoring = true
        if (_state.value.streamStats.sessionStartedMillis == null) {
            KhizrLiveScreenStreamEngine.startSession()
        }
        _state.value = _state.value.copy(
            phase = LiveSessionPhase.STREAMING_ACTIVE,
            isScreenStreamActive = true,
            isScreenStreamPaused = false,
            lastError = null
        )
        appendTimeline("Screen Connected", "MediaProjection live stream ready", "DONE")
        startObservationLoop()
    }

    fun pauseSession() {
        KhizrLiveScreenStreamEngine.pause()
        activeTurnJob?.cancel()
        _state.value = _state.value.copy(
            phase = LiveSessionPhase.PAUSED,
            isScreenStreamPaused = true,
            currentActionLabel = "Paused by user"
        )
        appendTimeline("Session Paused", "Frame streaming suspended", "WAITING")
    }

    fun resumeSession() {
        KhizrLiveScreenStreamEngine.resume()
        val nextPhase = if (KhizrScreenCaptureManager.state.value.isSessionActive) {
            LiveSessionPhase.STREAMING_ACTIVE
        } else {
            LiveSessionPhase.IDLE
        }
        _state.value = _state.value.copy(
            phase = nextPhase,
            isScreenStreamPaused = false,
            currentActionLabel = ""
        )
        appendTimeline("Session Resumed", "Live observation active again", "DONE")
        if (nextPhase == LiveSessionPhase.STREAMING_ACTIVE && streamingLoopJob?.isActive != true) {
            startObservationLoop()
        }
    }

    fun takeManualControl() {
        activeTurnJob?.cancel()
        KhizrLiveScreenStreamEngine.pause()
        _state.value = _state.value.copy(
            phase = LiveSessionPhase.MANUAL_CONTROL,
            isScreenStreamPaused = true,
            pendingConfirmationAction = null,
            cursor = _state.value.cursor.copy(visible = false),
            currentActionLabel = "Manual control active — agent stopped."
        )
        KhizrFloatingOverlayController.hide()
        appendTimeline("Manual Control", "User took control; pending actions cleared", "WAITING")
    }

    fun stopAllNow(stopScreenCaptureToo: Boolean = true) {
        activeTurnJob?.cancel()
        streamingLoopJob?.cancel()
        streamingLoopJob = null
        KhizrLiveScreenStreamEngine.stopSession()
        KhizrAccessibilityStore.isLiveSessionMonitoring = false
        KhizrFloatingOverlayController.hide()
        _latestFramePreview.value = null
        if (stopScreenCaptureToo) {
            KhizrScreenCaptureManager.stopSession(context)
        }
        _state.value = _state.value.copy(
            phase = LiveSessionPhase.IDLE,
            isScreenStreamActive = false,
            isScreenStreamPaused = false,
            isVoiceSessionActive = false,
            pendingConfirmationAction = null,
            annotations = emptyList(),
            cursor = LiveCursorState(),
            currentActionLabel = "",
            currentScreenSummary = "Live interaction stopped. Zero screen frames retained on disk.",
            streamStats = KhizrLiveScreenStreamEngine.stats.value
        )
        appendTimeline("Stopped", "Live screen, voice, and overlay cleared", "CANCELLED")
    }

    fun endVoiceOnly() {
        _state.value = _state.value.copy(isVoiceSessionActive = false, inputMode = LiveInputMode.TEXT)
        appendTimeline("Voice Ended", "Switched to text-only live control", "DONE")
    }

    fun submitLiveInstruction(
        instruction: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle,
        userDisplayName: String? = null,
        isOnline: Boolean = true,
        autoSpeak: Boolean = true,
        voiceRecognitionMs: Long? = null
    ) {
        val clean = instruction.trim()
        if (clean.isEmpty()) return

        when (matchVoiceControlCommand(clean)) {
            VoiceControlIntent.STOP -> {
                onStopSpeech()
                stopAllNow(stopScreenCaptureToo = true)
                return
            }
            VoiceControlIntent.MANUAL_CONTROL -> {
                onStopSpeech()
                takeManualControl()
                return
            }
            VoiceControlIntent.PAUSE -> {
                onStopSpeech()
                pauseSession()
                return
            }
            VoiceControlIntent.RESUME -> {
                resumeSession()
                return
            }
            VoiceControlIntent.NONE -> Unit
        }

        // Delegate multi-action device / WhatsApp / contact / YouTube commands to the existing TaskEngine pipeline
        if (shouldDelegateToTaskEngine(clean) && onExecuteTaskCommand(clean)) {
            _state.value = _state.value.copy(
                phase = LiveSessionPhase.EXECUTING_ACTION,
                lastUserInstruction = clean,
                currentTaskTitle = clean.take(64),
                currentActionLabel = "Running via KHIZR TaskEngine…",
                lastError = null
            )
            appendTimeline("TaskEngine", clean.take(64), "ACTIVE")
            return
        }

        lastSubmittedInstruction = LastInstructionParams(
            text = clean,
            languageMode = languageMode,
            responseStyle = responseStyle,
            userDisplayName = userDisplayName,
            isOnline = isOnline,
            autoSpeak = autoSpeak
        )

        if (!isOnline) {
            _state.value = _state.value.copy(
                phase = LiveSessionPhase.ERROR,
                lastError = "Internet is offline. Live AI visual analysis requires connectivity."
            )
            return
        }

        activeTurnJob?.cancel()
        activeTurnJob = scope.launch {
            _state.value = _state.value.copy(
                phase = LiveSessionPhase.THINKING,
                lastUserInstruction = clean,
                currentTaskTitle = clean.take(64),
                currentActionLabel = "Capturing & analyzing screen…",
                lastError = null,
                latency = _state.value.latency.copy(voiceRecognitionMs = voiceRecognitionMs)
            )
            appendTimeline("Instruction", clean.take(64), "ACTIVE")

            val preCapturePkg = KhizrAccessibilityStore.activePackage.value
            val preCaptureElements = KhizrAccessibilityStore.visibleElements.value
            if (KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = preCapturePkg,
                    hasVisiblePasswordField = preCaptureElements.any { it.isPasswordField }
                )
            ) {
                _latestFramePreview.value = null
                KhizrFloatingOverlayController.hide()
                _state.value = _state.value.copy(
                    phase = LiveSessionPhase.ERROR,
                    currentActionLabel = "Paused on protected screen",
                    lastError = "Protected banking, wallet, authenticator, or password screen detected. Screen capture is paused for your privacy."
                )
                appendTimeline("Blocked", "Protected screen active", "BLOCKED")
                return@launch
            }

            val capStart = System.currentTimeMillis()
            val frameRes = if (KhizrScreenCaptureManager.state.value.isSessionActive) {
                KhizrScreenCaptureManager.captureSingleFrame()
            } else {
                Result.failure(IllegalStateException("Screen sharing is not active."))
            }
            val capMs = System.currentTimeMillis() - capStart

            val bitmap = frameRes.getOrNull()
            if (bitmap == null) {
                _state.value = _state.value.copy(
                    phase = LiveSessionPhase.ERROR,
                    lastError = frameRes.exceptionOrNull()?.localizedMessage
                        ?: "Start Live Screen Sharing first so KHIZR can see what is on screen."
                )
                appendTimeline("Frame Error", "Screen sharing not active", "FAILED")
                return@launch
            }

            val activePkg = KhizrAccessibilityStore.activePackage.value
            val elements = KhizrAccessibilityStore.visibleElements.value
            val screenHasPassword = elements.any { it.isPasswordField }
            if (KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = activePkg,
                    hasVisiblePasswordField = screenHasPassword
                )
            ) {
                runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
                _latestFramePreview.value = null
                KhizrFloatingOverlayController.hide()
                _state.value = _state.value.copy(
                    phase = LiveSessionPhase.ERROR,
                    currentActionLabel = "Paused on protected screen",
                    lastError = "Protected banking, wallet, authenticator, or password screen detected. Frame was discarded without uploading."
                )
                appendTimeline("Blocked", "Protected screen active", "BLOCKED")
                return@launch
            }

            _latestFramePreview.value = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            KhizrLiveScreenStreamEngine.evaluateFrame(
                bitmap = bitmap,
                activePackage = activePkg,
                quality = _state.value.quality,
                forceSend = true
            )

            val aiStart = System.currentTimeMillis()
            val analysisRes = visionAnalyzer.analyzeFrame(
                bitmap = bitmap,
                userInstruction = clean,
                activePackage = activePkg,
                visibleElements = elements,
                previousSummary = _state.value.currentScreenSummary,
                recentActions = recentCompletedActions,
                languageMode = languageMode,
                responseStyle = responseStyle,
                userDisplayName = userDisplayName
            )
            val aiMs = System.currentTimeMillis() - aiStart
            runCatching { if (!bitmap.isRecycled) bitmap.recycle() }

            val analysis = analysisRes.getOrElse { err ->
                if (err is CancellationException) throw err
                _state.value = _state.value.copy(
                    phase = LiveSessionPhase.ERROR,
                    lastError = err.localizedMessage ?: "Live visual analysis failed.",
                    latency = _state.value.latency.copy(frameCaptureMs = capMs, aiInferenceMs = aiMs)
                )
                appendTimeline("Analysis Failed", err.localizedMessage ?: "Error", "FAILED")
                return@launch
            }

            val cursorState = buildCursorFromAction(analysis.plannedAction, isPending = false)
            _state.value = _state.value.copy(
                activeAppName = analysis.activeAppName.ifBlank { _state.value.activeAppName },
                activePackageName = activePkg,
                currentScreenSummary = analysis.screenSummary,
                lastAssistantReply = analysis.spokenReply,
                isScreenLoading = analysis.isLoading,
                isScreenErrorVisible = analysis.isErrorVisible,
                annotations = analysis.annotations,
                visibleElements = analysis.elements,
                cursor = cursorState,
                streamStats = KhizrLiveScreenStreamEngine.stats.value,
                latency = _state.value.latency.copy(frameCaptureMs = capMs, aiInferenceMs = aiMs)
            )
            syncFloatingOverlay()

            if (autoSpeak && !_state.value.isMuted && analysis.spokenReply.isNotBlank()) {
                val ttsStart = System.currentTimeMillis()
                onSpeakReply(analysis.spokenReply)
                _state.value = _state.value.copy(
                    latency = _state.value.latency.copy(ttsStartMs = System.currentTimeMillis() - ttsStart)
                )
            }

            val action = analysis.plannedAction
            if (action == null || action.type in setOf(LiveScreenActionType.GUIDE_ONLY, LiveScreenActionType.WAIT)) {
                _state.value = _state.value.copy(
                    phase = LiveSessionPhase.STREAMING_ACTIVE,
                    currentActionLabel = "Visual guide ready"
                )
                appendTimeline("Guided", analysis.spokenReply.take(72), "DONE")
                return@launch
            }
            if (action.type == LiveScreenActionType.STOP) {
                stopAllNow(stopScreenCaptureToo = false)
                return@launch
            }

            val labelHitsPassword = elements.any {
                it.isPasswordField &&
                    action.targetLabel.isNotBlank() &&
                    it.label.equals(action.targetLabel, ignoreCase = true)
            }
            val coordHitsPassword = action.targetX != null && action.targetY != null &&
                KhizrSafetyGuard.isTapInsideProtectedNode(action.targetX, action.targetY, elements)
            val safety = KhizrSafetyGuard.evaluate(
                action = action,
                activePackage = activePkg,
                screenSummary = analysis.screenSummary,
                targetIsPasswordField = labelHitsPassword || coordHitsPassword,
                screenHasPasswordField = screenHasPassword
            )

            when (safety.risk) {
                LiveSafetyRisk.BLOCKED_RESTRICTED -> {
                    _state.value = _state.value.copy(
                        phase = LiveSessionPhase.STREAMING_ACTIVE,
                        currentActionLabel = safety.reason,
                        lastError = safety.reason,
                        cursor = cursorState.copy(visible = false)
                    )
                    appendTimeline("Blocked", safety.reason, "BLOCKED")
                    syncFloatingOverlay()
                }
                LiveSafetyRisk.NEEDS_CONFIRMATION -> {
                    val pendingCursor = cursorState.copy(isPendingConfirmation = true, statusLabel = "Confirm required")
                    _state.value = _state.value.copy(
                        phase = LiveSessionPhase.AWAITING_CONFIRMATION,
                        pendingConfirmationAction = action.copy(safetyRisk = LiveSafetyRisk.NEEDS_CONFIRMATION, safetyReason = safety.reason),
                        cursor = pendingCursor,
                        currentActionLabel = "Awaiting confirmation: ${action.stepDescription.ifBlank { action.targetLabel }}"
                    )
                    appendTimeline("Confirm Required", safety.reason, "WAITING")
                    syncFloatingOverlay()
                }
                LiveSafetyRisk.SAFE -> {
                    executeConfirmedAction(action)
                }
            }
        }
    }

    fun resolvePendingConfirmation(approved: Boolean) {
        val pending = _state.value.pendingConfirmationAction ?: return
        _state.value = _state.value.copy(pendingConfirmationAction = null)
        if (!approved) {
            _state.value = _state.value.copy(
                phase = LiveSessionPhase.STREAMING_ACTIVE,
                cursor = _state.value.cursor.copy(visible = false),
                currentActionLabel = "Action cancelled by user."
            )
            appendTimeline("Cancelled", pending.stepDescription.ifBlank { pending.targetLabel }, "CANCELLED")
            syncFloatingOverlay()
            return
        }
        scope.launch { executeConfirmedAction(pending) }
    }

    private suspend fun executeConfirmedAction(action: PlannedScreenAction) {
        _state.value = _state.value.copy(
            phase = LiveSessionPhase.EXECUTING_ACTION,
            currentActionLabel = "Executing: ${action.stepDescription.ifBlank { action.type.name }}"
        )
        val actStart = System.currentTimeMillis()
        val result = withContext(Dispatchers.Default) {
            if (action.type == LiveScreenActionType.OPEN_APP && action.appName.isNotBlank()) {
                val ok = onOpenAppByName(action.appName)
                ScreenActionExecutionResult(
                    dispatched = ok,
                    verifiedChanged = ok,
                    message = if (ok) "Launched ${action.appName}." else "Could not find installed app \"${action.appName}\"."
                )
            } else {
                val dm = context.resources.displayMetrics
                KhizrAccessibilityStore.executeAction(
                    action = action,
                    screenWidthPx = dm.widthPixels.coerceAtLeast(1080),
                    screenHeightPx = dm.heightPixels.coerceAtLeast(1920)
                )
            }
        }
        val actMs = System.currentTimeMillis() - actStart

        if (result.dispatched) {
            appendBoundedRecentAction(
                recentCompletedActions,
                action.stepDescription.ifBlank { action.targetLabel.ifBlank { action.type.name } }
            )
        }
        _state.value = _state.value.copy(
            phase = if (KhizrScreenCaptureManager.state.value.isSessionActive) LiveSessionPhase.STREAMING_ACTIVE else LiveSessionPhase.IDLE,
            currentActionLabel = result.message,
            latency = _state.value.latency.copy(actionExecutionMs = actMs),
            cursor = _state.value.cursor.copy(statusLabel = if (result.verifiedChanged) "Verified" else "Unverified")
        )
        appendTimeline(
            title = if (result.verifiedChanged) "Action Verified" else if (result.dispatched) "Action Dispatched" else "Action Blocked",
            detail = result.message,
            status = if (result.verifiedChanged) "DONE" else if (result.dispatched) "WAITING" else "FAILED"
        )
        syncFloatingOverlay()
    }

    private fun startObservationLoop() {
        streamingLoopJob?.cancel()
        streamingLoopJob = scope.launch {
            while (KhizrScreenCaptureManager.state.value.isSessionActive) {
                val maxMs = _state.value.entitlementLimits.screenStreamMaxMinutesPerSession.coerceAtLeast(1) * 60_000L
                if (KhizrLiveScreenStreamEngine.isSessionTimedOut(maxDurationMs = maxMs)) {
                    stopAllNow(stopScreenCaptureToo = true)
                    _state.value = _state.value.copy(
                        lastProactiveHint = "Live screen session reached the safety timeout limit and stopped automatically."
                    )
                    break
                }
                val isProtectedNow = KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = KhizrAccessibilityStore.activePackage.value,
                    hasVisiblePasswordField = KhizrAccessibilityStore.visibleElements.value.any { it.isPasswordField }
                )
                if (isProtectedNow) {
                    _latestFramePreview.value = null
                    KhizrFloatingOverlayController.hide()
                } else if (!_state.value.isScreenStreamPaused &&
                    _state.value.phase == LiveSessionPhase.STREAMING_ACTIVE
                ) {
                    val bmp = KhizrScreenCaptureManager.captureSingleFrame().getOrNull()
                    if (bmp != null) {
                        val pkg = KhizrAccessibilityStore.activePackage.value
                        val eval = KhizrLiveScreenStreamEngine.evaluateFrame(
                            bitmap = bmp,
                            activePackage = pkg,
                            quality = _state.value.quality,
                            forceSend = false
                        )
                        if (eval.changedFromPrevious) {
                            _latestFramePreview.value = bmp.copy(bmp.config ?: Bitmap.Config.ARGB_8888, false)
                            if (eval.packageChanged) {
                                val appLabel = pkg.substringAfterLast('.')
                                _state.value = _state.value.copy(
                                    activePackageName = pkg,
                                    activeAppName = appLabel,
                                    lastProactiveHint = "Switched to $appLabel."
                                )
                            }
                        }
                        runCatching { if (!bmp.isRecycled) bmp.recycle() }
                        _state.value = _state.value.copy(streamStats = KhizrLiveScreenStreamEngine.stats.value)
                    }
                }
                delay(_state.value.quality.targetIntervalMs)
            }
        }
    }

    private fun syncFloatingOverlay() {
        KhizrFloatingOverlayController.showOrUpdate(
            context = context,
            annotations = _state.value.annotations,
            cursor = _state.value.cursor,
            visible = _state.value.isOverlayVisible
        )
    }

    private fun buildCursorFromAction(action: PlannedScreenAction?, isPending: Boolean): LiveCursorState {
        if (action == null || action.targetX == null || action.targetY == null) return LiveCursorState()
        return LiveCursorState(
            visible = true,
            normX = action.targetX,
            normY = action.targetY,
            targetLabel = action.targetLabel,
            statusLabel = if (isPending) "Confirm" else "Target",
            isPendingConfirmation = isPending
        )
    }

    private fun appendTimeline(title: String, detail: String, status: String) {
        val next = listOf(
            LiveTaskTimelineStep(
                id = stepIdCounter++,
                title = title,
                detail = detail,
                status = status
            )
        ) + _state.value.timeline
        _state.value = _state.value.copy(timeline = next.take(18))
    }

    fun dispose() {
        stopAllNow(stopScreenCaptureToo = false)
        interruptionCollectorJob?.cancel()
    }

    enum class VoiceControlIntent {
        NONE, STOP, MANUAL_CONTROL, PAUSE, RESUME
    }

    companion object {
        fun matchVoiceControlCommand(raw: String): VoiceControlIntent {
            val lower = raw.trim().lowercase()
            return when {
                lower == "stop" ||
                    lower.contains("stop now") ||
                    lower.contains("ab ruk jao") ||
                    lower.contains("yeh task stop") ||
                    lower.contains("stop session") ||
                    lower.contains("band karo") -> VoiceControlIntent.STOP
                lower.contains("manual control") ||
                    lower.contains("take control") ||
                    lower.contains("mujhe control do") -> VoiceControlIntent.MANUAL_CONTROL
                lower == "pause" ||
                    lower.contains("pause session") ||
                    lower.contains("thori der ruk") -> VoiceControlIntent.PAUSE
                lower == "resume" ||
                    lower.contains("wapis shuru") ||
                    lower.contains("resume session") -> VoiceControlIntent.RESUME
                else -> VoiceControlIntent.NONE
            }
        }

        fun shouldDelegateToTaskEngine(raw: String): Boolean {
            val lower = raw.trim().lowercase()
            // Questions directly about visible screen stay on the multimodal live vision pipeline
            if (lower.contains("is screen") || lower.contains("this screen") ||
                lower.contains("screen par") || lower.contains("on screen") ||
                lower.contains("explain screen") || lower.contains("read screen") ||
                lower.contains("what is written") || lower.contains("kya likha") ||
                lower.contains("اسکرین") || lower.contains("کیا لکھا") ||
                lower.contains("کیا دکھ رہا")
            ) {
                return false
            }
            val keywords = listOf(
                "whatsapp kholo", "open whatsapp", "chat find", "ka chat",
                "reply draft", "latest accessible", "youtube kholo", "open youtube",
                "camera kholo", "settings kholo", "phone app", "aur search karo",
                "and search", "call karo", "alarm", "timer"
            )
            return keywords.any { lower.contains(it) }
        }

        internal const val MAX_RECENT_COMPLETED_ACTIONS = 30

        internal fun appendBoundedRecentAction(
            target: MutableList<String>,
            entry: String,
            maxSize: Int = MAX_RECENT_COMPLETED_ACTIONS
        ) {
            val clean = entry.trim()
            if (clean.isEmpty()) return
            target.add(clean)
            while (target.size > maxSize.coerceAtLeast(1)) {
                target.removeAt(0)
            }
        }
    }
}
