package com.example.live

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import com.example.ui.theme.KhizrThemeSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot

/**
 * The 8 genuine, event-driven KHIZR AI Presence indicator states.
 * Animations and badges reflect ONLY real microphone, AI, screen-capture, TaskEngine, TTS, pause, or error state.
 */
enum class KhizrIndicatorState(
    val shortLabel: String,
    val accessibleDescription: String
) {
    IDLE_READY("Ready", "KHIZR is ready. Microphone is not active."),
    LISTENING("Listening", "Microphone is actively listening for your voice."),
    THINKING("Thinking", "KHIZR is processing your request."),
    ANALYZING_SCREEN("Analyzing", "Analyzing your authorized live screen."),
    PERFORMING_ACTION("Working", "Executing a supported Android action."),
    SPEAKING("Speaking", "Playing KHIZR voice response."),
    PAUSED("Paused", "Paused. Microphone and screen processing are suspended."),
    ERROR("Error", "An error occurred. Retry or stop the session.")
}

/**
 * Android-Color-int palette synced from the active [KhizrThemeSpec] across all 9 KHIZR themes.
 */
data class KhizrPresencePalette(
    val themeName: String = "Classic Blue",
    val isLight: Boolean = false,
    val backgroundArgb: Int = 0xFF0A1426.toInt(),
    val elevatedArgb: Int = 0xFF10203C.toInt(),
    val primaryAccentArgb: Int = 0xFF00E5FF.toInt(),
    val secondaryAccentArgb: Int = 0xFFFFD166.toInt(),
    val textPrimaryArgb: Int = 0xFFF4F8FF.toInt(),
    val textSecondaryArgb: Int = 0xFFB0C4DE.toInt(),
    val borderArgb: Int = 0xFF28C8F5.toInt(),
    val successArgb: Int = 0xFF25E2A4.toInt(),
    val warningArgb: Int = 0xFFFFC857.toInt(),
    val errorArgb: Int = 0xFFFF4D5E.toInt()
) {
    companion object {
        fun fromThemeSpec(spec: KhizrThemeSpec): KhizrPresencePalette = KhizrPresencePalette(
            themeName = spec.displayName,
            isLight = spec.isLight,
            backgroundArgb = spec.surfacePrimary.toArgb(),
            elevatedArgb = spec.surfaceElevated.toArgb(),
            primaryAccentArgb = spec.primaryAccent.toArgb(),
            secondaryAccentArgb = spec.secondaryAccent.toArgb(),
            textPrimaryArgb = spec.textPrimary.toArgb(),
            textSecondaryArgb = spec.textSecondary.toArgb(),
            borderArgb = spec.borderBright.toArgb(),
            successArgb = spec.successColor.toArgb(),
            warningArgb = spec.warningColor.toArgb(),
            errorArgb = spec.errorColor.toArgb()
        )
    }
}

/**
 * Single reliable source of truth synchronizing Live Interaction, Microphone, Screen Capture,
 * TaskEngine, TTS, Floating Presence Logo, and Live Control Panel.
 */
data class KhizrPresenceSnapshot(
    val indicatorState: KhizrIndicatorState = KhizrIndicatorState.IDLE_READY,
    val isSessionActive: Boolean = false,
    val interactionModeLabel: String = "Standby",
    val isMicActive: Boolean = false,
    val rmsLevel: Float = 0f,
    val isMuted: Boolean = false,
    val isScreenSharingActive: Boolean = false,
    val isScreenAnalyzing: Boolean = false,
    val isVoiceSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val isManualControl: Boolean = false,
    val currentTaskTitle: String = "",
    val currentActionLabel: String = "",
    val completedSteps: Int = 0,
    val totalSteps: Int = 0,
    val statusDetail: String = "Ready",
    val errorMessage: String? = null,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityEnabled: Boolean = false,
    val hasMicPermission: Boolean = false,
    val isPanelExpanded: Boolean = false,
    val isPanelExpandedLarge: Boolean = false,
    val isOverlayHiddenByUser: Boolean = false,
    val lastUtterancePreview: String = "",
    val replyPreview: String = "",
    val palette: KhizrPresencePalette = KhizrPresencePalette()
) {
    val taskProgressPercent: Int?
        get() = if (totalSteps > 0) ((completedSteps.coerceIn(0, totalSteps) * 100) / totalSteps) else null

    val stepProgressLabel: String?
        get() = taskProgressPercent?.let { pct ->
            "Step ${completedSteps.coerceIn(0, totalSteps)}/$totalSteps • $pct%"
        }
}

