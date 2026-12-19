package com.example.live

import android.graphics.RectF

enum class LiveSessionPhase {
    IDLE,
    REQUESTING_PERMISSION,
    STREAMING_ACTIVE,
    PAUSED,
    MANUAL_CONTROL,
    THINKING,
    AWAITING_CONFIRMATION,
    EXECUTING_ACTION,
    ERROR
}

enum class LiveInputMode {
    VOICE,
    TEXT
}

enum class LiveFrameQuality(
    val displayName: String,
    val maxDimensionPx: Int,
    val jpegQuality: Int,
    val targetIntervalMs: Long
) {
    ECO("Eco (Low Data)", 640, 58, 2500L),
    BALANCED("Balanced", 896, 70, 1500L),
    SHARP("Sharp (Wi-Fi)", 1080, 80, 1000L)
}

enum class VisualAnnotationType {
    POINTER,
    CIRCLE,
    ARROW,
    STEP_BADGE,
    ERROR_HIGHLIGHT,
    TEXT_LABEL
}

data class NormalizedBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = ((left + right) / 2f).coerceIn(0f, 1f)
    val centerY: Float get() = ((top + bottom) / 2f).coerceIn(0f, 1f)
    val width: Float get() = (right - left).coerceIn(0f, 1f)
    val height: Float get() = (bottom - top).coerceIn(0f, 1f)

    fun isValid(): Boolean =
        left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f &&
            right > left && bottom > top

    fun toRectF(canvasWidth: Float, canvasHeight: Float): RectF = RectF(
        left * canvasWidth,
        top * canvasHeight,
        right * canvasWidth,
        bottom * canvasHeight
    )
}

data class VisualAnnotation(
    val id: String,
    val type: VisualAnnotationType,
    val label: String,
    val bounds: NormalizedBounds,
    val targetX: Float = bounds.centerX,
    val targetY: Float = bounds.centerY,
    val stepNumber: Int? = null
)

data class LiveUiElement(
    val id: String,
    val role: String,
    val label: String,
    val bounds: NormalizedBounds,
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val isPasswordField: Boolean = false
)

enum class LiveScreenActionType {
    TAP,
    TYPE_TEXT,
    SCROLL_DOWN,
    SCROLL_UP,
    NAVIGATE_BACK,
    OPEN_APP,
    WAIT,
    GUIDE_ONLY,
    STOP
}

enum class LiveSafetyRisk {
    SAFE,
    NEEDS_CONFIRMATION,
    BLOCKED_RESTRICTED
}

data class PlannedScreenAction(
    val type: LiveScreenActionType,
    val targetLabel: String = "",
    val targetX: Float? = null,
    val targetY: Float? = null,
    val textInput: String = "",
    val appName: String = "",
    val safetyRisk: LiveSafetyRisk = LiveSafetyRisk.SAFE,
    val safetyReason: String = "",
    val stepDescription: String = ""
)

data class LiveScreenAnalysisResult(
    val screenSummary: String,
    val spokenReply: String,
    val activeAppName: String = "",
    val isLoading: Boolean = false,
    val isErrorVisible: Boolean = false,
    val screenChangedFromPrevious: Boolean = true,
    val elements: List<LiveUiElement> = emptyList(),
    val annotations: List<VisualAnnotation> = emptyList(),
    val plannedAction: PlannedScreenAction? = null,
    val rawTimestampMillis: Long = System.currentTimeMillis()
)

data class LiveTaskTimelineStep(
    val id: Long,
    val title: String,
    val detail: String,
    val status: String, // "DONE", "ACTIVE", "WAITING", "BLOCKED", "CANCELLED", "FAILED"
    val timestampMillis: Long = System.currentTimeMillis()
)

data class LiveCursorState(
    val visible: Boolean = false,
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val targetLabel: String = "",
    val statusLabel: String = "",
    val isPendingConfirmation: Boolean = false
)

data class LiveLatencyMetrics(
    val voiceRecognitionMs: Long? = null,
    val frameCaptureMs: Long? = null,
    val aiInferenceMs: Long? = null,
    val actionExecutionMs: Long? = null,
    val ttsStartMs: Long? = null
)

data class LiveStreamStats(
    val framesSampled: Int = 0,
    val framesChanged: Int = 0,
    val framesDroppedSame: Int = 0,
    val lastFrameBytes: Int = 0,
    val lastFrameDeltaRatio: Float = 0f,
    val lastActivePackage: String = "",
    val lastUpdatedMillis: Long = 0L,
    val sessionStartedMillis: Long? = null
)

data class LiveInteractionEntitlementLimits(
    val liveModeAllowed: Boolean = true,
    val screenStreamMaxMinutesPerSession: Int = 10,
    val configuredByServer: Boolean = false
)

data class LiveInteractionUiState(
    val phase: LiveSessionPhase = LiveSessionPhase.IDLE,
    val inputMode: LiveInputMode = LiveInputMode.VOICE,
    val quality: LiveFrameQuality = LiveFrameQuality.BALANCED,
    val isScreenStreamActive: Boolean = false,
    val isScreenStreamPaused: Boolean = false,
    val isVoiceSessionActive: Boolean = false,
    val isMuted: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isFloatingOverlayPermissionGranted: Boolean = false,
    val isOverlayVisible: Boolean = true,
    val activeAppName: String = "",
    val activePackageName: String = "",
    val currentScreenSummary: String = "Live screen sharing is off. Tap Start Live Session to let KHIZR see your screen.",
    val currentTaskTitle: String = "",
    val currentActionLabel: String = "",
    val completedSteps: Int = 0,
    val totalSteps: Int = 0,
    val isScreenLoading: Boolean = false,
    val isScreenErrorVisible: Boolean = false,
    val lastProactiveHint: String? = null,
    val lastUserInstruction: String = "",
    val lastAssistantReply: String = "",
    val annotations: List<VisualAnnotation> = emptyList(),
    val visibleElements: List<LiveUiElement> = emptyList(),
    val cursor: LiveCursorState = LiveCursorState(),
    val pendingConfirmationAction: PlannedScreenAction? = null,
    val timeline: List<LiveTaskTimelineStep> = emptyList(),
    val streamStats: LiveStreamStats = LiveStreamStats(),
    val latency: LiveLatencyMetrics = LiveLatencyMetrics(),
    val entitlementLimits: LiveInteractionEntitlementLimits = LiveInteractionEntitlementLimits(),
    val lastError: String? = null,
    val architectureNote: String = "Synchronized Multimodal Pipeline: live frame diffing + voice/text turns + verified Accessibility/Intent actions (not full-duplex WebRTC audio/video)."
)
