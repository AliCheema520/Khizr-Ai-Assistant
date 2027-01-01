package com.example.smart

import com.example.intelligence.SecurityPolicyEvaluator
import com.example.model.LanguageMode
import java.util.Locale

data class PendingActionClarification(
    val actionType: AutomationActionType,
    val originalPrompt: String,
    val question: String,
    val exampleHint: String
)

sealed interface ClarificationResolution {
    data class Cancelled(val reply: String) : ClarificationResolution
    data class Resolved(val step: AutomationStep) : ClarificationResolution
    data class StillNeedsDetail(val prompt: String) : ClarificationResolution
}

data class AutomationPlannerResult(
    val steps: List<AutomationStep> = emptyList(),
    val clarificationQuestion: String? = null,
    val clarifyingActionType: AutomationActionType? = null
)

/**
 * Phase 4 — Smart Actions Coordinator:
 * 1. Understands underspecified or goal-oriented requests and clarifies missing inputs before failing.
 * 2. Breaks high-level routines (Focus / Sleep / Morning checkup) into transparent executable steps.
 * 3. Formats honest step-by-step execution reports (distinguishing success, cancellation, and failure).
 * 4. Surfaces contextual next-step suggestions ONLY when genuinely relevant (low battery, missing permissions, offline).
 */
object SmartActionCoordinator {

    private val QUESTION_GUARD = Regex(
        "(?iu)^(?:what|why|how|when|where|who|which|explain|define|kya\\s+hota|kaise\\s+kaam|kyun|matlab|کیا\\s+ہے|کیوں|کیسے)\\b"
    )

    private val CANCEL_REPLY_WORDS = setOf(
        "cancel", "nevermind", "never mind", "stop", "abort", "skip", "none",
        "nahi", "na", "mat karo", "rehne do", "chor do", "chhoro", "band karo",
        "نہیں", "منسوخ", "رہنے دو", "بند کرو"
    )

    fun expandSmartRoutinePlan(rawPrompt: String): List<AutomationStep>? {
        val clean = rawPrompt.trim()
        if (clean.isEmpty() || QUESTION_GUARD.containsMatchIn(clean)) return null
        val lower = clean.lowercase(Locale.ROOT)
        val hasActionCue = lower.contains("on") || lower.contains("start") || lower.contains("enable") ||
            lower.contains("activate") || lower.contains("run") || lower.contains("chalu") ||
            lower.contains("karo") || lower.contains("karen") || lower.contains("shuru") ||
            clean.contains("شروع") || clean.contains("چالو") || clean.contains("کرو")
        if (!hasActionCue) return null

        return when {
            lower.contains("focus mode") || lower.contains("study mode") || lower.contains("deep work") ||
                lower.contains("focus routine") -> listOf(
                AutomationStep(
                    id = 1,
                    type = AutomationActionType.SET_DND,
                    description = "Enable Do Not Disturb for focus",
                    boolArg = true
                ),
                AutomationStep(
                    id = 2,
                    type = AutomationActionType.SET_VOLUME,
                    description = "Mute media volume (0%)",
                    numericArg = 0
                ),
                AutomationStep(
                    id = 3,
                    type = AutomationActionType.SET_TIMER,
                    description = "Start 25m 0s Deep Focus timer",
                    argument = "Deep Focus",
                    numericArg = 1500
                )
            )

            lower.contains("sleep mode") || lower.contains("bedtime mode") || lower.contains("night routine") ||
                lower.contains("sone ki tayyari") -> listOf(
                AutomationStep(
                    id = 1,
                    type = AutomationActionType.SET_TORCH,
                    description = "Turn OFF flashlight",
                    boolArg = false
                ),
                AutomationStep(
                    id = 2,
                    type = AutomationActionType.SET_DND,
                    description = "Enable Do Not Disturb for sleep",
                    boolArg = true
                ),
                AutomationStep(
                    id = 3,
                    type = AutomationActionType.SET_BRIGHTNESS,
                    description = "Dim screen brightness to 15%",
                    numericArg = 15
                )
            )

            lower.contains("morning briefing") || lower.contains("morning routine") ||
                lower.contains("subah ki tayyari") -> listOf(
                AutomationStep(
                    id = 1,
                    type = AutomationActionType.CHECK_DEVICE_STATUS,
                    description = "Check live battery, storage & network status"
                ),
                AutomationStep(
                    id = 2,
                    type = AutomationActionType.SET_DND,
                    description = "Disable Do Not Disturb",
                    boolArg = false
                ),
                AutomationStep(
                    id = 3,
                    type = AutomationActionType.SET_BRIGHTNESS,
                    description = "Set daytime brightness to 70%",
                    numericArg = 70
                )
            )

            lower.contains("phone checkup") || lower.contains("system diagnostic") ||
                lower.contains("health check") -> listOf(
                AutomationStep(
                    id = 1,
                    type = AutomationActionType.CHECK_DEVICE_STATUS,
                    description = "Check live battery, storage & network status"
                )
            )

            else -> null
        }
    }