/**
 * Action callbacks invoked identically by both the system Floating Control Panel and the in-app fallback panel.
 */
data class KhizrPresenceActions(
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onStopSession: () -> Unit = {},
    val onManualControl: () -> Unit = {},
    val onToggleMute: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenApp: () -> Unit = {},
    val onVoiceTalk: () -> Unit = {},
    val onInterruptVoice: () -> Unit = {}
)

/**
 * Persistent storage for the user's movable floating logo coordinates (safely clamped to display bounds).
 */
object KhizrFloatingPositionStore {
    private const val PREFS_NAME = "khizr_floating_presence_prefs"
    private const val KEY_POS_X = "floating_pos_x"
    private const val KEY_POS_Y = "floating_pos_y"
    private const val KEY_HAS_POS = "floating_has_pos"
    private const val KEY_PANEL_X = "floating_panel_x"
    private const val KEY_PANEL_Y = "floating_panel_y"
    private const val KEY_HAS_PANEL_POS = "floating_has_panel_pos"

    fun clamp(
        x: Int,
        y: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        viewWidthPx: Int,
        viewHeightPx: Int,
        topMarginPx: Int = 48
    ): Pair<Int, Int> {
        val maxX = (screenWidthPx - viewWidthPx).coerceAtLeast(0)
        val maxY = (screenHeightPx - viewHeightPx).coerceAtLeast(topMarginPx)
        return x.coerceIn(0, maxX) to y.coerceIn(topMarginPx.coerceAtMost(maxY), maxY)
    }

    /**
     * Snaps a dragged floating icon cleanly to the nearer left or right screen edge.
     */
    fun snapToEdge(
        x: Int,
        screenWidthPx: Int,
        viewWidthPx: Int,
        edgeMarginPx: Int = 12
    ): Int {
        val maxX = (screenWidthPx - viewWidthPx).coerceAtLeast(0)
        val leftX = edgeMarginPx.coerceIn(0, maxX)
        val rightX = (maxX - edgeMarginPx).coerceIn(0, maxX)
        val center = x + (viewWidthPx / 2)
        return if (center <= screenWidthPx / 2) leftX else rightX
    }

    fun save(context: Context, x: Int, y: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_POS_X, x)
            .putInt(KEY_POS_Y, y)
            .putBoolean(KEY_HAS_POS, true)
            .apply()
    }

    fun load(
        context: Context,
        screenWidthPx: Int,
        screenHeightPx: Int,
        viewWidthPx: Int,
        viewHeightPx: Int
    ): Pair<Int, Int> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.getBoolean(KEY_HAS_POS, false)) {
            val rawX = prefs.getInt(KEY_POS_X, screenWidthPx - viewWidthPx - 24)
            val rawY = prefs.getInt(KEY_POS_Y, screenHeightPx / 3)
            clamp(rawX, rawY, screenWidthPx, screenHeightPx, viewWidthPx, viewHeightPx)
        } else {
            clamp(
                x = screenWidthPx - viewWidthPx - 24,
                y = (screenHeightPx * 0.34f).toInt(),
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                viewWidthPx = viewWidthPx,
                viewHeightPx = viewHeightPx
            )
        }
    }

    fun savePanel(context: Context, x: Int, y: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_PANEL_X, x)
            .putInt(KEY_PANEL_Y, y)
            .putBoolean(KEY_HAS_PANEL_POS, true)
            .apply()
    }

    fun loadPanel(
        context: Context,
        screenWidthPx: Int,
        screenHeightPx: Int,
        panelWidthPx: Int,
        panelHeightPx: Int,
        topMarginPx: Int = 48
    ): Pair<Int, Int>? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_HAS_PANEL_POS, false)) return null
        val rawX = prefs.getInt(KEY_PANEL_X, (screenWidthPx - panelWidthPx) / 2)
        val rawY = prefs.getInt(KEY_PANEL_Y, screenHeightPx / 4)
        return clamp(rawX, rawY, screenWidthPx, screenHeightPx, panelWidthPx, panelHeightPx, topMarginPx)
    }

    fun clearPanel(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PANEL_X)
            .remove(KEY_PANEL_Y)
            .remove(KEY_HAS_PANEL_POS)
            .apply()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }
}

