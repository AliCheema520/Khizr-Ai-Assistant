package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import com.example.live.KhizrAccessibilityStore
import com.example.live.KhizrLiveInteractionCoordinator
import com.example.live.KhizrLiveScreenStreamEngine
import com.example.live.KhizrLiveVisionAnalyzer
import com.example.live.KhizrSafetyGuard
import com.example.live.LiveFrameQuality
import com.example.live.LiveInputMode
import com.example.live.LiveSafetyRisk
import com.example.live.LiveScreenActionType
import com.example.live.LiveSessionPhase
import com.example.live.LiveUiElement
import com.example.live.NormalizedBounds
import com.example.live.PlannedScreenAction
import com.example.live.VisualAnnotationType
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class KhizrLiveInteractionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        KhizrLiveScreenStreamEngine.stopSession()
        KhizrAccessibilityStore.isLiveSessionMonitoring = false
        KhizrAccessibilityStore.agentActionInFlightUntilMs = 0L
    }

    @Test
    fun `stream engine drops identical frame and flags changed frame`() {
        KhizrLiveScreenStreamEngine.startSession(nowMillis = 1_000L)
        val bmpA = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val bmpSame = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val bmpDiff = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

        val first = KhizrLiveScreenStreamEngine.evaluateFrame(bmpA, "com.example.a", LiveFrameQuality.ECO, nowMillis = 1_100L)
        assertTrue(first.shouldAnalyze)
        assertTrue(first.changedFromPrevious)

        val second = KhizrLiveScreenStreamEngine.evaluateFrame(bmpSame, "com.example.a", LiveFrameQuality.ECO, nowMillis = 2_000L)
        assertFalse(second.shouldAnalyze)
        assertFalse(second.changedFromPrevious)
        assertEquals(0f, second.deltaRatio, 0.0001f)

        val third = KhizrLiveScreenStreamEngine.evaluateFrame(bmpDiff, "com.example.a", LiveFrameQuality.ECO, nowMillis = 3_000L)
        assertTrue(third.shouldAnalyze)
        assertTrue(third.changedFromPrevious)
        assertTrue(third.deltaRatio > 0.5f)
    }

    @Test
    fun `stream engine detects app package change even on identical pixels`() {
        KhizrLiveScreenStreamEngine.startSession(nowMillis = 1_000L)
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }

        KhizrLiveScreenStreamEngine.evaluateFrame(bmp, "com.whatsapp", LiveFrameQuality.BALANCED, nowMillis = 1_100L)
        val switched = KhizrLiveScreenStreamEngine.evaluateFrame(bmp, "com.android.settings", LiveFrameQuality.BALANCED, nowMillis = 2_000L)
        assertTrue(switched.packageChanged)
        assertTrue(switched.shouldAnalyze)
    }

    @Test
    fun `stream engine respects pause, adaptive quality, duplicate click cooldown, and timeout`() {
        assertEquals(LiveFrameQuality.ECO, KhizrLiveScreenStreamEngine.adaptQualityForNetwork(isOnline = false, isMetered = false))
        assertEquals(LiveFrameQuality.ECO, KhizrLiveScreenStreamEngine.adaptQualityForNetwork(isOnline = true, isMetered = true))
        assertEquals(LiveFrameQuality.BALANCED, KhizrLiveScreenStreamEngine.adaptQualityForNetwork(isOnline = true, isMetered = false))

        KhizrLiveScreenStreamEngine.startSession(nowMillis = 1_000L)
        KhizrLiveScreenStreamEngine.pause()
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val pausedEval = KhizrLiveScreenStreamEngine.evaluateFrame(bmp, "com.test", LiveFrameQuality.BALANCED, nowMillis = 2_000L)
        assertFalse(pausedEval.shouldAnalyze)

        assertTrue(KhizrLiveScreenStreamEngine.shouldAllowActionClick("tap:Send", cooldownMs = 1_200L, nowMillis = 1_000L))
        assertFalse(KhizrLiveScreenStreamEngine.shouldAllowActionClick("tap:Send", cooldownMs = 1_200L, nowMillis = 1_500L))
        assertTrue(KhizrLiveScreenStreamEngine.shouldAllowActionClick("tap:Send", cooldownMs = 1_200L, nowMillis = 3_000L))

        assertFalse(KhizrLiveScreenStreamEngine.isSessionTimedOut(nowMillis = 10_000L, maxDurationMs = 60_000L))
        assertTrue(KhizrLiveScreenStreamEngine.isSessionTimedOut(nowMillis = 70_000L, maxDurationMs = 60_000L))
    }

    @Test
    fun `safety guard blocks passwords, OTPs, CAPTCHAs, and restricted store purchases`() {
        val pwd = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TYPE_TEXT, targetLabel = "Enter password", textInput = "secret"),
            activePackage = "com.example.login",
            screenSummary = "Sign in form",
            targetIsPasswordField = true
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, pwd.risk)

        val otp = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TAP, targetLabel = "Verify"),
            activePackage = "com.example.auth",
            screenSummary = "Enter your verification code"
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, otp.risk)

        val captcha = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TAP, targetLabel = "I am not a robot"),
            activePackage = "com.android.chrome",
            screenSummary = "reCAPTCHA challenge"
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, captcha.risk)

        val playBuy = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TAP, targetLabel = "Install"),
            activePackage = "com.android.vending",
            screenSummary = "Google Play Store app page"
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, playBuy.risk)
    }

    @Test
    fun `safety guard requires confirmation for sensitive actions and allows safe guidance`() {
        val send = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TAP, targetLabel = "Send Message"),
            activePackage = "com.whatsapp",
            screenSummary = "Chat composer"
        )
        assertEquals(LiveSafetyRisk.NEEDS_CONFIRMATION, send.risk)

        val delete = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.TAP, targetLabel = "Delete Account"),
            activePackage = "com.example.settings",
            screenSummary = "Account preferences"
        )
        assertEquals(LiveSafetyRisk.NEEDS_CONFIRMATION, delete.risk)

        val scroll = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.SCROLL_DOWN),
            activePackage = "com.android.settings",
            screenSummary = "Settings list"
        )
        assertEquals(LiveSafetyRisk.SAFE, scroll.risk)

        val guide = KhizrSafetyGuard.evaluate(
            action = PlannedScreenAction(LiveScreenActionType.GUIDE_ONLY, targetLabel = "Settings"),
            activePackage = "com.android.launcher",
            screenSummary = "Home screen"
        )
        assertEquals(LiveSafetyRisk.SAFE, guide.risk)
    }

    @Test
    fun `accessibility store signatures elements and finds best matching element`() {
        val elements = listOf(
            LiveUiElement("1", "Button", "Search", NormalizedBounds(0.1f, 0.1f, 0.4f, 0.2f), isClickable = true),
            LiveUiElement("2", "Button", "Send Reply", NormalizedBounds(0.6f, 0.8f, 0.9f, 0.9f), isClickable = true)
        )
        val sig1 = KhizrAccessibilityStore.computeElementsSignature(elements)
        val sig2 = KhizrAccessibilityStore.computeElementsSignature(elements.drop(1))
        assertTrue(sig1 != sig2)

        val found = KhizrAccessibilityStore.findBestMatchingElement("send", elements)
        assertNotNull(found)
        assertEquals("Send Reply", found?.label)
        assertNull(KhizrAccessibilityStore.findBestMatchingElement("nonexistent", elements))
    }

    @Test
    fun `accessibility store emits manual interruption only during active monitoring outside agent window`() = runBlocking {
        KhizrAccessibilityStore.isLiveSessionMonitoring = true
        KhizrAccessibilityStore.agentActionInFlightUntilMs = 0L

        val eventDeferred = async {
            withTimeout(2_000L) {
                KhizrAccessibilityStore.manualInterruptionEvents.first()
            }
        }
        kotlinx.coroutines.delay(50L)
        KhizrAccessibilityStore.emitManualInterruptionIfUserInitiated(
            eventType = AccessibilityEvent.TYPE_VIEW_CLICKED,
            pkg = "com.whatsapp",
            nowMs = 1_000L
        )
        val msg = eventDeferred.await()
        assertTrue(msg.contains("whatsapp", ignoreCase = true))

        // While agent gesture is in-flight, no interruption should be emitted
        KhizrAccessibilityStore.agentActionInFlightUntilMs = 5_000L
        val emittedDuringAgent = kotlin.runCatching {
            withTimeout(150L) {
                val wait = async { KhizrAccessibilityStore.manualInterruptionEvents.first() }
                kotlinx.coroutines.delay(20L)
                KhizrAccessibilityStore.emitManualInterruptionIfUserInitiated(
                    eventType = AccessibilityEvent.TYPE_VIEW_CLICKED,
                    pkg = "com.whatsapp",
                    nowMs = 2_000L
                )
                wait.await()
            }
        }.isSuccess
        assertFalse(emittedDuringAgent)

        // When monitoring is off, no interruption should be emitted
        KhizrAccessibilityStore.agentActionInFlightUntilMs = 0L
        KhizrAccessibilityStore.isLiveSessionMonitoring = false
        val emittedWhileIdle = kotlin.runCatching {
            withTimeout(150L) {
                val wait = async { KhizrAccessibilityStore.manualInterruptionEvents.first() }
                kotlinx.coroutines.delay(20L)
                KhizrAccessibilityStore.emitManualInterruptionIfUserInitiated(
                    eventType = AccessibilityEvent.TYPE_VIEW_CLICKED,
                    pkg = "com.whatsapp",
                    nowMs = 2_000L
                )
                wait.await()
            }
        }.isSuccess
        assertFalse(emittedWhileIdle)
    }

    @Test
    fun `vision analyzer parses fenced JSON, clamps bounds, and builds language-aware prompt`() {
        val prompt = KhizrLiveVisionAnalyzer.buildLivePrompt(
            userInstruction = "Where is Settings?",
            activePackage = "com.android.launcher",
            visibleElements = emptyList(),
            previousSummary = "",
            recentActions = listOf("Opened Home"),
            languageMode = LanguageMode.ROMAN_URDU,
            responseStyle = ResponseStyle.PROFESSIONAL,
            userDisplayName = "Ali"
        )
        assertTrue(prompt.contains("Roman Urdu"))
        assertTrue(prompt.contains("Ali"))
        assertTrue(prompt.contains("BLOCKED_RESTRICTED"))

        val raw = """
            ```json
            {
              "screenSummary": "Home screen visible",
              "spokenReply": "Settings icon neeche right side par hai.",
              "activeAppName": "Launcher",
              "isLoading": false,
              "isErrorVisible": false,
              "screenChangedFromPrevious": true,
              "annotations": [
                {
                  "type": "CIRCLE",
                  "label": "Settings",
                  "left": -0.2,
                  "top": 0.7,
                  "right": 1.3,
                  "bottom": 0.9,
                  "stepNumber": 1
                }
              ],
              "plannedAction": {
                "type": "TAP",
                "targetLabel": "Settings",
                "targetX": 0.85,
                "targetY": 0.8,
                "safetyRisk": "SAFE",
                "stepDescription": "Tap Settings icon"
              }
            }
            ```
        """.trimIndent()

        val parsed = KhizrLiveVisionAnalyzer.parseLiveAnalysisJson(raw)
        assertEquals("Home screen visible", parsed.screenSummary)
        assertEquals("Launcher", parsed.activeAppName)
        assertEquals(1, parsed.annotations.size)
        assertEquals(VisualAnnotationType.CIRCLE, parsed.annotations.first().type)
        assertEquals(0f, parsed.annotations.first().bounds.left, 0.001f)
        assertEquals(1f, parsed.annotations.first().bounds.right, 0.001f)
        assertEquals(LiveScreenActionType.TAP, parsed.plannedAction?.type)
        assertEquals(0.85f, parsed.plannedAction?.targetX ?: -1f, 0.001f)
    }

    @Test
    fun `coordinator supports mode switch without reset, manual control, overlay hide, offline error, and stop all`() {
        val coordinator = KhizrLiveInteractionCoordinator(context = context)
        coordinator.startLiveSession(isOnline = true, isMetered = false)
        assertEquals(LiveSessionPhase.REQUESTING_PERMISSION, coordinator.state.value.phase)

        coordinator.setInputMode(LiveInputMode.TEXT)
        assertEquals(LiveInputMode.TEXT, coordinator.state.value.inputMode)
        assertEquals(LiveSessionPhase.REQUESTING_PERMISSION, coordinator.state.value.phase)

        coordinator.setOverlayVisible(false)
        assertFalse(coordinator.state.value.isOverlayVisible)

        coordinator.submitLiveInstruction(
            instruction = "What is on screen?",
            languageMode = LanguageMode.ENGLISH,
            responseStyle = ResponseStyle.GENERAL,
            isOnline = false
        )
        assertEquals(LiveSessionPhase.ERROR, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.lastError?.contains("offline", ignoreCase = true) == true)

        coordinator.takeManualControl()
        assertEquals(LiveSessionPhase.MANUAL_CONTROL, coordinator.state.value.phase)
        assertNull(coordinator.state.value.pendingConfirmationAction)

        coordinator.stopAllNow(stopScreenCaptureToo = false)
        assertEquals(LiveSessionPhase.IDLE, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.annotations.isEmpty())
        assertFalse(coordinator.state.value.cursor.visible)
        coordinator.dispose()
    }
}