    /**
     * Detects actionable user intents that are missing a critical required argument
     * (e.g. "Set an alarm" without a time, "Send WhatsApp message" without content,
     * "Call someone" without a phone number) so KHIZR asks clearly instead of guessing.
     */
    fun detectUnderspecifiedAction(
        rawPrompt: String,
        languageMode: LanguageMode
    ): PendingActionClarification? {
        val clean = rawPrompt.trim()
        if (clean.isEmpty() || QUESTION_GUARD.containsMatchIn(clean)) return null
        val lower = clean.lowercase(Locale.ROOT)
        val hasDigits = clean.any { it.isDigit() }
        val mode = inferLanguage(languageMode, clean)

        val hasVerb = lower.contains("set") || lower.contains("lagao") || lower.contains("laga") ||
            lower.contains("start") || lower.contains("shuru") || lower.contains("add") ||
            lower.contains("schedule") || lower.contains("send") || lower.contains("bhejo") ||
            lower.contains("likho") || lower.contains("write") || lower.contains("compose") ||
            lower.contains("draft") || lower.contains("dial") || lower.contains("call") ||
            lower.contains("milao") || lower.contains("search") || lower.contains("find") ||
            lower.contains("dhundo") || lower.contains("talash") || lower.contains("kholo") ||
            lower.contains("open") || lower.contains("karo") ||
            clean.contains("لگا") || clean.contains("بھیج") || clean.contains("لکھ") ||
            clean.contains("ملا") || clean.contains("سرچ") || clean.contains("کھول") ||
            clean.contains("شامل")
        if (!hasVerb) return null

        // 1. Alarm missing time
        if ((lower.contains("alarm") || clean.contains("الارم")) && !hasDigits) {
            return PendingActionClarification(
                actionType = AutomationActionType.SET_ALARM,
                originalPrompt = clean,
                question = when (mode) {
                    LanguageMode.URDU -> "آپ کس وقت کا الارم سیٹ کرنا چاہتے ہیں؟ (مثال: صبح 6:30 یا 7:00 PM)"
                    LanguageMode.ROMAN_URDU -> "Kis waqt ka alarm set karoon? (Maslan: Subah 6:30 ya 7:00 PM)"
                    else -> "What time should I set the alarm for? (For example: 6:30 AM or 21:00)"
                },
                exampleHint = "6:30 AM"
            )
        }

        // 2. Timer missing duration
        if ((lower.contains("timer") || lower.contains("countdown") || clean.contains("ٹائمر")) && !hasDigits) {
            return PendingActionClarification(
                actionType = AutomationActionType.SET_TIMER,
                originalPrompt = clean,
                question = when (mode) {
                    LanguageMode.URDU -> "ٹائمر کتنے منٹ یا سیکنڈ کا لگانا ہے؟ (مثال: 5 منٹ یا 30 سیکنڈ)"
                    LanguageMode.ROMAN_URDU -> "Timer kitne minute ya second ka lagaoon? (Maslan: 5 minutes ya 30 seconds)"
                    else -> "How long should I set the timer for? (For example: 5 minutes or 30 seconds)"
                },
                exampleHint = "5 minutes"
            )
        }

        // 3. Dial / call missing phone number AND no contact name (bare "call karo" / "dial number")
        val bareCallWords = setOf(
            "call", "dial", "milao", "karo", "karen", "kro", "phone", "number", "kisi", "ko", "please",
            "کال", "ملاؤ", "نمبر"
        )
        val nonCallTokens = lower.split(Regex("[\\s,.:;!?]+")).filter { it.isNotBlank() && it !in bareCallWords }
        if ((lower.contains("dial") || lower.contains("call") || lower.contains("milao") || clean.contains("ملا")) &&
            clean.count { it.isDigit() } < 3 &&
            nonCallTokens.isEmpty() &&
            !lower.contains("on-call") && !lower.contains("api call") && !lower.contains("video call app")
        ) {
            return PendingActionClarification(
                actionType = AutomationActionType.DIAL_NUMBER_DRAFT,
                originalPrompt = clean,
                question = when (mode) {
                    LanguageMode.URDU -> "ڈائلر میں کون سا فون نمبر یا رابطہ کھولوں؟"
                    LanguageMode.ROMAN_URDU -> "Kis contact ya phone number ko call karni hai?"
                    else -> "Which contact name or phone number would you like me to open in the dialer?"
                },
                exampleHint = "Ali or 03001234567"
            )
        }

        // 4. WhatsApp draft missing message body
        if (lower.contains("whatsapp") || clean.contains("واٹس")) {
            val bareWaTokens = setOf(
                "whatsapp", "wa", "par", "pe", "mein", "me", "on", "message", "msg", "text",
                "send", "draft", "compose", "write", "likho", "bhejo", "karo", "a", "an", "to",
                "واٹس", "ایپ", "پر", "پیغام", "بھیجو", "لکھو", "کرو"
            )
            val remainingTokens = lower.split(Regex("[\\s,.:;!?]+"))
                .filter { it.isNotBlank() && it !in bareWaTokens }
            if (remainingTokens.isEmpty()) {
                return PendingActionClarification(
                    actionType = AutomationActionType.COMPOSE_WHATSAPP,
                    originalPrompt = clean,
                    question = when (mode) {
                        LanguageMode.URDU -> "واٹس ایپ کے لیے کیا پیغام تیار کروں؟"
                        LanguageMode.ROMAN_URDU -> "WhatsApp par kya message draft karoon?"
                        else -> "What message would you like me to prepare in WhatsApp?"
                    },
                    exampleHint = "Assalam-o-Alaikum, I am on my way"
                )
            }
        }

        // 5. SMS draft missing message body
        if (lower.contains("sms") || lower.contains("text message")) {
            val bareSmsTokens = setOf(
                "sms", "text", "message", "send", "draft", "compose", "write",
                "likho", "bhejo", "karo", "a", "an", "to", "par", "pe"
            )
            val remainingTokens = lower.split(Regex("[\\s,.:;!?]+"))
                .filter { it.isNotBlank() && it !in bareSmsTokens }
            if (remainingTokens.isEmpty()) {
                return PendingActionClarification(
                    actionType = AutomationActionType.COMPOSE_SMS,
                    originalPrompt = clean,
                    question = when (mode) {
                        LanguageMode.URDU -> "ایس ایم ایس میں کیا پیغام لکھوں؟"
                        LanguageMode.ROMAN_URDU -> "SMS mein kya message likhoon?"
                        else -> "What SMS message should I prepare for you?"
                    },
                    exampleHint = "Reaching in 10 minutes"
                )
            }
        }

        // 6. Email draft missing message body
        if (lower.contains("email") || lower.contains("e-mail") || lower.contains("gmail")) {
            val bareEmailTokens = setOf(
                "email", "e-mail", "gmail", "send", "draft", "compose", "write",
                "likho", "bhejo", "karo", "a", "an", "to", "par", "pe"
            )
            val remainingTokens = lower.split(Regex("[\\s,.:;!?]+"))
                .filter { it.isNotBlank() && it !in bareEmailTokens }
            if (remainingTokens.isEmpty()) {
                return PendingActionClarification(
                    actionType = AutomationActionType.COMPOSE_EMAIL,
                    originalPrompt = clean,
                    question = when (mode) {
                        LanguageMode.URDU -> "ای میل کے لیے کیا پیغام لکھوں؟"
                        LanguageMode.ROMAN_URDU -> "Email mein kya likhna hai?"
                        else -> "What text should I put in your Email draft?"
                    },
                    exampleHint = "Please find today's update attached."
                )
            }
        }

        // 7. Calendar reminder missing title
        if (lower.contains("calendar") || lower.contains("reminder") || clean.contains("کیلنڈر")) {
            val bareCalTokens = setOf(
                "calendar", "reminder", "event", "meeting", "add", "set", "save", "schedule",
                "par", "pe", "mein", "me", "on", "a", "an", "ka", "ki", "karo", "karen",
                "کیلنڈر", "ریمائنڈر", "ایونٹ", "میں", "پر", "شامل", "کرو"
            )
            val remainingTokens = lower.split(Regex("[\\s,.:;!?]+"))
                .filter { it.isNotBlank() && it !in bareCalTokens }
            if (remainingTokens.isEmpty()) {
                return PendingActionClarification(
                    actionType = AutomationActionType.ADD_CALENDAR_EVENT,
                    originalPrompt = clean,
                    question = when (mode) {
                        LanguageMode.URDU -> "کیلنڈر ریمائنڈر کا عنوان کیا رکھوں؟"
                        LanguageMode.ROMAN_URDU -> "Calendar reminder kis kaam ka add karoon?"
                        else -> "What title should I add to your Calendar reminder?"
                    },
                    exampleHint = "Project review at 4 PM"
                )
            }
        }

        // 8. Scoped search missing query
        if ((lower.contains("youtube") || lower.contains("maps") || lower.contains("play store") || lower.contains("spotify")) &&
            (lower.contains("search") || lower.contains("find") || lower.contains("dhundo") || lower.contains("talash") || clean.contains("سرچ"))
        ) {
            val bareSearchTokens = setOf(
                "youtube", "yt", "maps", "google", "play", "store", "playstore", "spotify",
                "search", "find", "dhundo", "talash", "par", "pe", "mein", "me", "on", "in", "for",
                "karo", "karen", "kr", "do", "سرچ", "کرو"
            )
            val remainingTokens = lower.split(Regex("[\\s,.:;!?]+"))
                .filter { it.isNotBlank() && it !in bareSearchTokens }
            if (remainingTokens.isEmpty()) {
                val action = when {
                    lower.contains("youtube") -> AutomationActionType.SEARCH_YOUTUBE
                    lower.contains("maps") -> AutomationActionType.SEARCH_MAPS
                    lower.contains("play") -> AutomationActionType.SEARCH_PLAY_STORE
                    else -> AutomationActionType.SEARCH_MUSIC
                }
                return PendingActionClarification(
                    actionType = action,
                    originalPrompt = clean,
                    question = when (mode) {
                        LanguageMode.URDU -> "آپ کیا سرچ کرنا چاہتے ہیں؟"
                        LanguageMode.ROMAN_URDU -> "Aap kya search karna chahte hain?"
                        else -> "What would you like me to search for?"
                    },
                    exampleHint = "Coke Studio"
                )
            }
        }

        return null
    }

