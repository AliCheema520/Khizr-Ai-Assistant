package com.example.personalization

import java.util.Locale

/**
 * Pure-Kotlin helper for Phase 9 (Personalization & Themes).
 * Centralizes quiet-hours math, strictly opt-in daily reminder gating, time formatting,
 * preferred-name normalization, and 9-theme portfolio status summaries.
 */
object KhizrPersonalizationHelper {

    const val EXPECTED_THEME_COUNT = 9

    fun formatHour24(hour: Int): String {
        val safe = ((hour % 24) + 24) % 24
        return String.format(Locale.US, "%02d:00", safe)
    }

    fun formatTime24(hour: Int, minute: Int): String {
        val safeH = ((hour % 24) + 24) % 24
        val safeM = ((minute % 60) + 60) % 60
        return String.format(Locale.US, "%02d:%02d", safeH, safeM)
    }

    /**
     * Evaluates whether [currentHour] (0..23) falls inside the user's Quiet Hours window.
     * Supports both overnight windows (e.g. 22 -> 7) and daytime windows (e.g. 13 -> 15).
     */
    fun isWithinQuietHours(
        currentHour: Int,
        enabled: Boolean,
        startHour: Int,
        endHour: Int
    ): Boolean {
        if (!enabled) return false
        val h = ((currentHour % 24) + 24) % 24
        val start = ((startHour % 24) + 24) % 24
        val end = ((endHour % 24) + 24) % 24
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            h >= start || h < end
        }
    }

    /**
     * Returns true ONLY when the user explicitly opted into reminders, today's reminder has
     * not already been dismissed, quiet hours are not active, and current local time has
     * reached or passed the configured time.
     */
    fun shouldSurfaceCheckInReminder(
        enabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        currentHour: Int,
        currentMinute: Int,
        lastShownDate: String,
        todayDate: String,
        quietHoursActive: Boolean
    ): Boolean {
        if (!enabled) return false
        if (quietHoursActive) return false
        if (todayDate.isBlank() || lastShownDate == todayDate) return false
        val scheduledMinutes = ((reminderHour % 24) + 24) % 24 * 60 + ((reminderMinute % 60) + 60) % 60
        val currentMinutes = ((currentHour % 24) + 24) % 24 * 60 + ((currentMinute % 60) + 60) % 60
        return currentMinutes >= scheduledMinutes
    }

    fun normalizePreferredName(raw: String, fallback: String = "Friend"): String {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ").take(40)
        return cleaned.ifBlank { fallback }
    }

    fun normalizeReminderLabel(raw: String): String {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ").take(60)
        return cleaned.ifBlank { "Daily KHIZR check-in" }
    }

    fun buildThemePortfolioSummary(
        totalThemes: Int,
        unlockedCount: Int,
        isOwner: Boolean
    ): String {
        val safeTotal = totalThemes.coerceAtLeast(0)
        val safeUnlocked = unlockedCount.coerceIn(0, safeTotal)
        return when {
            isOwner && safeUnlocked == safeTotal -> "Owner • All $safeTotal themes unlocked"
            safeUnlocked == safeTotal -> "All $safeTotal themes unlocked"
            else -> "$safeUnlocked unlocked • ${safeTotal - safeUnlocked} previewable"
        }
    }
}
