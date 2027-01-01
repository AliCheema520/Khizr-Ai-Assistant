package com.example

import com.example.data.ai.KhizrAiRepository
import com.example.data.remote.KhizrRemoteAppConfig
import com.example.model.KhizrSubscriptionCatalog
import com.example.model.KhizrVoiceCatalog
import com.example.personalization.KhizrPersonalizationHelper
import com.example.ui.screens.isAllowedBuilderSandboxUrl
import com.example.ui.theme.KhizrEntitlementState
import com.example.ui.theme.KhizrThemeCatalog
import com.example.ui.theme.KhizrThemeId
import com.example.ui.theme.ThemeTier
import com.example.voice.KhizrNeuralTtsFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 12 final cross-phase integration smoke test verifying the full contract
 * across Themes, Voices, AI Models, Owner/Subscription/Credits, Personalization,
 * and Builder/Intent security boundaries without requiring a physical device.
 */
class KhizrFinalIntegrationPhase12Test {

    @Test
    fun themeCatalogAndVoiceCatalog_matchApprovedStructure() {
        assertEquals(9, KhizrThemeId.entries.size)
        assertEquals(9, KhizrThemeCatalog.allThemes.size)
        assertEquals(3, KhizrThemeId.entries.count { it.tier == ThemeTier.FREE })
        assertEquals(6, KhizrThemeId.entries.count { it.tier == ThemeTier.PREMIUM })

        assertEquals(4, KhizrVoiceCatalog.maleVoices.size)
        assertEquals(4, KhizrVoiceCatalog.femaleVoices.size)
        assertEquals("Algenib", KhizrVoiceCatalog.DEFAULT_VOICE_ID)
    }

    @Test
    fun approvedAiModels_remainConsistentAcrossRepositories() {
        assertEquals("gemini-4-hydrogen", KhizrAiRepository.PRIMARY_CHAT_MODEL)
        assertEquals("gemini-3.5-flash-lite", KhizrAiRepository.FALLBACK_CHAT_MODEL)
        assertEquals("gemini-3.8-flash-tts", KhizrNeuralTtsFallback.PRIMARY_TTS_MODEL)
        assertEquals("gemini-3.8-flash-lite-tts", KhizrNeuralTtsFallback.FALLBACK_TTS_MODEL)
        assertEquals("gemini-nano-banana-2.1", KhizrRemoteAppConfig.DEFAULT_IMAGE_MODEL)
    }

    @Test
    fun ownerAndSubscriptionPolicies_enforceAllApprovedRules() {
        assertFalse(KhizrSubscriptionCatalog.CUSTOMER_FREE_PLAN_ENABLED)
        assertEquals("PENDING", KhizrSubscriptionCatalog.PAYMENT_INTEGRATION_STATUS)
        assertEquals("PENDING_APPROVAL", KhizrSubscriptionCatalog.LIFETIME_CREDIT_RENEWAL_POLICY)
        assertEquals(listOf(2_000, 9_000, 35_000), KhizrSubscriptionCatalog.plans.map { it.priceUsdCents })
        assertTrue(KhizrSubscriptionCatalog.plans.all { it.monthlyCredits == null })

        val verifiedOwner = KhizrEntitlementState(
            isOwner = true,
            source = "firestore_owner",
            tier = "OWNER",
            status = "ACTIVE",
            premiumThemesUnlocked = true
        )
        assertTrue(verifiedOwner.isOwnerVerified)
        assertFalse(verifiedOwner.aiOperationsPaused)
        assertNull(verifiedOwner.remainingCredits)
        assertFalse(verifiedOwner.isExpired)
    }

    @Test
    fun securityAndPersonalizationGuardrails_holdEndToEnd() {
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/index.html"))
        assertTrue(isAllowedBuilderSandboxUrl("data:image/webp;base64,AAAA"))
        assertFalse(isAllowedBuilderSandboxUrl("data:text/html,<h1>x</h1>"))
        assertFalse(isAllowedBuilderSandboxUrl("javascript:void(0)"))
        assertEquals(12_000, MainActivity.MAX_SHARED_TEXT_CHARS)

        // Quiet hours overnight wraparound sanity check (23:00 -> 07:00)
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(currentHour = 23, enabled = true, startHour = 23, endHour = 7))
        assertTrue(KhizrPersonalizationHelper.isWithinQuietHours(currentHour = 3, enabled = true, startHour = 23, endHour = 7))
        assertFalse(KhizrPersonalizationHelper.isWithinQuietHours(currentHour = 12, enabled = true, startHour = 23, endHour = 7))
    }
}