    fun resolveClarificationReply(
        pending: PendingActionClarification,
        rawReply: String,
        languageMode: LanguageMode
    ): ClarificationResolution {
        val reply = rawReply.trim().trimEnd('.', '!', '?', '۔')
        val lower = reply.lowercase(Locale.ROOT)
        val mode = inferLanguage(languageMode, reply.ifBlank { pending.originalPrompt })

        if (reply.isEmpty()) {
            return ClarificationResolution.StillNeedsDetail(pending.question)
        }

        val replyTokens = lower.split(Regex("[\\s,.;:!?]+")).filter { it.isNotBlank() }
        val isCancelReply = lower in CANCEL_REPLY_WORDS ||
            CANCEL_REPLY_WORDS.any { token -> token.length >= 4 && (lower == token || (token.contains(' ') && lower.contains(token))) } ||
            replyTokens.any { it in CANCEL_REPLY_WORDS }
        if (isCancelReply) {
            val msg = when (mode) {
                LanguageMode.URDU -> "ٹھیک ہے، یہ عمل منسوخ کر دیا گیا ہے۔"
                LanguageMode.ROMAN_URDU -> "Theek hai, yeh action cancel kar diya hai."
                else -> "Okay, cancelled that action."
            }
            return ClarificationResolution.Cancelled(msg)
        }

        val step: AutomationStep? = when (pending.actionType) {
            AutomationActionType.SET_ALARM -> {
                KhizrAppCommandEngine.parseAutomationPlan("$reply alarm lagao")?.firstOrNull()
                    ?: run {
                        val bareHour = Regex("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$").find(lower)
                        val hRaw = bareHour?.groupValues?.getOrNull(1)?.toIntOrNull()
                        val mRaw = bareHour?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                        val mer = bareHour?.groupValues?.getOrNull(3).orEmpty()
                        if (hRaw != null && hRaw in 0..23) {
                            var h = hRaw
                            if (mer == "pm" && h in 1..11) h += 12
                            if (mer == "am" && h == 12) h = 0
                            val formatted = String.format(Locale.US, "%02d:%02d", h, mRaw.coerceIn(0, 59))
                            AutomationStep(
                                id = 1,
                                type = AutomationActionType.SET_ALARM,
                                description = "Set alarm for $formatted (KHIZR Alarm)",
                                argument = "KHIZR Alarm",
                                numericArg = h * 100 + mRaw.coerceIn(0, 59)
                            )
                        } else null
                    }
            }

            AutomationActionType.SET_TIMER -> {
                KhizrAppCommandEngine.parseAutomationPlan("$reply timer lagao")?.firstOrNull()
                    ?: reply.toIntOrNull()?.takeIf { it in 1..1440 }?.let { mins ->
                        AutomationStep(
                            id = 1,
                            type = AutomationActionType.SET_TIMER,
                            description = "Start ${mins}m 0s timer",
                            argument = "KHIZR Timer",
                            numericArg = mins * 60
                        )
                    }
            }

            AutomationActionType.DIAL_NUMBER_DRAFT -> {
                val digitsOnly = reply.filter { it.isDigit() || it == '+' }
                if (digitsOnly.count { it.isDigit() } >= 3) {
                    AutomationStep(
                        id = 1,
                        type = AutomationActionType.DIAL_NUMBER_DRAFT,
                        description = "Open Dialer for $digitsOnly",
                        argument = digitsOnly,
                        requiresConfirmation = true
                    )
                } else null
            }

            AutomationActionType.COMPOSE_WHATSAPP -> AutomationStep(
                id = 1,
                type = AutomationActionType.COMPOSE_WHATSAPP,
                description = "Prepare WhatsApp draft: \"$reply\"",
                argument = reply,
                requiresConfirmation = true
            )

            AutomationActionType.COMPOSE_SMS -> AutomationStep(
                id = 1,
                type = AutomationActionType.COMPOSE_SMS,
                description = "Prepare SMS draft: \"$reply\"",
                argument = reply,
                requiresConfirmation = true
            )

            AutomationActionType.COMPOSE_EMAIL -> AutomationStep(
                id = 1,
                type = AutomationActionType.COMPOSE_EMAIL,
                description = "Prepare Email draft: \"$reply\"",
                argument = reply,
                requiresConfirmation = true
            )

            AutomationActionType.ADD_CALENDAR_EVENT -> AutomationStep(
                id = 1,
                type = AutomationActionType.ADD_CALENDAR_EVENT,
                description = "Add Calendar reminder: \"$reply\"",
                argument = reply
            )

            AutomationActionType.SAVE_NOTE -> AutomationStep(
                id = 1,
                type = AutomationActionType.SAVE_NOTE,
                description = "Save note: \"$reply\"",
                argument = reply
            )

            AutomationActionType.SAVE_TODO -> AutomationStep(
                id = 1,
                type = AutomationActionType.SAVE_TODO,
                description = "Add to To-Do list: \"$reply\"",
                argument = reply
            )

            AutomationActionType.SEARCH_YOUTUBE -> AutomationStep(
                id = 1,
                type = AutomationActionType.SEARCH_YOUTUBE,
                description = "Search YouTube for \"$reply\"",
                argument = reply
            )

            AutomationActionType.SEARCH_MAPS -> AutomationStep(
                id = 1,
                type = AutomationActionType.SEARCH_MAPS,
                description = "Search Maps for \"$reply\"",
                argument = reply
            )

            AutomationActionType.SEARCH_PLAY_STORE -> AutomationStep(
                id = 1,
                type = AutomationActionType.SEARCH_PLAY_STORE,
                description = "Search Play Store for \"$reply\"",
                argument = reply
            )

            AutomationActionType.SEARCH_MUSIC -> AutomationStep(
                id = 1,
                type = AutomationActionType.SEARCH_MUSIC,
                description = "Search music for \"$reply\"",
                argument = reply
            )

            AutomationActionType.SEARCH_WEB -> AutomationStep(
                id = 1,
                type = AutomationActionType.SEARCH_WEB,
                description = "Search Web for \"$reply\"",
                argument = reply
            )

            AutomationActionType.OPEN_APP -> AutomationStep(
                id = 1,
                type = AutomationActionType.OPEN_APP,
                description = "Open $reply",
                argument = reply
            )

            else -> AutomationStep(
                id = 1,
                type = pending.actionType,
                description = "${pending.actionType.name}: $reply",
                argument = reply,
                requiresConfirmation = SecurityPolicyEvaluator.requiresExplicitConfirmation(pending.actionType)
            )
        }

        return if (step != null) {
            ClarificationResolution.Resolved(step)
        } else {
            ClarificationResolution.StillNeedsDetail(pending.question)
        }
    }