/**
 * Pure-Kotlin gesture arbiter preventing conflicts between tap, double-tap, long-press, and drag.
 */
enum class FloatingGestureOutcome {
    NONE,
    TAP_TOGGLE_PANEL,
    DOUBLE_TAP_TOGGLE_VISIBILITY,
    LONG_PRESS_DRAG_ARMED,
    DRAG_MOVED
}

class KhizrFloatingGestureTracker(
    private val touchSlopPx: Float = 20f,
    private val doubleTapWindowMs: Long = 320L,
    private val longPressThresholdMs: Long = 450L
) {
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var lastTapUpTimeMs = -10_000L
    private var isDragging = false
    private var isLongPressArmed = false

    fun onDown(x: Float, y: Float, nowMs: Long) {
        downX = x
        downY = y
        downTimeMs = nowMs
        isDragging = false
        isLongPressArmed = false
    }

    fun onMove(x: Float, y: Float, nowMs: Long): FloatingGestureOutcome {
        val dist = hypot(x - downX, y - downY)
        if (!isLongPressArmed && !isDragging && (nowMs - downTimeMs) >= longPressThresholdMs && dist < touchSlopPx) {
            isLongPressArmed = true
            return FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED
        }
        if (dist >= touchSlopPx || isLongPressArmed) {
            isDragging = true
            return FloatingGestureOutcome.DRAG_MOVED
        }
        return FloatingGestureOutcome.NONE
    }

    fun onUp(nowMs: Long): FloatingGestureOutcome {
        if (isDragging) {
            isDragging = false
            isLongPressArmed = false
            return FloatingGestureOutcome.NONE
        }
        if (isLongPressArmed || (nowMs - downTimeMs) >= longPressThresholdMs) {
            isLongPressArmed = false
            return FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED
        }
        val isDoubleTap = (nowMs - lastTapUpTimeMs) in 1..doubleTapWindowMs
        return if (isDoubleTap) {
            lastTapUpTimeMs = -10_000L
            FloatingGestureOutcome.DOUBLE_TAP_TOGGLE_VISIBILITY
        } else {
            lastTapUpTimeMs = nowMs
            FloatingGestureOutcome.TAP_TOGGLE_PANEL
        }
    }
}

/**
 * Single centralized InteractionStateManager synchronizing floating presence, live session,
 * microphone, screen capture, AI reasoning, TaskEngine, and TTS.
 */
object KhizrPresenceStateManager {

    private val _snapshot = MutableStateFlow(KhizrPresenceSnapshot())
    val snapshot: StateFlow<KhizrPresenceSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var actions: KhizrPresenceActions = KhizrPresenceActions()

    fun bindActions(next: KhizrPresenceActions) {
        actions = next
    }

    fun clearActions() {
        actions = KhizrPresenceActions()
    }

    /**
     * Pure deterministic priority resolution ensuring indicators NEVER lie about active hardware.
     */
    fun resolveIndicatorState(
        isPaused: Boolean,
        isManualControl: Boolean,
        hasError: Boolean,
        isScreenAnalyzing: Boolean,
        isPerformingAction: Boolean,
        isListening: Boolean,
        isMuted: Boolean,
        isSpeaking: Boolean,
        isThinking: Boolean
    ): KhizrIndicatorState = when {
        isPaused || isManualControl -> KhizrIndicatorState.PAUSED
        hasError -> KhizrIndicatorState.ERROR
        isScreenAnalyzing -> KhizrIndicatorState.ANALYZING_SCREEN
        isPerformingAction -> KhizrIndicatorState.PERFORMING_ACTION
        isListening && !isMuted -> KhizrIndicatorState.LISTENING
        isSpeaking -> KhizrIndicatorState.SPEAKING
        isThinking -> KhizrIndicatorState.THINKING
        else -> KhizrIndicatorState.IDLE_READY
    }

