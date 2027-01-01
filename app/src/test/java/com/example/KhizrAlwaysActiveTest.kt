package com.example

import com.example.model.LanguageMode
import com.example.smart.AutomationActionType
import com.example.smart.KhizrAppCommandEngine
import com.example.voice.AlwaysActiveGreetingPolicy
import com.example.voice.BootAction
import com.example.voice.KhizrAlwaysActivePolicy
import com.example.voice.KhizrBatteryOemHelper
import com.example.voice.KhizrSpeechRecognizer
import com.example.voice.TrailingCommandCompleteness
import com.example.voice.UnlockAction
import com.example.voice.VoiceConfirmationDecision
import com.example.voice.VoiceConfirmationMatcher
import com.example.voice.WakeRecognizerBackoffController
import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM verification tests for KHIZR's Always Active Personal Voice Assistant policies:
 * 1. Boot policy across Android API <34 vs 34/35/36+
 * 2. Device unlock resume rules (paused vs active vs foreground UI)
 * 3. Network offline backoff & reconnect greeting announcement
 * 4. Complete wake-word + command extraction & trilingual voice confirmation
 * 5. Consequential action confirmation gating & multilingual TTS normalization
 */
class KhizrAlwaysActiveTest {

    @Test
    fun `boot policy never starts without explicit user opt-in and mic permission`() {
        assertEquals(
            BootAction.DO_NOTHING,
            KhizrAlwaysActivePolicy.decideBootAction(
                sdkInt = 31,
                alwaysActiveOptIn = false,
                hasMicPermission = true
            )
        )
        assertEquals(
            BootAction.DO_NOTHING,
            KhizrAlwaysActivePolicy.decideBootAction(
                sdkInt = 35,
                alwaysActiveOptIn = true,
                hasMicPermission = false
            )
        )
    }

    @Test
    fun `boot policy enforces Android 14 plus microphone FGS restriction safely`() {
        assertEquals(
            BootAction.START_MICROPHONE_FGS,
            KhizrAlwaysActivePolicy.decideBootAction(
                sdkInt = 33,
                alwaysActiveOptIn = true,
                hasMicPermission = true
            )
        )
        assertEquals(
            BootAction.POST_STANDBY_NOTIFICATION,
            KhizrAlwaysActivePolicy.decideBootAction(
                sdkInt = 34,
                alwaysActiveOptIn = true,
                hasMicPermission = true
            )
        )
        assertEquals(
            BootAction.POST_STANDBY_NOTIFICATION,
            KhizrAlwaysActivePolicy.decideBootAction(
                sdkInt = 36,
                alwaysActiveOptIn = true,
                hasMicPermission = true
            )
        )
    }

    @Test
    fun `unlock policy respects pause state and foreground eligibility`() {
        // Immediate pause must prevent unlock from re-activating mic
        assertEquals(
            UnlockAction.DO_NOTHING,
            KhizrAlwaysActivePolicy.decideUnlockAction(
                sdkInt = 35,
                alwaysActiveOptIn = true,
                hasMicPermission = true,
                isUserPaused = true,
                isServiceRunning = true,
                hasForegroundUi = true
            )
        )

        // Running service resumes listening and triggers greeting check on unlock
        assertEquals(
            UnlockAction.RESUME_SERVICE_AND_GREET,
            KhizrAlwaysActivePolicy.decideUnlockAction(
                sdkInt = 35,
                alwaysActiveOptIn = true,
                hasMicPermission = true,
                isUserPaused = false,
                isServiceRunning = true,
                hasForegroundUi = false
            )
        )

        // Android 15 background unlock without running FGS falls back to interactive notification
        assertEquals(
            UnlockAction.POST_STANDBY_NOTIFICATION,
            KhizrAlwaysActivePolicy.decideUnlockAction(
                sdkInt = 35,
                alwaysActiveOptIn = true,
                hasMicPermission = true,
                isUserPaused = false,
                isServiceRunning = false,
                hasForegroundUi = false
            )
        )

        // Foreground UI present allows direct service launch & greeting
        assertEquals(
            UnlockAction.RESUME_SERVICE_AND_GREET,
            KhizrAlwaysActivePolicy.decideUnlockAction(
                sdkInt = 35,
                alwaysActiveOptIn = true,
                hasMicPermission = true,
                isUserPaused = false,
                isServiceRunning = false,
                hasForegroundUi = true
            )
        )
    }