    private fun inferLanguage(languageMode: LanguageMode, text: String): LanguageMode {
        if (languageMode != LanguageMode.AUTO) return languageMode
        if (text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }) {
            return LanguageMode.URDU
        }
        val lower = text.lowercase(Locale.ROOT)
        val romanMarkers = listOf("karo", "lagao", "bhejo", "likho", "milao", "kholo", "batao", "kaun", "kitne", "kya")
        return if (romanMarkers.any { it in lower }) LanguageMode.ROMAN_URDU else LanguageMode.ENGLISH
    }
}

object SmartSuggestionAdvisor {

    fun suggest(
        summary: AutomationRunSummary,
        telemetry: DeviceTelemetryState,
        isOnline: Boolean
    ): String? {
        val reason = summary.failureReason.orEmpty().lowercase(Locale.ROOT)
        val failedDesc = summary.failedStepDescription.orEmpty().lowercase(Locale.ROOT)

        if (reason.contains("modify system settings") || reason.contains("write_settings")) {
            return "Suggestion: Open Mobile Control > Device and tap 'Allow Modify System Settings' if you want KHIZR to change screen brightness."
        }
        if (reason.contains("do not disturb") || reason.contains("dnd")) {
            return "Suggestion: Open Mobile Control > Device and tap 'Grant DND Access' so KHIZR can toggle Do Not Disturb."
        }
        if (reason.contains("not found") && failedDesc.contains("open ")) {
            return "Suggestion: Check the exact app name in Mobile Control > Apps."
        }
        if (!isOnline && (
                reason.contains("internet") ||
                    reason.contains("network") ||
                    failedDesc.contains("search")
                )
        ) {
            return "Suggestion: You are offline; local Notes, To-Do, Flashlight, Volume, and Alarms still work without internet."
        }

        if (!summary.stoppedEarly) {
            val ranHealthCheck = summary.outputMessages.any {
                it.contains("Battery:", ignoreCase = true) && it.contains("Storage:", ignoreCase = true)
            }
            if (ranHealthCheck) {
                if (telemetry.batteryPercent in 1..20 && !telemetry.isBatteryCharging) {
                    return "Suggestion: Battery is low (${telemetry.batteryPercent}%). Consider plugging in a charger or lowering brightness."
                }
                if (telemetry.totalStorageGb > 0.0 && telemetry.freeStorageGb in 0.01..2.0) {
                    return String.format(
                        Locale.US,
                        "Suggestion: Only %.1f GB storage remains free; clearing large media files can keep Android smooth.",
                        telemetry.freeStorageGb
                    )
                }
            }
        }
        return null
    }
}