    fun publish(
        liveState: LiveInteractionUiState,
        isMicListening: Boolean,
        rmsLevel: Float,
        isTranscribing: Boolean,
        isGenerating: Boolean,
        isSpeaking: Boolean,
        isPreparingSpeech: Boolean,
        isScreenCaptureActive: Boolean,
        isCapturingFrame: Boolean,
        isAutomationRunning: Boolean,
        automationGoal: String,
        automationStatusNote: String,
        automationCompletedSteps: Int,
        automationTotalSteps: Int,
        activeControlTask: String?,
        hasMicPermission: Boolean,
        assistantError: String?,
        palette: KhizrPresencePalette,
        lastUtterancePreview: String = "",
        replyPreview: String = ""
    ) {
        val paused = liveState.phase == LiveSessionPhase.PAUSED || liveState.isScreenStreamPaused
        val manual = liveState.phase == LiveSessionPhase.MANUAL_CONTROL
        val combinedError = liveState.lastError?.takeIf { it.isNotBlank() }
            ?: if (liveState.phase == LiveSessionPhase.ERROR) assistantError?.takeIf { it.isNotBlank() } else null
        val analyzingScreen = !paused && !manual && (
            isCapturingFrame ||
                (liveState.phase == LiveSessionPhase.THINKING && isScreenCaptureActive)
            )
        val performingAction = !paused && !manual && (
            isAutomationRunning ||
                liveState.phase == LiveSessionPhase.EXECUTING_ACTION ||
                !activeControlTask.isNullOrBlank()
            )
        val thinking = !paused && !manual && (
            isTranscribing ||
                isGenerating ||
                liveState.phase == LiveSessionPhase.THINKING ||
                liveState.phase == LiveSessionPhase.AWAITING_CONFIRMATION
            )
        val speaking = !paused && !liveState.isMuted && (isSpeaking || isPreparingSpeech)
        val listening = !paused && !manual && !liveState.isMuted && isMicListening

        val resolved = resolveIndicatorState(
            isPaused = paused,
            isManualControl = manual,
            hasError = combinedError != null,
            isScreenAnalyzing = analyzingScreen,
            isPerformingAction = performingAction,
            isListening = listening,
            isMuted = liveState.isMuted,
            isSpeaking = speaking,
            isThinking = thinking
        )

        val liveActive = liveState.phase != LiveSessionPhase.IDLE
        val anySessionActive = liveActive || isScreenCaptureActive || isAutomationRunning || isMicListening || speaking

        val modeLabel = when {
            manual -> "Manual Control"
            paused -> "Paused"
            isScreenCaptureActive && (liveState.isVoiceSessionActive || listening) -> "Voice + Screen"
            isScreenCaptureActive -> "Live Screen"
            liveState.isVoiceSessionActive || listening -> "Live Voice"
            isAutomationRunning -> "Task Running"
            else -> "Standby"
        }

        val effectiveTotal = if (automationTotalSteps > 0) automationTotalSteps else liveState.totalSteps
        val effectiveDone = if (automationTotalSteps > 0) automationCompletedSteps else liveState.completedSteps

        val currentTask = when {
            automationGoal.isNotBlank() -> automationGoal
            liveState.currentTaskTitle.isNotBlank() -> liveState.currentTaskTitle
            !activeControlTask.isNullOrBlank() -> activeControlTask
            else -> ""
        }

        val currentAction = when {
            manual -> "Manual control active"
            paused -> "Suspended — tap Resume"
            combinedError != null -> combinedError
            automationStatusNote.isNotBlank() && isAutomationRunning -> automationStatusNote
            liveState.currentActionLabel.isNotBlank() -> liveState.currentActionLabel
            !activeControlTask.isNullOrBlank() -> activeControlTask
            else -> resolved.accessibleDescription
        }

        val prev = _snapshot.value
        val keepExpanded = prev.isPanelExpanded && (anySessionActive || resolved == KhizrIndicatorState.ERROR)
        _snapshot.value = KhizrPresenceSnapshot(
            indicatorState = resolved,
            isSessionActive = anySessionActive,
            interactionModeLabel = modeLabel,
            isMicActive = listening,
            rmsLevel = if (listening) rmsLevel.coerceIn(0f, 1f) else 0f,
            isMuted = liveState.isMuted,
            isScreenSharingActive = isScreenCaptureActive,
            isScreenAnalyzing = analyzingScreen,
            isVoiceSpeaking = speaking,
            isPaused = paused,
            isManualControl = manual,
            currentTaskTitle = currentTask,
            currentActionLabel = currentAction,
            completedSteps = effectiveDone,
            totalSteps = effectiveTotal,
            statusDetail = resolved.shortLabel,
            errorMessage = combinedError,
            hasOverlayPermission = liveState.isFloatingOverlayPermissionGranted,
            hasAccessibilityEnabled = liveState.isAccessibilityEnabled,
            hasMicPermission = hasMicPermission,
            isPanelExpanded = keepExpanded,
            isPanelExpandedLarge = prev.isPanelExpandedLarge && keepExpanded,
            isOverlayHiddenByUser = prev.isOverlayHiddenByUser,
            lastUtterancePreview = lastUtterancePreview.trim(),
            replyPreview = replyPreview.trim(),
            palette = palette
        )
    }

