package com.example.voice

import java.util.Locale

data class WakeWordMatchResult(
    val triggered: Boolean,
    val trailingCommand: String
)

/**
 * Pure-Kotlin phrase detector for user-controlled "Hey KHIZR" foreground listening,
 * accounting for common English, Roman Urdu, and Urdu STT variations.
 */
object WakeWordMatcher {

    private val wakeRegex = Regex(
        pattern = """(?i)\b(?:hey|hi|ok|okay|hello|sunno|suno|aey|ae)\s+(?:khizr|khizar|khizer|khezer|khidr|kidhar|khedar|kizar|khijar|hisar|hizar|caesar|scissor|kaiser|khadar)\b[,:\s\-]*""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val directWakeNames = listOf(
        "hey khizr",
        "hey khizar",
        "hey khizer",
        "hey khezer",
        "hey kizar",
        "hey kidhar",
        "ok khizr",
        "ok khizar",
        "hello khizr",
        "hello khizar",
        "اے خضر",
        "خضر سنو",
        "سنو خضر",
        "ہیلو خضر",
        "اوکے خضر",
        "خضر بھائی"
    )

    fun match(rawTranscript: String): WakeWordMatchResult {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) return WakeWordMatchResult(triggered = false, trailingCommand = "")

        val regexMatch = wakeRegex.find(trimmed)
        if (regexMatch != null) {
            val remainder = trimmed.substring(regexMatch.range.last + 1).trim()
            return WakeWordMatchResult(triggered = true, trailingCommand = remainder)
        }

        val lower = trimmed.lowercase(Locale.ROOT)
        for (phrase in directWakeNames) {
            val idx = lower.indexOf(phrase)
            if (idx >= 0) {
                val remainder = trimmed.substring(idx + phrase.length).trim().trimStart(',', ':', '-', ' ')
                return WakeWordMatchResult(triggered = true, trailingCommand = remainder)
            }
        }

        return WakeWordMatchResult(triggered = false, trailingCommand = "")
    }
}