object SmartActionReportFormatter {

    fun formatSummaryReply(
        summary: AutomationRunSummary,
        telemetry: DeviceTelemetryState,
        isOnline: Boolean
    ): String {
        val lines = mutableListOf<String>()

        when {
            summary.cancelledByUser -> {
                if (summary.completedSteps > 0) {
                    lines.add("Completed ${summary.completedSteps} of ${summary.totalSteps} steps before cancellation:")
                    summary.outputMessages.forEach { msg ->
                        if (msg.isNotBlank()) lines.add("• $msg")
                    }
                } else {
                    summary.outputMessages.forEach { msg ->
                        if (msg.isNotBlank()) lines.add(msg)
                    }
                    if (lines.isEmpty()) {
                        lines.add("Action cancelled before execution.")
                    }
                }
                if (summary.skippedStepsCount > 0) {
                    lines.add("Skipped ${summary.skippedStepsCount} remaining step(s).")
                }
            }

            summary.stoppedEarly && summary.failedStepDescription != null -> {
                if (summary.totalSteps > 1) {
                    lines.add("Completed ${summary.completedSteps} of ${summary.totalSteps} steps:")
                }
                val succeededOutputs = if (summary.outputMessages.size > 1) {
                    summary.outputMessages.dropLast(1)
                } else {
                    emptyList()
                }
                succeededOutputs.forEach { msg ->
                    if (msg.isNotBlank()) lines.add("• $msg")
                }
                lines.add(
                    "Action failed (${summary.failedStepDescription}): ${summary.failureReason ?: "Execution error"}"
                )
                if (summary.skippedStepsCount > 0) {
                    lines.add("Stopped early and skipped ${summary.skippedStepsCount} remaining step(s).")
                }
            }

            !summary.stoppedEarly && summary.failedStepErrors.isNotEmpty() -> {
                lines.add("Completed ${summary.completedSteps} of ${summary.totalSteps} steps (${summary.failedStepErrors.size} step(s) failed):")
                summary.outputMessages.forEach { msg ->
                    if (msg.isNotBlank()) lines.add("• $msg")
                }
                if (summary.retriedStepsCount > 0) {
                    lines.add("Retried ${summary.retriedStepsCount} step(s) automatically.")
                }
            }

            else -> {
                if (summary.outputMessages.size == 1) {
                    lines.add(summary.outputMessages.first())
                } else if (summary.outputMessages.isNotEmpty()) {
                    lines.add("Completed ${summary.completedSteps} of ${summary.totalSteps} steps:")
                    summary.outputMessages.forEach { msg ->
                        if (msg.isNotBlank()) lines.add("• $msg")
                    }
                } else {
                    lines.add("Smart action completed.")
                }
                if (summary.retriedStepsCount > 0) {
                    lines.add("Recovered after retrying ${summary.retriedStepsCount} step(s).")
                }
            }
        }

        val tip = SmartSuggestionAdvisor.suggest(
            summary = summary,
            telemetry = telemetry,
            isOnline = isOnline
        )
        if (!tip.isNullOrBlank()) {
            lines.add(tip)
        }
        return lines.joinToString("\n")
    }
}
