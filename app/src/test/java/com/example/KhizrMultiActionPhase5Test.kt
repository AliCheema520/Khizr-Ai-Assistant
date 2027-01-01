package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.smart.AutomationActionType
import com.example.smart.AutomationStep
import com.example.smart.AutomationStepOutcome
import com.example.smart.AutomationStepStatus
import com.example.smart.DeviceTelemetryState
import com.example.smart.KhizrAutomationEngine
import com.example.smart.SmartActionReportFormatter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrMultiActionPhase5Test {

    private lateinit var context: Context
    private lateinit var engine: KhizrAutomationEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        engine = KhizrAutomationEngine(context)
    }

    @Test
    fun `pause holds next step in PAUSED state and resume finishes full sequence`() = runBlocking {
        val step1Started = CompletableDeferred<Unit>()
        val steps = listOf(
            AutomationStep(id = 1, type = AutomationActionType.WEATHER_QUERY, description = "Check Islamabad weather", argument = "Islamabad"),
            AutomationStep(id = 2, type = AutomationActionType.WEATHER_QUERY, description = "Check Lahore weather", argument = "Lahore")
        )

        val job = async {
            engine.executePlan(
                goal = "Check both cities",
                initialSteps = steps,
                installedApps = emptyList(),
                onTorchStateChanged = {},
                onWeatherQuery = { city ->
                    if (city == "Islamabad") {
                        step1Started.complete(Unit)
                        engine.pause()
                        AutomationStepOutcome(true, "Islamabad: 22°C Clear")
                    } else {
                        AutomationStepOutcome(true, "Lahore: 26°C Sunny")
                    }
                }
            )
        }

        withTimeout(3_000L) { step1Started.await() }
        withTimeout(3_000L) {
            while (!engine.state.value.isPaused ||
                engine.state.value.steps.getOrNull(1)?.status != AutomationStepStatus.PAUSED
            ) {
                delay(20L)
            }
        }
        assertTrue(engine.isPaused())
        assertEquals(AutomationStepStatus.COMPLETED, engine.state.value.steps[0].status)
        assertEquals(AutomationStepStatus.PAUSED, engine.state.value.steps[1].status)

        engine.resume()
        val summary = withTimeout(5_000L) { job.await() }
        assertFalse(summary.stoppedEarly)
        assertFalse(summary.cancelledByUser)
        assertEquals(2, summary.completedSteps)
        assertEquals(2, summary.totalSteps)
        assertEquals("Completed (2/2)", engine.taskHistory.value.first().statusLabel)
    }

    @Test
    fun `cancel while paused terminates cleanly without deadlock`() = runBlocking {
        val steps = listOf(
            AutomationStep(id = 1, type = AutomationActionType.WEATHER_QUERY, description = "First check", argument = "Karachi"),
            AutomationStep(id = 2, type = AutomationActionType.WEATHER_QUERY, description = "Second check", argument = "Quetta")
        )

        val job = async {
            engine.executePlan(
                goal = "Two city check",
                initialSteps = steps,
                installedApps = emptyList(),
                onTorchStateChanged = {},
                onWeatherQuery = { city ->
                    if (city == "Karachi") {
                        engine.pause()
                        AutomationStepOutcome(true, "Karachi: 29°C")
                    } else {
                        AutomationStepOutcome(true, "Quetta: 15°C")
                    }
                }
            )
        }

        withTimeout(3_000L) {
            while (engine.state.value.steps.getOrNull(1)?.status != AutomationStepStatus.PAUSED) {
                delay(20L)
            }
        }

        engine.cancelImmediately()
        val summary = withTimeout(5_000L) { job.await() }
        assertTrue(summary.cancelledByUser)
        assertTrue(summary.stoppedEarly)
        assertEquals(1, summary.completedSteps)
        assertFalse(engine.state.value.isRunning)
        assertFalse(engine.state.value.isPaused)
        assertEquals(AutomationStepStatus.CANCELLED, engine.taskHistory.value.first().steps[1].status)
    }

    @Test
    fun `transient failure retries once safely while permission errors do not retry`() = runBlocking {
        val weatherStep = AutomationStep(id = 1, type = AutomationActionType.WEATHER_QUERY, description = "Weather", argument = "Lahore")
        assertTrue(KhizrAutomationEngine.isRetryableTransientFailure(weatherStep, "Socket timeout"))
        assertFalse(KhizrAutomationEngine.isRetryableTransientFailure(weatherStep, "Permission denied"))
        assertFalse(KhizrAutomationEngine.isRetryableTransientFailure(weatherStep, "Internet offline"))
        assertFalse(KhizrAutomationEngine.isRetryableTransientFailure(weatherStep.copy(requiresConfirmation = true), "Socket timeout"))

        val attempts = AtomicInteger(0)
        val summary = engine.executePlan(
            goal = "Retry weather",
            initialSteps = listOf(weatherStep),
            installedApps = emptyList(),
            onTorchStateChanged = {},
            onWeatherQuery = {
                if (attempts.incrementAndGet() == 1) {
                    AutomationStepOutcome(false, "Socket timeout")
                } else {
                    AutomationStepOutcome(true, "Lahore: 25°C Clear")
                }
            },
            maxTransientRetries = 1
        )
        assertEquals(2, attempts.get())
        assertEquals(1, summary.retriedStepsCount)
        assertEquals(1, summary.completedSteps)
        assertFalse(summary.stoppedEarly)

        val report = SmartActionReportFormatter.formatSummaryReply(
            summary = summary,
            telemetry = DeviceTelemetryState(batteryPercent = 70),
            isOnline = true
        )
        assertTrue(report.contains("Recovered after retrying 1 step(s)"))
    }

    @Test
    fun `error recovery continues independent steps and blocks continuation on sensitive contact failures`() = runBlocking {
        val callStep = AutomationStep(id = 1, type = AutomationActionType.CALL_CONTACT, description = "Call Ali", argument = "Ali")
        val replyStep = AutomationStep(id = 2, type = AutomationActionType.PREPARE_CONTACT_REPLY, description = "Reply Ali", argument = "Ali|Hi")
        val brightnessStep = AutomationStep(id = 3, type = AutomationActionType.SET_BRIGHTNESS, description = "Dim", numericArg = 20)
        assertFalse(KhizrAutomationEngine.canRecoverAndContinueAfter(callStep))
        assertFalse(KhizrAutomationEngine.canRecoverAndContinueAfter(replyStep))
        assertTrue(KhizrAutomationEngine.canRecoverAndContinueAfter(brightnessStep))

        val steps = listOf(
            AutomationStep(id = 1, type = AutomationActionType.READ_LATEST_MESSAGE, description = "Read latest message"),
            AutomationStep(id = 2, type = AutomationActionType.WEATHER_QUERY, description = "Check weather", argument = "Islamabad")
        )
        val summary = engine.executePlan(
            goal = "Morning briefing",
            initialSteps = steps,
            installedApps = emptyList(),
            onTorchStateChanged = {},
            onReadLatestMessage = {
                AutomationStepOutcome(false, "Notification Reader permission is disabled.")
            },
            onWeatherQuery = {
                AutomationStepOutcome(true, "Islamabad: 21°C Clear")
            },
            continueOnStepError = true
        )
        assertFalse(summary.stoppedEarly)
        assertEquals(1, summary.completedSteps)
        assertEquals(2, summary.totalSteps)
        assertEquals(1, summary.failedStepErrors.size)
        assertEquals(0, summary.skippedStepsCount)

        val latestRecord = engine.taskHistory.value.first()
        assertEquals("Completed with errors (1/2)", latestRecord.statusLabel)
        assertEquals(1, latestRecord.failedSteps)

        val report = SmartActionReportFormatter.formatSummaryReply(
            summary = summary,
            telemetry = DeviceTelemetryState(batteryPercent = 80),
            isOnline = true
        )
        assertTrue(report.contains("Completed 1 of 2 steps (1 step(s) failed)"))
        assertTrue(report.contains("Islamabad: 21°C Clear"))
    }
}
