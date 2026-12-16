package com.example

import com.example.data.ai.KhizrAiRepository
import com.example.model.LanguageMode
import com.example.smart.AutomationActionType
import com.example.smart.AutomationRunSummary
import com.example.smart.ClarificationResolution
import com.example.smart.DeviceTelemetryState
import com.example.smart.SmartActionCoordinator
import com.example.smart.SmartActionReportFormatter
import com.example.smart.SmartSuggestionAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM verification tests for PHASE 4 — SMART ACTIONS:
 * 1. Underspecified intent clarification across English, Roman Urdu, and Urdu
 * 2. Follow-up clarification resolution & cancellation (preserving confirmation gates)
 * 3. Complex routine goal decomposition (Focus / Sleep / Morning routines)
 * 4. Honest partial failure & cancellation reporting
 * 5. Contextual relevant-only suggestions (zero bloat when normal)
 * 6. Gemini structured planner clarification JSON parsing
 */
class KhizrSmartActionsPhase4Test {

    @Test
    fun `underspecified commands request clarification instead of guessing or failing`() {
        val alarmAsk = SmartActionCoordinator.detectUnderspecifiedAction("Set an alarm", LanguageMode.ENGLISH)
        assertNotNull(alarmAsk)
        assertEquals(AutomationActionType.SET_ALARM, alarmAsk!!.actionType)
        assertTrue(alarmAsk.question.contains("time", ignoreCase = true))

        val romanTimerAsk = SmartActionCoordinator.detectUnderspecifiedAction("Timer lagao", LanguageMode.ROMAN_URDU)
        assertNotNull(romanTimerAsk)
        assertEquals(AutomationActionType.SET_TIMER, romanTimerAsk!!.actionType)

        val dialAsk = SmartActionCoordinator.detectUnderspecifiedAction("Phone call milao", LanguageMode.ROMAN_URDU)
        assertNotNull(dialAsk)
        assertEquals(AutomationActionType.DIAL_NUMBER_DRAFT, dialAsk!!.actionType)

        val whatsappAsk = SmartActionCoordinator.detectUnderspecifiedAction("WhatsApp par message bhejo", LanguageMode.ROMAN_URDU)
        assertNotNull(whatsappAsk)
        assertEquals(AutomationActionType.COMPOSE_WHATSAPP, whatsappAsk!!.actionType)

        val urduCalAsk = SmartActionCoordinator.detectUnderspecifiedAction("کیلنڈر میں ریمائنڈر شامل کرو", LanguageMode.URDU)
        assertNotNull(urduCalAsk)
        assertEquals(AutomationActionType.ADD_CALENDAR_EVENT, urduCalAsk!!.actionType)

        // General questions must NEVER be hijacked into action clarification
        assertNull(SmartActionCoordinator.detectUnderspecifiedAction("Why did my alarm not ring?", LanguageMode.ENGLISH))
        assertNull(SmartActionCoordinator.detectUnderspecifiedAction("How does WhatsApp encryption work?", LanguageMode.ENGLISH))
    }

    @Test
    fun `clarification follow-up resolves steps preserves sensitive confirmations and supports cancel`() {
        val alarmPending = SmartActionCoordinator.detectUnderspecifiedAction("Alarm lagao", LanguageMode.ROMAN_URDU)!!
        val alarmResolved = SmartActionCoordinator.resolveClarificationReply(
            pending = alarmPending,
            rawReply = "Subah 6:30 AM",
            languageMode = LanguageMode.ROMAN_URDU
        )
        assertTrue(alarmResolved is ClarificationResolution.Resolved)
        val alarmStep = (alarmResolved as ClarificationResolution.Resolved).step
        assertEquals(AutomationActionType.SET_ALARM, alarmStep.type)
        assertEquals(630, alarmStep.numericArg)
        assertEquals(false, alarmStep.requiresConfirmation)

        val waPending = SmartActionCoordinator.detectUnderspecifiedAction("Send a WhatsApp message", LanguageMode.ENGLISH)!!
        val waResolved = SmartActionCoordinator.resolveClarificationReply(
            pending = waPending,
            rawReply = "Meeting starts in 15 mins",
            languageMode = LanguageMode.ENGLISH
        )
        assertTrue(waResolved is ClarificationResolution.Resolved)
        val waStep = (waResolved as ClarificationResolution.Resolved).step
        assertEquals(AutomationActionType.COMPOSE_WHATSAPP, waStep.type)
        assertEquals("Meeting starts in 15 mins", waStep.argument)
        assertEquals(true, waStep.requiresConfirmation)

        val cancelled = SmartActionCoordinator.resolveClarificationReply(
            pending = waPending,
            rawReply = "Nahi rehne do",
            languageMode = LanguageMode.ROMAN_URDU
        )
        assertTrue(cancelled is ClarificationResolution.Cancelled)
    }