    @Test
    fun `greeting policy matches exact Urdu Roman phrase and obeys network reconnect rules`() {
        assertEquals(
            "Hello Sir! Main KHIZR hoon. Main active hoon. Batayein, kya hukm hai?",
            KhizrAlwaysActivePolicy.VOICE_GREETING_MESSAGE
        )

        val policy = AlwaysActiveGreetingPolicy(cooldownMs = 60_000L)

        // Offline must wait until internet reconnects
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = false,
                isUserPaused = false,
                nowMs = 1_000L
            )
        )

        // Paused or greeting-disabled must stay silent
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = false,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 1_000L
            )
        )
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = true,
                nowMs = 1_000L
            )
        )

        // Internet arrives -> announce once
        assertTrue(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 2_000L
            )
        )
        policy.recordGreetingSpoken(2_000L)

        // Immediate repeat while online is suppressed
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 10_000L
            )
        )

        // Brief Wi-Fi drop inside cooldown suppresses spam
        policy.markOffline(20_000L)
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 25_000L
            )
        )

        // Genuine reconnect after cooldown restores greeting
        assertTrue(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 90_000L
            )
        )
    }

    @Test
    fun `battery backoff suspends offline loops and backs off exponentially on hard errors`() {
        val backoff = WakeRecognizerBackoffController()

        // Offline -> null (sleep until connectivity returns)
        assertNull(backoff.nextDelayMs(isOnline = false, hardError = false))
        assertNull(backoff.nextDelayMs(isOnline = false, hardError = true))

        // Hard errors escalate delay cleanly
        assertEquals(700L, backoff.nextDelayMs(isOnline = true, hardError = true))
        assertEquals(1_500L, backoff.nextDelayMs(isOnline = true, hardError = true))
        assertEquals(3_000L, backoff.nextDelayMs(isOnline = true, hardError = true))
        assertEquals(5_000L, backoff.nextDelayMs(isOnline = true, hardError = true))
        assertEquals(5_000L, backoff.nextDelayMs(isOnline = true, hardError = true))

        // Successful cycle resets backoff
        backoff.recordSuccess()
        assertEquals(220L, backoff.nextDelayMs(isOnline = true, hardError = false))
    }

    @Test
    fun `wake word and complete command recognition covers English Roman Urdu and Urdu`() {
        // Wake word alone triggers active follow-up command listening (empty trailing command)
        val wakeOnly = WakeWordMatcher.match("Hey KHIZR")
        assertTrue(wakeOnly.triggered)
        assertEquals("", wakeOnly.trailingCommand)

        // Full spoken command in same breath
        val fullEnglish = WakeWordMatcher.match("Hey Khizar, send a WhatsApp message saying I am reaching in 10 minutes")
        assertTrue(fullEnglish.triggered)
        assertEquals("send a WhatsApp message saying I am reaching in 10 minutes", fullEnglish.trailingCommand)

        // Roman Urdu + Urdu variations
        val romanWake = WakeWordMatcher.match("Suno Khizr aaj ka schedule note mein save kar do")
        assertTrue(romanWake.triggered)
        assertEquals("aaj ka schedule note mein save kar do", romanWake.trailingCommand)

        val urduWake = WakeWordMatcher.match("ہیلو خضر آج کا موسم بتائیں")
        assertTrue(urduWake.triggered)
        assertEquals("آج کا موسم بتائیں", urduWake.trailingCommand)

        // Stripping wake phrase from Phase 2 command buffer preserves complete intent text
        val stripped = KhizrAlwaysActivePolicy.stripLeadingWakePhrase("Hey KHIZR turn on flashlight")
        assertEquals("turn on flashlight", stripped)
    }

    @Test
    fun `consequential actions require confirmation and support trilingual voice approval`() {
        // WhatsApp draft command requires confirmation
        val plan = KhizrAppCommandEngine.parseAutomationPlan("send whatsapp message Hello Sir")
        assertNotNull(plan)
        assertTrue(plan!!.any { it.type == AutomationActionType.COMPOSE_WHATSAPP && it.requiresConfirmation })

        // Local safe status check runs without intrusive confirmation
        val statusPlan = KhizrAppCommandEngine.parseAutomationPlan("check battery and storage status")
        assertNotNull(statusPlan)
        assertFalse(statusPlan!!.first().requiresConfirmation)

        // Trilingual spoken confirmation matching
        assertEquals(VoiceConfirmationDecision.APPROVED, VoiceConfirmationMatcher.evaluate("Yes, confirm"))
        assertEquals(VoiceConfirmationDecision.APPROVED, VoiceConfirmationMatcher.evaluate("Haan ji kar do"))
        assertEquals(VoiceConfirmationDecision.APPROVED, VoiceConfirmationMatcher.evaluate("ہاں کر دو"))

        assertEquals(VoiceConfirmationDecision.REJECTED, VoiceConfirmationMatcher.evaluate("No, cancel that"))
        assertEquals(VoiceConfirmationDecision.REJECTED, VoiceConfirmationMatcher.evaluate("Nahi mat karo"))
        assertEquals(VoiceConfirmationDecision.REJECTED, VoiceConfirmationMatcher.evaluate("نہیں منسوخ کر دو"))

        assertEquals(VoiceConfirmationDecision.UNCLEAR, VoiceConfirmationMatcher.evaluate("maybe later"))
    }

    @Test
    fun `speech transcript normalization fixes brand homophones across languages`() {
        assertEquals(
            "KHIZR what is the battery status",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "khizar what is the battery status",
                LanguageMode.AUTO
            )
        )
        assertEquals(
            "Assalam-o-Alaikum KHIZR",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "Assalam-o-Alaikum kidhar",
                LanguageMode.ROMAN_URDU
            )
        )
        assertEquals(
            "ہیلو خِضر",
            KhizrSpeechRecognizer.normalizeRecognizedTranscript(
                "ہیلو khizar",
                LanguageMode.URDU
            )
        )
    }

    @Test
    fun `android 14 to 16 unlock and greeting activation reset behave deterministically`() {
        // Android 14 (34), 15 (35), 16 (36) background unlock posts interactive standby notification if stopped
        for (api in 34..36) {
            assertEquals(
                UnlockAction.POST_STANDBY_NOTIFICATION,
                KhizrAlwaysActivePolicy.decideUnlockAction(
                    sdkInt = api,
                    alwaysActiveOptIn = true,
                    hasMicPermission = true,
                    isUserPaused = false,
                    isServiceRunning = false,
                    hasForegroundUi = false
                )
            )
        }

        // User-initiated opt-in clears cooldown so greeting announces immediately after pause/stop restart
        val policy = AlwaysActiveGreetingPolicy(cooldownMs = 90_000L)
        assertTrue(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 5_000L
            )
        )
        policy.recordGreetingSpoken(5_000L)
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 15_000L
            )
        )
        policy.resetForActivation(clearCooldown = true)
        assertTrue(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 15_000L
            )
        )
    }

    @Test
    fun `complete command wake extraction avoids false triggers and handles punctuation`() {
        val casualMention = WakeWordMatcher.match("What does the word khizr mean in history")
        assertFalse(casualMention.triggered)

        val punctuatedWake = WakeWordMatcher.match("Hey KHIZR, please open YouTube and search lo-fi beats.")
        assertTrue(punctuatedWake.triggered)
        assertEquals("please open YouTube and search lo-fi beats.", punctuatedWake.trailingCommand)
    }

    @Test
    fun `quiet hours suppress unlock greeting in overnight and daytime windows`() {
        // Overnight 22:00 - 07:00
        assertTrue(KhizrAlwaysActivePolicy.isWithinQuietHours(23, 22, 7, quietHoursEnabled = true))
        assertTrue(KhizrAlwaysActivePolicy.isWithinQuietHours(0, 22, 7, quietHoursEnabled = true))
        assertTrue(KhizrAlwaysActivePolicy.isWithinQuietHours(6, 22, 7, quietHoursEnabled = true))
        assertFalse(KhizrAlwaysActivePolicy.isWithinQuietHours(7, 22, 7, quietHoursEnabled = true))
        assertFalse(KhizrAlwaysActivePolicy.isWithinQuietHours(15, 22, 7, quietHoursEnabled = true))

        // Daytime 13:00 - 15:00
        assertTrue(KhizrAlwaysActivePolicy.isWithinQuietHours(13, 13, 15, quietHoursEnabled = true))
        assertTrue(KhizrAlwaysActivePolicy.isWithinQuietHours(14, 13, 15, quietHoursEnabled = true))
        assertFalse(KhizrAlwaysActivePolicy.isWithinQuietHours(15, 13, 15, quietHoursEnabled = true))

        // Equal start/end or disabled never blocks
        assertFalse(KhizrAlwaysActivePolicy.isWithinQuietHours(0, 0, 0, quietHoursEnabled = true))
        assertFalse(KhizrAlwaysActivePolicy.isWithinQuietHours(23, 22, 7, quietHoursEnabled = false))

        assertEquals("22:00 – 07:00", KhizrAlwaysActivePolicy.formatHourWindow(22, 7))

        val policy = AlwaysActiveGreetingPolicy(cooldownMs = 90_000L)
        assertFalse(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 10_000L,
                inQuietHours = true
            )
        )
        assertTrue(
            policy.shouldAnnounceGreeting(
                alwaysActiveEnabled = true,
                greetingEnabled = true,
                hasMicPermission = true,
                isOnline = true,
                isUserPaused = false,
                nowMs = 10_000L,
                inQuietHours = false
            )
        )
    }

    @Test
    fun `partial trailing command guard prevents premature Gemini submission`() {
        assertEquals(TrailingCommandCompleteness.EMPTY, KhizrAlwaysActivePolicy.evaluateTrailingCommand(""))
        assertEquals(TrailingCommandCompleteness.EMPTY, KhizrAlwaysActivePolicy.evaluateTrailingCommand("..."))

        // Dangling incomplete fragments hand off to full command listening
        assertEquals(
            TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("open")
        )
        assertEquals(
            TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("search")
        )
        assertEquals(
            TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("please")
        )
        assertEquals(
            TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("a")
        )
        assertEquals(
            TrailingCommandCompleteness.INCOMPLETE_FRAGMENT,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("open for")
        )

        // Complete trailing commands dispatch directly
        assertEquals(
            TrailingCommandCompleteness.COMPLETE,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("open YouTube")
        )
        assertEquals(
            TrailingCommandCompleteness.COMPLETE,
            KhizrAlwaysActivePolicy.evaluateTrailingCommand("check battery")
        )
    }

    @Test
    fun `oem battery background guidance adapts across device manufacturers`() {
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("Xiaomi").contains("HyperOS"))
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("Samsung").contains("Sleeping apps"))
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("OnePlus").contains("OxygenOS"))
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("Vivo").contains("High background"))
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("Huawei").contains("EMUI"))
        assertTrue(KhizrBatteryOemHelper.oemBackgroundGuidance("Google").contains("Unrestricted"))
    }

    @Test
    fun `phase 3 background service health summaries and failure tracking stay truthful`() {
        val stopped = com.example.voice.BackgroundServiceHealth(isRunning = false)
        assertEquals("Background standby stopped", stopped.statusSummary())

        val paused = com.example.voice.BackgroundServiceHealth(isRunning = true, isPaused = true, isOnline = true)
        assertEquals("Paused by user (microphone off)", paused.statusSummary())

        val offline = com.example.voice.BackgroundServiceHealth(isRunning = true, isPaused = false, isOnline = false)
        assertEquals("Waiting for internet reconnection", offline.statusSummary())

        val screenOff = com.example.voice.BackgroundServiceHealth(
            isRunning = true, isPaused = false, isOnline = true, isScreenInteractive = false
        )
        assertEquals("Screen off — paused until unlock", screenOff.statusSummary())

        val recovering = com.example.voice.BackgroundServiceHealth(
            isRunning = true,
            isPaused = false,
            isOnline = true,
            isScreenInteractive = true,
            isRecovering = true,
            consecutiveHardErrors = 2,
            recoveryAttempts = 3,
            lastRecoveryReason = "watchdog"
        )
        assertTrue(recovering.statusSummary().contains("watchdog"))

        val healthy = com.example.voice.BackgroundServiceHealth(
            isRunning = true, isPaused = false, isOnline = true, isScreenInteractive = true
        )
        assertEquals("Listening smoothly in standby", healthy.statusSummary())

        val backoff = WakeRecognizerBackoffController()
        assertEquals(0, backoff.failureCount)
        backoff.nextDelayMs(isOnline = true, hardError = true)
        backoff.nextDelayMs(isOnline = true, hardError = true)
        assertEquals(2, backoff.failureCount)
        backoff.recordSuccess()
        assertEquals(0, backoff.failureCount)
    }

    @Test
    fun `phase 3 connectivity offline duration and ready watchdog bounds are valid`() {
        val offlineSnap = com.example.core.KhizrConnectivitySnapshot(
            isOnline = false,
            networkLabel = "Offline",
            lastChangedAtMs = 1_000L,
            offlineSinceMs = 1_000L
        )
        assertEquals(4_000L, offlineSnap.offlineDurationMs(nowMs = 5_000L))

        val onlineSnap = offlineSnap.copy(isOnline = true, networkLabel = "Wi-Fi", offlineSinceMs = 0L, reconnectCount = 2)
        assertEquals(0L, onlineSnap.offlineDurationMs(nowMs = 5_000L))
        assertEquals(2, onlineSnap.reconnectCount)

        assertTrue(com.example.voice.KhizrWakeWordService.READY_WATCHDOG_MS in 5_001L..20_000L)
    }
}