    fun setPanelExpanded(expanded: Boolean) {
        _snapshot.value = _snapshot.value.copy(
            isPanelExpanded = expanded,
            isPanelExpandedLarge = if (!expanded) false else _snapshot.value.isPanelExpandedLarge
        )
    }

    fun togglePanelExpanded() {
        val next = !_snapshot.value.isPanelExpanded
        _snapshot.value = _snapshot.value.copy(
            isPanelExpanded = next,
            isPanelExpandedLarge = if (!next) false else _snapshot.value.isPanelExpandedLarge
        )
    }

    fun togglePanelExpandedSize() {
        val curr = _snapshot.value
        _snapshot.value = curr.copy(
            isPanelExpanded = true,
            isPanelExpandedLarge = !curr.isPanelExpandedLarge
        )
    }

    fun minimizeToOrb() {
        _snapshot.value = _snapshot.value.copy(
            isPanelExpanded = false,
            isPanelExpandedLarge = false
        )
    }

    fun setOverlayHiddenByUser(hidden: Boolean) {
        _snapshot.value = _snapshot.value.copy(
            isOverlayHiddenByUser = hidden,
            isPanelExpanded = if (hidden) false else _snapshot.value.isPanelExpanded,
            isPanelExpandedLarge = if (hidden) false else _snapshot.value.isPanelExpandedLarge
        )
    }

    fun dispatchPause() = actions.onPause()
    fun dispatchResume() = actions.onResume()
    fun dispatchPauseOrResume() {
        if (_snapshot.value.isPaused || _snapshot.value.isManualControl) {
            actions.onResume()
        } else {
            actions.onPause()
        }
    }
    fun dispatchStopSession() {
        _snapshot.value = _snapshot.value.copy(isPanelExpanded = false, isPanelExpandedLarge = false)
        actions.onStopSession()
    }
    fun dispatchManualControl() = actions.onManualControl()
    fun dispatchToggleMute() = actions.onToggleMute()
    fun dispatchRetry() = actions.onRetry()
    fun dispatchVoiceTalk() = actions.onVoiceTalk()
    fun dispatchInterruptVoice() = actions.onInterruptVoice()
    fun dispatchOpenApp() {
        _snapshot.value = _snapshot.value.copy(isPanelExpanded = false, isPanelExpandedLarge = false)
        actions.onOpenApp()
    }

    fun resetForTest() {
        clearActions()
        _snapshot.value = KhizrPresenceSnapshot()
    }
}
