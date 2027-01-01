package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.live.FloatingGestureOutcome
import com.example.live.KhizrFloatingGestureTracker
import com.example.live.KhizrFloatingPositionStore
import com.example.live.KhizrIndicatorState
import com.example.live.KhizrLiveInteractionCoordinator
import com.example.live.KhizrPresenceActions
import com.example.live.KhizrPresencePalette
import com.example.live.KhizrPresenceStateManager
import com.example.live.LiveInteractionUiState
import com.example.live.LiveSessionPhase
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.ui.theme.KhizrThemeCatalog
import com.example.ui.theme.KhizrThemeCustomization
import com.example.ui.theme.KhizrThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrFloatingPresenceTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        KhizrPresenceStateManager.resetForTest()
        KhizrFloatingPositionStore.clear(context)
    }

    @Test
    fun `all 8 genuine indicator states exist and resolve deterministically`() {
        assertEquals(8, KhizrIndicatorState.entries.size)

        // 1. IDLE_READY
        assertEquals(
            KhizrIndicatorState.IDLE_READY,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = false, isMuted = false, isSpeaking = false, isThinking = false
            )
        )
        // 2. LISTENING
        assertEquals(
            KhizrIndicatorState.LISTENING,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = true, isMuted = false, isSpeaking = false, isThinking = false
            )
        )
        // Muted mic MUST NOT show LISTENING
        assertEquals(
            KhizrIndicatorState.IDLE_READY,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = true, isMuted = true, isSpeaking = false, isThinking = false
            )
        )
        // 3. THINKING
        assertEquals(
            KhizrIndicatorState.THINKING,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = false, isMuted = false, isSpeaking = false, isThinking = true
            )
        )
        // 4. ANALYZING_SCREEN
        assertEquals(
            KhizrIndicatorState.ANALYZING_SCREEN,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = true, isPerformingAction = false,
                isListening = false, isMuted = false, isSpeaking = false, isThinking = true
            )
        )
        // 5. PERFORMING_ACTION
        assertEquals(
            KhizrIndicatorState.PERFORMING_ACTION,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = true,
                isListening = false, isMuted = false, isSpeaking = false, isThinking = false
            )
        )
        // 6. SPEAKING
        assertEquals(
            KhizrIndicatorState.SPEAKING,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = false,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = false, isMuted = false, isSpeaking = true, isThinking = false
            )
        )
        // 7. PAUSED overrides active hardware flags
        assertEquals(
            KhizrIndicatorState.PAUSED,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = true, isManualControl = false, hasError = false,
                isScreenAnalyzing = true, isPerformingAction = true,
                isListening = true, isMuted = false, isSpeaking = true, isThinking = true
            )
        )
        // Manual control also maps to PAUSED
        assertEquals(
            KhizrIndicatorState.PAUSED,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = true, hasError = true,
                isScreenAnalyzing = true, isPerformingAction = true,
                isListening = true, isMuted = false, isSpeaking = true, isThinking = true
            )
        )
        // 8. ERROR
        assertEquals(
            KhizrIndicatorState.ERROR,
            KhizrPresenceStateManager.resolveIndicatorState(
                isPaused = false, isManualControl = false, hasError = true,
                isScreenAnalyzing = false, isPerformingAction = false,
                isListening = false, isMuted = false, isSpeaking = false, isThinking = false
            )
        )
    }

    @Test
    fun `publish synchronizes mic, screen, TaskEngine progress, TTS, and overlay fallback`() {
        val base = LiveInteractionUiState(
            phase = LiveSessionPhase.STREAMING_ACTIVE,
            isVoiceSessionActive = true,
            isFloatingOverlayPermissionGranted = false
        )
        KhizrPresenceStateManager.publish(
            liveState = base,
            isMicListening = true,
            rmsLevel = 0.75f,
            isTranscribing = false,
            isGenerating = false,
            isSpeaking = false,
            isPreparingSpeech = false,
            isScreenCaptureActive = true,
            isCapturingFrame = false,
            isAutomationRunning = false,
            automationGoal = "",
            automationStatusNote = "",
            automationCompletedSteps = 0,
            automationTotalSteps = 0,
            activeControlTask = null,
            hasMicPermission = true,
            assistantError = null,
            palette = KhizrPresencePalette()
        )
        val listeningSnap = KhizrPresenceStateManager.snapshot.value
        assertEquals(KhizrIndicatorState.LISTENING, listeningSnap.indicatorState)
        assertEquals("Voice + Screen", listeningSnap.interactionModeLabel)
        assertTrue(listeningSnap.isMicActive)
        assertEquals(0.75f, listeningSnap.rmsLevel, 0.001f)
        assertFalse(listeningSnap.hasOverlayPermission)
        assertTrue(listeningSnap.isSessionActive)

        // TaskEngine executing step 2 of 4
        KhizrPresenceStateManager.publish(
            liveState = base,
            isMicListening = false,
            rmsLevel = 0f,
            isTranscribing = false,
            isGenerating = false,
            isSpeaking = false,
            isPreparingSpeech = false,
            isScreenCaptureActive = true,
            isCapturingFrame = false,
            isAutomationRunning = true,
            automationGoal = "WhatsApp Ali reply draft",
            automationStatusNote = "Finding Ali contact",
            automationCompletedSteps = 2,
            automationTotalSteps = 4,
            activeControlTask = null,
            hasMicPermission = true,
            assistantError = null,
            palette = KhizrPresencePalette()
        )
        val taskSnap = KhizrPresenceStateManager.snapshot.value
        assertEquals(KhizrIndicatorState.PERFORMING_ACTION, taskSnap.indicatorState)
        assertEquals(50, taskSnap.taskProgressPercent)
        assertEquals("WhatsApp Ali reply draft", taskSnap.currentTaskTitle)
        assertEquals("Finding Ali contact", taskSnap.currentActionLabel)

        // TTS speaking
        KhizrPresenceStateManager.publish(
            liveState = base,
            isMicListening = false,
            rmsLevel = 0f,
            isTranscribing = false,
            isGenerating = false,
            isSpeaking = true,
            isPreparingSpeech = false,
            isScreenCaptureActive = true,
            isCapturingFrame = false,
            isAutomationRunning = false,
            automationGoal = "",
            automationStatusNote = "",
            automationCompletedSteps = 0,
            automationTotalSteps = 0,
            activeControlTask = null,
            hasMicPermission = true,
            assistantError = null,
            palette = KhizrPresencePalette()
        )
        assertEquals(KhizrIndicatorState.SPEAKING, KhizrPresenceStateManager.snapshot.value.indicatorState)
        assertTrue(KhizrPresenceStateManager.snapshot.value.isVoiceSpeaking)
    }

    @Test
    fun `presence panel action callbacks dispatch pause, resume, mute, manual, retry, open, and stop`() {
        val events = mutableListOf<String>()
        KhizrPresenceStateManager.bindActions(
            KhizrPresenceActions(
                onPause = { events.add("pause") },
                onResume = { events.add("resume") },
                onStopSession = { events.add("stop") },
                onManualControl = { events.add("manual") },
                onToggleMute = { events.add("mute") },
                onRetry = { events.add("retry") },
                onOpenApp = { events.add("open") }
            )
        )

        KhizrPresenceStateManager.setPanelExpanded(true)
        assertTrue(KhizrPresenceStateManager.snapshot.value.isPanelExpanded)

        KhizrPresenceStateManager.dispatchPauseOrResume()
        KhizrPresenceStateManager.dispatchToggleMute()
        KhizrPresenceStateManager.dispatchManualControl()
        KhizrPresenceStateManager.dispatchRetry()
        KhizrPresenceStateManager.dispatchOpenApp()
        assertFalse(KhizrPresenceStateManager.snapshot.value.isPanelExpanded)

        // Flip to paused and verify Pause/Resume routes to Resume
        KhizrPresenceStateManager.publish(
            liveState = LiveInteractionUiState(phase = LiveSessionPhase.PAUSED, isScreenStreamPaused = true),
            isMicListening = false, rmsLevel = 0f, isTranscribing = false, isGenerating = false,
            isSpeaking = false, isPreparingSpeech = false, isScreenCaptureActive = false,
            isCapturingFrame = false, isAutomationRunning = false, automationGoal = "",
            automationStatusNote = "", automationCompletedSteps = 0, automationTotalSteps = 0,
            activeControlTask = null, hasMicPermission = true, assistantError = null,
            palette = KhizrPresencePalette()
        )
        KhizrPresenceStateManager.dispatchPauseOrResume()
        KhizrPresenceStateManager.dispatchStopSession()

        assertEquals(listOf("pause", "mute", "manual", "retry", "open", "resume", "stop"), events)
    }

    @Test
    fun `floating position store persists coordinates and clamps safely within screen bounds`() {
        val clampedHigh = KhizrFloatingPositionStore.clamp(
            x = 5000, y = 9000, screenWidthPx = 1080, screenHeightPx = 2400, viewWidthPx = 180, viewHeightPx = 180
        )
        assertEquals(900 to 2220, clampedHigh)

        val clampedNeg = KhizrFloatingPositionStore.clamp(
            x = -200, y = -50, screenWidthPx = 1080, screenHeightPx = 2400, viewWidthPx = 180, viewHeightPx = 180, topMarginPx = 60
        )
        assertEquals(0 to 60, clampedNeg)

        KhizrFloatingPositionStore.save(context, 420, 910)
        val loaded = KhizrFloatingPositionStore.load(context, 1080, 2400, 180, 180)
        assertEquals(420 to 910, loaded)
    }

    @Test
    fun `gesture tracker separates tap, double-tap, long-press, and drag cleanly`() {
        val tracker = KhizrFloatingGestureTracker(touchSlopPx = 20f, doubleTapWindowMs = 300L, longPressThresholdMs = 450L)

        // Single tap
        tracker.onDown(100f, 100f, 1000L)
        assertEquals(FloatingGestureOutcome.TAP_TOGGLE_PANEL, tracker.onUp(1100L))

        // Second quick tap within double-tap window
        tracker.onDown(100f, 100f, 1250L)
        assertEquals(FloatingGestureOutcome.DOUBLE_TAP_TOGGLE_VISIBILITY, tracker.onUp(1320L))

        // Drag exceeds touch slop
        tracker.onDown(100f, 100f, 2000L)
        assertEquals(FloatingGestureOutcome.DRAG_MOVED, tracker.onMove(145f, 105f, 2080L))
        assertEquals(FloatingGestureOutcome.NONE, tracker.onUp(2150L))

        // Long press without moving
        tracker.onDown(100f, 100f, 3000L)
        assertEquals(FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED, tracker.onMove(104f, 102f, 3500L))
        assertEquals(FloatingGestureOutcome.LONG_PRESS_DRAG_ARMED, tracker.onUp(3550L))
    }

    @Test
    fun `all 9 KHIZR themes produce valid presence palettes`() {
        assertEquals(9, KhizrThemeId.entries.size)
        val names = KhizrThemeId.entries.map { id ->
            val spec = KhizrThemeCatalog.resolveSpec(KhizrThemeCustomization(themeId = id))
            val palette = KhizrPresencePalette.fromThemeSpec(spec)
            assertNotNull(palette.themeName)
            assertTrue(palette.themeName.isNotBlank())
            palette.themeName
        }.toSet()
        assertEquals(9, names.size)
    }

    @Test
    fun `voice control fast-paths and TaskEngine delegation behave truthfully`() {
        assertEquals(KhizrLiveInteractionCoordinator.VoiceControlIntent.STOP, KhizrLiveInteractionCoordinator.matchVoiceControlCommand("Ab ruk jao"))
        assertEquals(KhizrLiveInteractionCoordinator.VoiceControlIntent.MANUAL_CONTROL, KhizrLiveInteractionCoordinator.matchVoiceControlCommand("Manual control mujhe do"))
        assertEquals(KhizrLiveInteractionCoordinator.VoiceControlIntent.PAUSE, KhizrLiveInteractionCoordinator.matchVoiceControlCommand("pause session"))
        assertEquals(KhizrLiveInteractionCoordinator.VoiceControlIntent.RESUME, KhizrLiveInteractionCoordinator.matchVoiceControlCommand("wapis shuru karo"))
        assertEquals(KhizrLiveInteractionCoordinator.VoiceControlIntent.NONE, KhizrLiveInteractionCoordinator.matchVoiceControlCommand("Is screen par kya likha hai?"))

        assertTrue(KhizrLiveInteractionCoordinator.shouldDelegateToTaskEngine("WhatsApp kholo, Ali ka chat find karo aur reply draft karo"))
        assertTrue(KhizrLiveInteractionCoordinator.shouldDelegateToTaskEngine("YouTube kholo aur search karo"))
        assertFalse(KhizrLiveInteractionCoordinator.shouldDelegateToTaskEngine("Is screen par kya likha hai?"))
        assertFalse(KhizrLiveInteractionCoordinator.shouldDelegateToTaskEngine("What is on screen?"))
    }

    @Test
    fun `coordinator mute stops speech, delegates multi-action command, handles retry, and obeys voice stop`() {
        var stoppedSpeech = 0
        val delegated = mutableListOf<String>()
        val coordinator = KhizrLiveInteractionCoordinator(
            context = context,
            onStopSpeech = { stoppedSpeech++ },
            onExecuteTaskCommand = { cmd ->
                delegated.add(cmd)
                true
            }
        )

        coordinator.startLiveSession(isOnline = true, isMetered = false)
        coordinator.toggleMute()
        assertTrue(coordinator.state.value.isMuted)
        assertTrue(stoppedSpeech >= 1)

        coordinator.submitLiveInstruction(
            instruction = "WhatsApp kholo, Ali ka chat find karo aur reply draft karo",
            languageMode = LanguageMode.ROMAN_URDU,
            responseStyle = ResponseStyle.GENERAL,
            isOnline = true
        )
        assertEquals(1, delegated.size)
        assertEquals(LiveSessionPhase.EXECUTING_ACTION, coordinator.state.value.phase)

        // Offline screen question enters ERROR and retry re-attempts
        coordinator.submitLiveInstruction(
            instruction = "Is screen par kya likha hai?",
            languageMode = LanguageMode.ROMAN_URDU,
            responseStyle = ResponseStyle.GENERAL,
            isOnline = false
        )
        assertEquals(LiveSessionPhase.ERROR, coordinator.state.value.phase)
        assertNotNull(coordinator.state.value.lastError)
        coordinator.retryLastInstruction()
        assertEquals(LiveSessionPhase.ERROR, coordinator.state.value.phase)

        // Voice command "Manual control mujhe do" pauses immediately
        coordinator.submitLiveInstruction(
            instruction = "Manual control mujhe do",
            languageMode = LanguageMode.ROMAN_URDU,
            responseStyle = ResponseStyle.GENERAL,
            isOnline = true
        )
        assertEquals(LiveSessionPhase.MANUAL_CONTROL, coordinator.state.value.phase)
        assertNull(coordinator.state.value.pendingConfirmationAction)

        // Voice command "Ab ruk jao" stops session immediately
        coordinator.submitLiveInstruction(
            instruction = "Ab ruk jao",
            languageMode = LanguageMode.ROMAN_URDU,
            responseStyle = ResponseStyle.GENERAL,
            isOnline = true
        )
        assertEquals(LiveSessionPhase.IDLE, coordinator.state.value.phase)
        assertFalse(coordinator.state.value.isVoiceSessionActive)
        coordinator.dispose()
    }

    @Test
    fun `phase 2 edge snapping clamps cleanly to left or right screen edge`() {
        assertEquals(12, KhizrFloatingPositionStore.snapToEdge(x = 120, screenWidthPx = 1080, viewWidthPx = 180, edgeMarginPx = 12))
        assertEquals(888, KhizrFloatingPositionStore.snapToEdge(x = 700, screenWidthPx = 1080, viewWidthPx = 180, edgeMarginPx = 12))
        assertEquals(12, KhizrFloatingPositionStore.snapToEdge(x = -80, screenWidthPx = 1080, viewWidthPx = 180, edgeMarginPx = 12))
        assertEquals(888, KhizrFloatingPositionStore.snapToEdge(x = 1400, screenWidthPx = 1080, viewWidthPx = 180, edgeMarginPx = 12))
    }

    @Test
    fun `phase 2 independent panel position persists separately from floating icon`() {
        assertNull(KhizrFloatingPositionStore.loadPanel(context, 1080, 2400, 800, 900))
        KhizrFloatingPositionStore.save(context, 90, 500)
        KhizrFloatingPositionStore.savePanel(context, 140, 720)

        assertEquals(90 to 500, KhizrFloatingPositionStore.load(context, 1080, 2400, 180, 180))
        assertEquals(140 to 720, KhizrFloatingPositionStore.loadPanel(context, 1080, 2400, 800, 900))

        KhizrFloatingPositionStore.clearPanel(context)
        assertNull(KhizrFloatingPositionStore.loadPanel(context, 1080, 2400, 800, 900))
        assertEquals(90 to 500, KhizrFloatingPositionStore.load(context, 1080, 2400, 180, 180))
    }

    @Test
    fun `phase 2 expand size, minimize, previews, step label, and voice callbacks work end to end`() {
        val voiceEvents = mutableListOf<String>()
        KhizrPresenceStateManager.bindActions(
            KhizrPresenceActions(
                onVoiceTalk = { voiceEvents.add("talk") },
                onInterruptVoice = { voiceEvents.add("interrupt") }
            )
        )

        KhizrPresenceStateManager.togglePanelExpandedSize()
        assertTrue(KhizrPresenceStateManager.snapshot.value.isPanelExpanded)
        assertTrue(KhizrPresenceStateManager.snapshot.value.isPanelExpandedLarge)

        KhizrPresenceStateManager.publish(
            liveState = LiveInteractionUiState(phase = LiveSessionPhase.STREAMING_ACTIVE, isVoiceSessionActive = true),
            isMicListening = false, rmsLevel = 0f, isTranscribing = false, isGenerating = false,
            isSpeaking = true, isPreparingSpeech = false, isScreenCaptureActive = false,
            isCapturingFrame = false, isAutomationRunning = true,
            automationGoal = "Open YouTube and search",
            automationStatusNote = "Opening YouTube",
            automationCompletedSteps = 2,
            automationTotalSteps = 4,
            activeControlTask = null, hasMicPermission = true, assistantError = null,
            palette = KhizrPresencePalette(),
            lastUtterancePreview = "YouTube kholo",
            replyPreview = "Opening YouTube now."
        )

        val snap = KhizrPresenceStateManager.snapshot.value
        assertTrue(snap.isPanelExpanded)
        assertTrue(snap.isPanelExpandedLarge)
        assertEquals("YouTube kholo", snap.lastUtterancePreview)
        assertEquals("Opening YouTube now.", snap.replyPreview)
        assertEquals("Step 2/4 • 50%", snap.stepProgressLabel)

        KhizrPresenceStateManager.dispatchVoiceTalk()
        KhizrPresenceStateManager.dispatchInterruptVoice()
        assertEquals(listOf("talk", "interrupt"), voiceEvents)

        KhizrPresenceStateManager.minimizeToOrb()
        assertFalse(KhizrPresenceStateManager.snapshot.value.isPanelExpanded)
        assertFalse(KhizrPresenceStateManager.snapshot.value.isPanelExpandedLarge)
    }
}
