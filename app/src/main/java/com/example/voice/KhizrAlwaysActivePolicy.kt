package com.example.voice

import java.util.Locale

enum class AlwaysActivePhase(val displayLabel: String) {
    STOPPED("Off"),
    PAUSED("Paused"),
    WAITING_NETWORK("Waiting for Internet"),
    STANDBY_WAKE("Listening for \"Hey KHIZR\""),
    CAPTURING_COMMAND("Listening for Command"),
    THINKING("Processing via Gemini"),
    AWAITING_CONFIRMATION("Awaiting Confirmation"),
    SPEAKING("Speaking Reply")
}

enum class BootAction {
    DO_NOTHING,
    START_MICROPHONE_FGS,
    POST_STANDBY_NOTIFICATION
}

enum class UnlockAction {
    DO_NOTHING,
    RESUME_SERVICE_AND_GREET,
    POST_STANDBY_NOTIFICATION
}

enum class VoiceConfirmationDecision {
    APPROVED,
    REJECTED,
    UNCLEAR
}

/**
 * Pure-Kotlin rules for Android version-safe boot/unlock behavior, debounced voice greeting,
 * battery-efficient offline backoff, and hands-free confirmation parsing.
 */
object KhizrAlwaysActivePolicy {

    const val VOICE_GREETING_MESSAGE =
        "Hello Sir! Main KHIZR hoon. Main active hoon. Batayein, kya hukm hai?"

    /**
     * Android 14+ (API 34+) prohibits BOOT_COMPLETED broadcast receivers from directly
     * starting a `microphone` foreground service. Instead, KHIZR posts a visible,
     * interactive Resume notification that grants the Android 14+ notification-tap exemption.
     */
    fun decideBootAction(
        sdkInt: Int,
        alwaysActiveOptIn: Boolean,
        hasMicPermission: Boolean
    ): BootAction {
        if (!alwaysActiveOptIn || !hasMicPermission) {
            return BootAction.DO_NOTHING
        }
        return if (sdkInt < 34) {
            BootAction.START_MICROPHONE_FGS
        } else {
            BootAction.POST_STANDBY_NOTIFICATION
        }
    }

    fun decideUnlockAction(
        sdkInt: Int,
        alwaysActiveOptIn: Boolean,
        hasMicPermission: Boolean,
        isUserPaused: Boolean,
        isServiceRunning: Boolean,
        hasForegroundUi: Boolean
    ): UnlockAction {
        if (!alwaysActiveOptIn || !hasMicPermission || isUserPaused) {
            return UnlockAction.DO_NOTHING
        }
        return when {
            isServiceRunning -> UnlockAction.RESUME_SERVICE_AND_GREET
            sdkInt < 34 || hasForegroundUi -> UnlockAction.RESUME_SERVICE_AND_GREET
            else -> UnlockAction.POST_STANDBY_NOTIFICATION
        }
    }

    fun stripLeadingWakePhrase(transcript: String): String {
        val clean = transcript.trim()
        if (clean.isEmpty()) return ""
        val match = WakeWordMatcher.match(clean)
        return if (match.triggered) {
            match.trailingCommand.trim()
        } else {
            clean
        }
    }
}

/**
 * Prevents repetitive greeting announcements on brief Wi-Fi drops while ensuring
 * the greeting fires once per boot, device unlock, Always Active opt-in, or full reconnect.
 */
class AlwaysActiveGreetingPolicy(
    private val cooldownMs: Long = 90_000L
) {
    private var lastGreetedAtMs: Long = -1L
    private var greetedInCurrentActivation: Boolean = false
    private var offlineDroppedAtMs: Long = -1L

    @Synchronized
    fun resetForActivation(clearCooldown: Boolean = false) {
        greetedInCurrentActivation = false
        if (clearCooldown) {
            lastGreetedAtMs = -1L
        }
    }

    @Synchronized
    fun markOffline(nowMs: Long) {
        if (offlineDroppedAtMs < 0L) {
            offlineDroppedAtMs = nowMs
        }
        greetedInCurrentActivation = false
    }

    @Synchronized
    fun shouldAnnounceGreeting(
        alwaysActiveEnabled: Boolean,
        greetingEnabled: Boolean,
        hasMicPermission: Boolean,
        isOnline: Boolean,
        isUserPaused: Boolean,
        nowMs: Long
    ): Boolean {
        if (!alwaysActiveEnabled || !greetingEnabled || !hasMicPermission || !isOnline || isUserPaused) {
            return false
        }
        if (greetedInCurrentActivation) {
            return false
        }
        if (lastGreetedAtMs >= 0L && (nowMs - lastGreetedAtMs) < cooldownMs) {
            return false
        }
        return true
    }

    @Synchronized
    fun recordGreetingSpoken(nowMs: Long) {
        greetedInCurrentActivation = true
        lastGreetedAtMs = nowMs
        offlineDroppedAtMs = -1L
    }
}

/**
 * Battery-conscious wake-word restart cadence controller:
 * - Returns null when offline so no network speech loop wastes battery.
 * - Uses exponential backoff on repeated recognizer failures and resets cleanly on success.
 */
class WakeRecognizerBackoffController {
    private var consecutiveFailures: Int = 0

    fun recordSuccess() {
        consecutiveFailures = 0
    }

    fun nextDelayMs(isOnline: Boolean, hardError: Boolean): Long? {
        if (!isOnline) {
            return null
        }
        if (!hardError) {
            return 220L
        }
        consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
        return when (consecutiveFailures) {
            1 -> 700L
            2 -> 1_500L
            3 -> 3_000L
            else -> 5_000L
        }
    }
}

/**
 * Parses spoken confirmation answers in English, Roman Urdu, and Urdu script
 * before consequential actions execute hands-free.
 */
object VoiceConfirmationMatcher {

    private val strongApproveTokens = setOf(
        "yes", "yeah", "yep", "yup", "sure", "confirm", "confirmed", "approve", "approved",
        "proceed", "ok", "okay", "han", "haan", "ji", "bilkul", "theek", "thik",
        "ہاں", "جی", "بالکل", "ٹھیک"
    )

    private val approvePhrases = listOf(
        "go ahead",
        "do it",
        "kar do",
        "bhej do",
        "theek hai",
        "thik hai",
        "yes please",
        "confirm it",
        "کر دو",
        "بھیج دو"
    )

    private val rejectTokens = setOf(
        "no", "nope", "nah", "cancel", "stop", "abort", "reject", "rejected", "decline",
        "dont", "don't", "mat", "nahi", "na", "ruk", "نہیں", "مت", "منسوخ"
    )

    private val rejectPhrases = listOf(
        "mat karo",
        "nahi karo",
        "band karo",
        "ruk jao",
        "rehne do",
        "don't do it",
        "do not",
        "مت کرو",
        "بند کرو"
    )

    fun evaluate(transcript: String): VoiceConfirmationDecision {
        val clean = transcript.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return VoiceConfirmationDecision.UNCLEAR

        val words = clean.split(Regex("[\\s,.;:!?]+")).filter { it.isNotBlank() }
        val hasReject = rejectPhrases.any { clean.contains(it) } || words.any { it in rejectTokens }
        val hasStrongApprove = words.any { it in strongApproveTokens }
        val hasApprovePhrase = approvePhrases.any { clean.contains(it) }

        return when {
            hasReject && hasStrongApprove -> VoiceConfirmationDecision.UNCLEAR
            hasReject -> VoiceConfirmationDecision.REJECTED
            hasStrongApprove || hasApprovePhrase -> VoiceConfirmationDecision.APPROVED
            else -> VoiceConfirmationDecision.UNCLEAR
        }
    }
}
