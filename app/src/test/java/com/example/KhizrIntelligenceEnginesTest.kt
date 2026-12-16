package com.example

import com.example.intelligence.KhizrSkillDescriptor
import com.example.intelligence.MemoryContextSnapshot
import com.example.intelligence.SecurityPolicyEvaluator
import com.example.intelligence.SkillCategory
import com.example.intelligence.SkillsEngine
import com.example.smart.AutomationActionType
import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests verifying Phase 1 phonetic wake-word fixes and Phase 2 modular
 * KHIZR Intelligence engine rules (Skills, Security confirmation & Vision privacy guards).
 */
class KhizrIntelligenceEnginesTest {

    @Test
    fun `phase 1 phonetic wake variants trigger reliably after wake prefix without false triggers`() {
        val variants = listOf(
            "Hey Kizar check battery" to "check battery",
            "Hey Caesar, open YouTube" to "open YouTube",
            "Okay Hizar turn on flashlight" to "turn on flashlight",
            "Suno Kaiser aaj ka plan save karo" to "aaj ka plan save karo",
            "اوکے خضر آج کی فہرست دکھاؤ" to "آج کی فہرست دکھاؤ",
            "خضر بھائی ٹائمر لگا دو" to "ٹائمر لگا دو"
        )
        for ((spoken, expectedCmd) in variants) {
            val match = WakeWordMatcher.match(spoken)
            assertTrue("Expected wake match for: $spoken", match.triggered)
            assertEquals(expectedCmd, match.trailingCommand)
        }

        // Phonetic homophone alone without wake prefix should NOT false-trigger mid-conversation
        assertFalse(WakeWordMatcher.match("we studied caesar in history class").triggered)
        assertFalse(WakeWordMatcher.match("pass me the scissor please").triggered)
    }

    @Test
    fun `security policy requires confirmation only on sensitive communication and dialer steps`() {
        assertTrue(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.COMPOSE_WHATSAPP))
        assertTrue(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.COMPOSE_EMAIL))
        assertTrue(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.COMPOSE_SMS))
        assertTrue(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.DIAL_NUMBER_DRAFT))

        assertFalse(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.CHECK_DEVICE_STATUS))
        assertFalse(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.SAVE_NOTE))
        assertFalse(SecurityPolicyEvaluator.requiresExplicitConfirmation(AutomationActionType.SET_TORCH))
    }

    @Test
    fun `vision privacy guard blocks background inspection unless explicitly activated`() {
        val blocked = SecurityPolicyEvaluator.isExplicitActivationSatisfied(
            explicitlyActivated = false,
            actionLabel = "CAMERA_OR_SCREEN_ANALYSIS"
        )
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull() is SecurityException)

        val allowed = SecurityPolicyEvaluator.isExplicitActivationSatisfied(
            explicitlyActivated = true,
            actionLabel = "CAMERA_OR_SCREEN_ANALYSIS"
        )
        assertTrue(allowed.isSuccess)
    }

    @Test
    fun `skills engine indexes default skills supports lookup and dynamic expansion`() {
        val skills = SkillsEngine()
        assertTrue(skills.listSkills().size >= 8)

        val webMatches = skills.findMatchingSkills("Build an interactive portfolio website")
        assertTrue(webMatches.any { it.id == "skill_builder_studio" })

        val hardwareMatches = skills.findMatchingSkills("Check battery and raise volume")
        assertTrue(hardwareMatches.any { it.id == "skill_device_hardware" })

        skills.registerSkill(
            KhizrSkillDescriptor(
                id = "skill_custom_habit",
                title = "Daily Habit Reflection",
                category = SkillCategory.PRODUCTIVITY,
                description = "Reviews daily goals stored in Room.",
                requiresNetwork = false,
                requiresUserConfirmation = false,
                triggerKeywords = setOf("habit", "reflection", "streak")
            )
        )
        val customMatches = skills.findMatchingSkills("Review my daily habit streak")
        assertEquals("skill_custom_habit", customMatches.first().id)
    }

    @Test
    fun `memory context snapshot counts active items accurately`() {
        val snapshot = MemoryContextSnapshot(
            userName = "Ali Cheema",
            sessionCount = 4,
            totalNotesCount = 7,
            openTodosCount = 3
        )
        assertEquals("Ali Cheema", snapshot.userName)
        assertEquals(4, snapshot.sessionCount)
        assertEquals(7, snapshot.totalNotesCount)
        assertEquals(3, snapshot.openTodosCount)
    }
}
