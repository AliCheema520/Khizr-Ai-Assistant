package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.smart.AutomationActionType
import com.example.smart.AutomationStep
import com.example.smart.AutomationStepStatus
import com.example.smart.ContactDisambiguationPurpose
import com.example.smart.ContactResolution
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrAutomationEngine
import com.example.smart.PendingContactDisambiguation
import com.example.smart.ResolvedContact
import com.example.weather.KhizrWeatherRepository
import com.example.weather.WeatherLocationOption
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrRegressionAuditTest {

    @Test
    fun `four-clause WhatsApp workflow preserves order, collapses duplicate launch, and propagates Ali context`() {
        val plan = KhizrAppCommandEngine.parseAutomationPlan(
            "WhatsApp kholo, Ali ka chat kholo, latest accessible message parho aur reply draft karo."
        )
        assertNotNull(plan)
        assertEquals(3, plan?.size)

        // Step 1: redundant OPEN_APP("WhatsApp") collapsed into OPEN_CONTACT_WHATSAPP("Ali")
        assertEquals(AutomationActionType.OPEN_CONTACT_WHATSAPP, plan?.get(0)?.type)
        assertEquals("Ali", plan?.get(0)?.argument)

        // Step 2: inherits Ali as active sender filter for accessible notification reading
        assertEquals(AutomationActionType.READ_LATEST_MESSAGE, plan?.get(1)?.type)
        assertEquals("Ali", plan?.get(1)?.argument)

        // Step 3: inherits Ali and always requires confirmation before sending
        assertEquals(AutomationActionType.PREPARE_CONTACT_REPLY, plan?.get(2)?.type)
        assertEquals("Ali|", plan?.get(2)?.argument)
        assertTrue(plan?.get(2)?.requiresConfirmation == true)
    }

    @Test
    fun `previously fixed weather and command routing regressions stay protected`() {
        // "draining" must NEVER match "rain"
        assertNull(KhizrWeatherRepository.parseWeatherCommand("Why is my battery draining fast?"))
        assertNull(KhizrAppCommandEngine.parseAutomationPlan("Why is my battery draining fast?"))
        assertNull(KhizrWeatherRepository.parseWeatherCommand("Brain training exercises"))

        // Explicit search commands must NOT be hijacked by weather
        val googleWeather = KhizrAppCommandEngine.parseAutomationPlan("Google par Lahore weather search karo")
        assertEquals(1, googleWeather?.size)
        assertEquals(AutomationActionType.SEARCH_WEB, googleWeather?.first()?.type)
        assertEquals("Lahore weather", googleWeather?.first()?.argument)

        val googleGeneral = KhizrAppCommandEngine.parseAutomationPlan("Google par Android Jetpack Compose search karo")
        assertEquals(1, googleGeneral?.size)
        assertEquals(AutomationActionType.SEARCH_WEB, googleGeneral?.first()?.type)

        // Reply draft preserves active contact context even with body
        val chainedWithBody = KhizrAppCommandEngine.parseAutomationPlan(
            "Ali ka WhatsApp chat kholo aur reply draft karo: On my way"
        )
        assertEquals(2, chainedWithBody?.size)
        assertEquals(AutomationActionType.PREPARE_CONTACT_REPLY, chainedWithBody?.get(1)?.type)
        assertEquals("Ali|On my way", chainedWithBody?.get(1)?.argument)
        assertTrue(chainedWithBody?.get(1)?.requiresConfirmation == true)

        // Bare "Ali ko reply likho" must NOT treat verb "likho" as the message body
        assertNull(KhizrAppCommandEngine.parseAutomationPlan("Ali ko reply likho"))
        val noColonBody = KhizrAppCommandEngine.parseAutomationPlan("Ali ko reply likho Main aa raha hoon")
        assertEquals("Ali|Main aa raha hoon", noColonBody?.first()?.argument)
    }

    @Test
    fun `duplicate identical consecutive steps are suppressed cleanly`() {
        val dupTorch = KhizrAppCommandEngine.parseAutomationPlan("Flashlight on karo aur flashlight on karo")
        assertNotNull(dupTorch)
        assertEquals(1, dupTorch?.size)
        assertEquals(AutomationActionType.SET_TORCH, dupTorch?.first()?.type)
        assertEquals(true, dupTorch?.first()?.boolArg)
    }

    @Test
    fun `automation engine pauses for ambiguous contact disambiguation without guessing`() = runBlocking {
        withTimeout(5_000L) {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            val engine = KhizrAutomationEngine(ctx)
            var capturedDisambig: PendingContactDisambiguation? = null

            val steps = KhizrAppCommandEngine.parseAutomationPlan(
                "Ali ka WhatsApp chat kholo aur reply draft karo: Salam"
            )!!
            val summary = engine.executePlan(
                goal = "Open Ali WhatsApp and draft reply",
                initialSteps = steps,
                installedApps = emptyList(),
                onTorchStateChanged = {},
                onResolveContact = {
                    ContactResolution.Ambiguous(
                        query = "Ali",
                        candidates = listOf(
                            ResolvedContact("1", "Ali Khan", "03001112222"),
                            ResolvedContact("2", "Ali Raza", "03013334444")
                        )
                    )
                },
                onAmbiguousContact = { capturedDisambig = it }
            )

            assertTrue(summary.pausedForDisambiguation)
            assertTrue(summary.stoppedEarly)
            assertEquals(0, summary.completedSteps)
            assertNotNull(capturedDisambig)
            assertEquals(ContactDisambiguationPurpose.OPEN_WHATSAPP_CHAT, capturedDisambig?.purpose)
            assertEquals(1, capturedDisambig?.remainingSteps?.size)
            assertEquals(AutomationActionType.PREPARE_CONTACT_REPLY, capturedDisambig?.remainingSteps?.first()?.type)
        }
    }

    @Test
    fun `empty reply draft body fails gracefully without sending or corrupting task history`() = runBlocking {
        withTimeout(5_000L) {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            val engine = KhizrAutomationEngine(ctx)
            val emptyDraftStep = AutomationStep(
                id = 1,
                type = AutomationActionType.PREPARE_CONTACT_REPLY,
                description = "Prepare reply draft to Ali",
                argument = "Ali|",
                requiresConfirmation = true
            )

            val summary = engine.executePlan(
                goal = "Draft empty reply to Ali",
                initialSteps = listOf(emptyDraftStep),
                installedApps = emptyList(),
                onTorchStateChanged = {},
                onResolveContact = {
                    ContactResolution.ExactMatch(ResolvedContact("1", "Ali Khan", "03001112222"))
                }
            )

            assertFalse(summary.completedSteps > 0)
            assertTrue(summary.stoppedEarly)
            assertNotNull(summary.failureReason)
            assertFalse(engine.state.value.isRunning)
            assertTrue(engine.taskHistory.value.isNotEmpty())
        }
    }

    @Test
    fun `user cancellation before confirmation marks pending step cancelled and aborts cleanly`() = runBlocking {
        withTimeout(5_000L) {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            val engine = KhizrAutomationEngine(ctx)
            val steps = listOf(
                KhizrAppCommandEngine.parseAutomationPlan("Sara ko call karo")!!.first()
            )
            var confirmationShown = false

            val job = async {
                engine.executePlan(
                    goal = "Call Sara",
                    initialSteps = steps,
                    installedApps = emptyList(),
                    onTorchStateChanged = {},
                    onResolveContact = {
                        ContactResolution.ExactMatch(ResolvedContact("9", "Sara Ahmed", "03335556666"))
                    },
                    onConfirmationPromptReady = { confirmationShown = true }
                )
            }

            repeat(50) {
                if (confirmationShown && engine.state.value.pendingConfirmationStep != null) return@repeat
                delay(15L)
            }
            assertTrue(confirmationShown)
            engine.cancelImmediately()
            val summary = job.await()

            assertTrue(summary.cancelledByUser)
            assertTrue(summary.stoppedEarly)
            assertEquals(0, summary.completedSteps)
            assertEquals(AutomationStepStatus.CANCELLED, engine.state.value.steps.first().status)
            assertNull(engine.state.value.pendingConfirmationStep)
        }
    }

    @Test
    fun `weather parser fails cleanly on invalid or empty JSON without returning mock data`() {
        val emptyGeo = KhizrWeatherRepository.parseGeocodingJson("""{"results":[]}""")
        assertTrue(emptyGeo.isEmpty())

        val noResultsGeo = KhizrWeatherRepository.parseGeocodingJson("""{}""")
        assertTrue(noResultsGeo.isEmpty())

        val failedForecast = runCatching {
            KhizrWeatherRepository.parseForecastJson(
                location = WeatherLocationOption("Nowhere", "", "PK", 0.0, 0.0),
                rawJson = """{"error":true,"reason":"Invalid coordinates"}""",
                fetchedAtMillis = System.currentTimeMillis()
            )
        }
        assertTrue(failedForecast.isFailure)
    }
}