    @Test
    fun `routine goals break down into multi-step actions without triggering on questions`() {
        val focusSteps = SmartActionCoordinator.expandSmartRoutinePlan("Focus mode on karo")
        assertNotNull(focusSteps)
        assertEquals(3, focusSteps!!.size)
        assertEquals(AutomationActionType.SET_DND, focusSteps[0].type)
        assertEquals(true, focusSteps[0].boolArg)
        assertEquals(AutomationActionType.SET_VOLUME, focusSteps[1].type)
        assertEquals(0, focusSteps[1].numericArg)
        assertEquals(AutomationActionType.SET_TIMER, focusSteps[2].type)
        assertEquals(1500, focusSteps[2].numericArg)

        val sleepSteps = SmartActionCoordinator.expandSmartRoutinePlan("Sleep mode start karo")
        assertNotNull(sleepSteps)
        assertEquals(3, sleepSteps!!.size)
        assertEquals(AutomationActionType.SET_TORCH, sleepSteps[0].type)
        assertEquals(false, sleepSteps[0].boolArg)
        assertEquals(AutomationActionType.SET_DND, sleepSteps[1].type)
        assertEquals(AutomationActionType.SET_BRIGHTNESS, sleepSteps[2].type)
        assertEquals(15, sleepSteps[2].numericArg)

        assertNull(SmartActionCoordinator.expandSmartRoutinePlan("What is focus mode?"))
    }

    @Test
    fun `honest failure report explains completed step exact error skipped steps and relevant tip`() {
        val partialFailureSummary = AutomationRunSummary(
            completedSteps = 1,
            totalSteps = 3,
            outputMessages = listOf(
                "Flashlight turned OFF.",
                "Allow Modify System Settings to adjust screen brightness."
            ),
            stoppedEarly = true,
            failedStepDescription = "Dim screen brightness to 15%",
            failureReason = "Allow Modify System Settings to adjust screen brightness.",
            cancelledByUser = false,
            skippedStepsCount = 1
        )
        val report = SmartActionReportFormatter.formatSummaryReply(
            summary = partialFailureSummary,
            telemetry = DeviceTelemetryState(batteryPercent = 65),
            isOnline = true
        )
        assertTrue(report.contains("Completed 1 of 3 steps"))
        assertTrue(report.contains("Flashlight turned OFF"))
        assertTrue(report.contains("Action failed (Dim screen brightness to 15%)"))
        assertTrue(report.contains("skipped 1 remaining step(s)"))
        assertTrue(report.contains("Modify System Settings"))

        val cancelledSummary = AutomationRunSummary(
            completedSteps = 0,
            totalSteps = 1,
            outputMessages = listOf("Cancelled before \"Prepare WhatsApp draft: \\\"Hi\\\"\".") ,
            stoppedEarly = true,
            cancelledByUser = true,
            skippedStepsCount = 0
        )
        val cancelReport = SmartActionReportFormatter.formatSummaryReply(
            summary = cancelledSummary,
            telemetry = DeviceTelemetryState(batteryPercent = 80),
            isOnline = true
        )
        assertTrue(cancelReport.contains("Cancelled before"))
        assertFalseOrNullSuggestion(cancelReport)
    }

    private fun assertFalseOrNullSuggestion(report: String) {
        assertEquals(-1, report.indexOf("Suggestion:"))
    }

    @Test
    fun `suggestions trigger only on genuine low battery low storage offline or permission issues`() {
        val normalHealth = AutomationRunSummary(
            completedSteps = 1,
            totalSteps = 1,
            outputMessages = listOf("Battery: 82% • On battery\nStorage: 24.0 GB free of 128.0 GB\nNetwork: Wi-Fi (Online)"),
            stoppedEarly = false
        )
        assertNull(
            SmartSuggestionAdvisor.suggest(
                summary = normalHealth,
                telemetry = DeviceTelemetryState(batteryPercent = 82, freeStorageGb = 24.0, totalStorageGb = 128.0),
                isOnline = true
            )
        )

        val lowBatteryTip = SmartSuggestionAdvisor.suggest(
            summary = normalHealth,
            telemetry = DeviceTelemetryState(batteryPercent = 14, isBatteryCharging = false, freeStorageGb = 24.0, totalStorageGb = 128.0),
            isOnline = true
        )
        assertNotNull(lowBatteryTip)
        assertTrue(lowBatteryTip!!.contains("14%"))

        val offlineTip = SmartSuggestionAdvisor.suggest(
            summary = AutomationRunSummary(
                completedSteps = 0,
                totalSteps = 1,
                outputMessages = listOf("Network unavailable"),
                stoppedEarly = true,
                failedStepDescription = "Search YouTube for \"Naat\"",
                failureReason = "Internet offline"
            ),
            telemetry = DeviceTelemetryState(),
            isOnline = false
        )
        assertNotNull(offlineTip)
        assertTrue(offlineTip!!.contains("offline", ignoreCase = true))
    }

    @Test
    fun `gemini structured planner parser supports needsClarification payload cleanly`() {
        val repo = KhizrAiRepository()
        val clarifyJson = """
            {
              "shouldAutomate": false,
              "needsClarification": true,
              "clarificationQuestion": "Which contact number should KHIZR open in the dialer?",
              "clarifyingActionType": "DIAL_NUMBER_DRAFT",
              "steps": []
            }
        """.trimIndent()
        val result = repo.parseStructuredPlannerResult(clarifyJson)
        assertTrue(result.steps.isEmpty())
        assertEquals("Which contact number should KHIZR open in the dialer?", result.clarificationQuestion)
        assertEquals(AutomationActionType.DIAL_NUMBER_DRAFT, result.clarifyingActionType)
    }
}
