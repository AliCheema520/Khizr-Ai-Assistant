package com.example

import com.example.model.KhizrUserPreferences
import com.example.model.KhizrVoiceCatalog
import com.example.personalization.KhizrPersonalizationHelper
import com.example.ui.theme.KhizrThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrPersonalizationPhase9Test {

    @Test
    fun `all 9 themes and genuine dual voice catalog are preserved`() {
        assertEquals(KhizrPersonalizationHelper.EXPECTED_THEME_COUNT, KhizrThemeId.entries.size)
        assertEquals(3, KhizrThemeId.freeThemes.size)
        assertEquals(6, KhizrThemeId.premiumThemes.size)
        assertEquals(
            "Owner • All 9 themes unlocked",
            KhizrPersonalizationHelper.buildThemePortfolioSummary(9, 9, isOwner = true)
        )
        assertEquals(
            "All 9 themes unlocked",
            KhizrPersonalizationHelper.buildThemePortfolioSummary(9, 9, isOwner = false)
        )
        assertEquals(
            "3 unlocked • 6 previewable",
            KhizrPersonalizationHelper.buildThemePortfolioSummary(9, 3, isOwner = false)
        )
        assertTrue(KhizrVoiceCatalog.allVoices.size >= 8)
    }

    @Test
    fun `isWithinQuietHours handles overnight, daytime, disabled, and equal-hour windows`() {
        // Overnight: 22:00 -> 07:00
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(23, enabled = true, startHour = 22, endHour = 7))
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(0, enabled = true, startHour = 22, endHour = 7))
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(6, enabled = true, startHour = 22, endHour = 7))
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(7, enabled = true, startHour = 22, endHour = 7))
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(12, enabled = true, startHour = 22, endHour = 7))

        // Daytime: 13:00 -> 15:00
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(13, enabled = true, startHour = 13, endHour = 15))
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(14, enabled = true, startHour = 13, endHour = 15))
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(15, enabled = true, startHour = 13, endHour = 15))

        // Disabled or equal start/end
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(23, enabled = false, startHour = 22, endHour = 7))
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(10, enabled = true, startHour = 10, endHour = 10))
    }

    @Test
    fun `shouldSurfaceCheckInReminder is strictly opt-in, respects quiet hours, and fires once per day`() {
        assertFalse(
            KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
                enabled = false,
                reminderHour = 9,
                reminderMinute = 0,
                currentHour = 10,
                currentMinute = 0,
                lastShownDate = "",
                todayDate = "2026-12-31",
                quietHoursActive = false
            )
        )
        assertFalse(
            KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
                enabled = true,
                reminderHour = 9,
                reminderMinute = 30,
                currentHour = 9,
                currentMinute = 15,
                lastShownDate = "",
                todayDate = "2026-12-31",
                quietHoursActive = false
            )
        )
        assertTrue(
            KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
                enabled = true,
                reminderHour = 9,
                reminderMinute = 30,
                currentHour = 9,
                currentMinute = 30,
                lastShownDate = "2026-12-30",
                todayDate = "2026-12-31",
                quietHoursActive = false
            )
        )
        assertFalse(
            KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
                enabled = true,
                reminderHour = 9,
                reminderMinute = 30,
                currentHour = 11,
                currentMinute = 0,
                lastShownDate = "2026-12-31",
                todayDate = "2026-12-31",
                quietHoursActive = false
            )
        )
        assertFalse(
            KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
                enabled = true,
                reminderHour = 9,
                reminderMinute = 0,
                currentHour = 23,
                currentMinute = 0,
                lastShownDate = "",
                todayDate = "2026-12-31",
                quietHoursActive = true
            )
        )
    }

    @Test
    fun `formatting, preferred name cleanup, and default reminder preferences are safe`() {
        assertEquals("00:00", KhizrPersonalizationHelper.formatHour24(24))
        assertEquals("23:00", KhizrPersonalizationHelper.formatHour24(-1))
        assertEquals("09:05", KhizrPersonalizationHelper.formatTime24(9, 5))
        assertEquals("Ali Raza", KhizrPersonalizationHelper.normalizePreferredName("   Ali   Raza  "))
        assertEquals("Friend", KhizrPersonalizationHelper.normalizePreferredName("   "))
        assertEquals("Daily KHIZR check-in", KhizrPersonalizationHelper.normalizeReminderLabel("  "))
        assertTrue(KhizrPersonalizationHelper.normalizePreferredName("A".repeat(60)).length <= 40)

        val defaults = KhizrUserPreferences()
        assertFalse(defaults.optInRemindersEnabled)
        assertEquals(9, defaults.reminderHour)
        assertEquals(0, defaults.reminderMinute)
        assertEquals("Daily KHIZR check-in", defaults.reminderLabel)
        assertEquals("", defaults.lastReminderDate)
    }
}
