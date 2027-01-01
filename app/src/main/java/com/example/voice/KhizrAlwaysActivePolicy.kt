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

enum class TrailingCommandCompleteness {
    EMPTY,
    INCOMPLETE_FRAGMENT,
    COMPLETE
}

/**
 * Pure-Kotlin rules for Android version-safe boot/unlock behavior, debounced voice greeting
 * with quiet hours, complete-command detection, battery-efficient offline backoff, and hands-free confirmation parsing.
 */
object KhizrAlwaysActivePolicy {

    const val VOICE_GREETING_MESSAGE =
        "Hello Sir! Main KHIZR hoon. Main active hoon. Batayein, kya hukm hai?"

    fun buildPersonalizedVoiceGreeting(preferredDisplayName: String?): String {
        val clean = preferredDisplayName?.trim().orEmpty()
        val addressedName = if (clean.isNotEmpty() && !clean.equals("Friend", ignoreCase = true)) {
            clean
        } else {
            "Sir"
        }
        return "Hello $addressedName! Main KHIZR hoon. Main active hoon. Batayein, kya hukm hai?"
    }

    private val danglingCommandFragments = setOf(
        "open", "launch", "start", "search", "find", "play", "send", "write", "compose",
        "email", "sms", "whatsapp", "call", "dial", "set", "set alarm", "set timer",
        "remind", "remind me", "note", "save", "check", "tell", "tell me", "please", "can you",
        "could you", "would you", "khizr", "sir", "main", "aaj", "kya", "mera", "meri",
        "mere", "mujhe", "kholo", "bhejo", "batao", "batayein", "lagao", "karo", "krdo",
        "message", "chat", "alarm", "timer", "send message", "send email", "set alarm for",
        "set timer for", "search for", "play on", "whatsapp par", "youtube par", "google par",
        "کھولو", "بھیجو", "بتائیں", "بتاؤ", "لگاؤ", "کرو", "میسج", "کال", "سرچ"
    )

    private val danglingTrailingWords = setOf(
        "for", "to", "on", "in", "at", "with", "from", "about", "and", "or",
        "ke", "ka", "ki", "ko", "par", "pe", "mein", "me", "se", "aur", "ya", "kaun",
        "کے", "کا", "کی", "کو", "پر", "میں", "سے", "اور", "یا"
    )

    fun evaluateTrailingCommand(trailingCommand: String): TrailingCommandCompleteness {
        val clean = trailingCommand.trim()
            .trimEnd('.', ',', ';', ':', '?', '!', '۔', '؟')
            .trim()
        if (clean.isEmpty()) return TrailingCommandCompleteness.EMPTY
        val normalized = clean.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        if (normalized in danglingCommandFragments) {
            return TrailingCommandCompleteness.INCOMPLETE_FRAGMENT
        }
        val words = normalized.split(" ").filter { it.isNotBlank() }
        if (words.size == 1 && words.first().length <= 2) {
            return TrailingCommandCompleteness.INCOMPLETE_FRAGMENT
        }
        // Catch short fragments ending on a preposition or connector (e.g. "open for", "ali ko", "send email to")
        val endsWithDanglingConnector = words.size <= 3 && words.last() in danglingTrailingWords
        if (endsWithDanglingConnector) {
            return TrailingCommandCompleteness.INCOMPLETE_FRAGMENT
        }
        return TrailingCommandCompleteness.COMPLETE
    }

    fun isWithinQuietHours(
        hourOfDay: Int,
        startHour: Int,
        endHour: Int,
        quietHoursEnabled: Boolean
    ): Boolean {
        if (!quietHoursEnabled) return false
        val h = hourOfDay.coerceIn(0, 23)
        val start = startHour.coerceIn(0, 23)
        val end = endHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start > end) {
            // Overnight range (e.g. 22:00 to 07:00)
            h >= start || h < end
        } else {
            // Same-day range (e.g. 13:00 to 15:00)
            h in start until end
        }
    }

    fun formatHourWindow(startHour: Int, endHour: Int): String {
        return String.format(
            Locale.US,
            "%02d:00 – %02d:00",
            startHour.coerceIn(0, 23),
            endHour.coerceIn(0, 23)
        )
    }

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
 * Prevents repetitive greeting announcements on brief Wi-Fi drops and honors quiet hours
 * while ensuring the greeting fires once per boot, device unlock, Always Active opt-in, or full reconnect.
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
        nowMs: Long,
        inQuietHours: Boolean = false
    ): Boolean {
        if (!alwaysActiveEnabled || !greetingEnabled || !hasMicPermission || !isOnline || isUserPaused || inQuietHours) {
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

    val failureCount: Int
        get() = consecutiveFailures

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
 * Pure snapshot of background wake-word service health, reconnection, and self-recovery telemetry.
 */
data class BackgroundServiceHealth(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isOnline: Boolean = false,
    val isScreenInteractive: Boolean = true,
    val isRecovering: Boolean = false,
    val consecutiveHardErrors: Int = 0,
    val recoveryAttempts: Int = 0,
    val lastRecoveryReason: String = ""
) {
    fun statusSummary(): String = when {
        !isRunning -> "Background standby stopped"
        isPaused -> "Paused by user (microphone off)"
        !isOnline -> "Waiting for internet reconnection"
        !isScreenInteractive -> "Screen off — paused until unlock"
        isRecovering && consecutiveHardErrors > 0 ->
            "Recovering listener (${lastRecoveryReason.ifBlank { "auto-retry" }})"
        else -> "Listening smoothly in standby"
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
        "kar dein",
        "ji han",
        "ji haan",
        "bilkul karo",
        "bhej do",
        "theek hai",
        "thik hai",
        "yes please",
        "confirm it",
        "کر دو",
        "کر دیں",
        "ٹھیک ہے",
        "بھیج دو"
    )

    private val rejectTokens = setOf(
        "no", "nope", "nah", "cancel", "stop", "abort", "reject", "rejected", "decline",
        "dont", "don't", "mat", "nahi", "na", "ruk", "نہیں", "مت", "منسوخ"
    )

    private val rejectPhrases = listOf(
        "mat karo",
        "nahi karo",
        "cancel kar do",
        "band karo",
        "ruk jao",
        "rehne do",
        "rehne dein",
        "chor do",
        "don't do it",
        "do not",
        "مت کرو",
        "بند کرو",
        "رہنے دو",
        "رہنے دیں"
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
