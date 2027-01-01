package com.example

import com.example.data.remote.KhizrEntitlementRepository
import com.example.model.KhizrSubscriptionCatalog
import com.example.ui.theme.KhizrThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrEntitlementPhase10Test {

    @Test
    fun `approved subscription catalog preserves prices, no free plan, and pending policies`() {
        assertFalse(KhizrSubscriptionCatalog.CUSTOMER_FREE_PLAN_ENABLED)
        assertEquals("PENDING", KhizrSubscriptionCatalog.PAYMENT_INTEGRATION_STATUS)
        assertEquals("PENDING_APPROVAL", KhizrSubscriptionCatalog.LIFETIME_CREDIT_RENEWAL_POLICY)

        val byCode = KhizrSubscriptionCatalog.plans.associateBy { it.code }
        assertEquals(setOf("MONTHLY", "YEARLY", "LIFETIME"), byCode.keys)
        assertEquals(2_000, byCode.getValue("MONTHLY").priceUsdCents)
        assertEquals(9_000, byCode.getValue("YEARLY").priceUsdCents)
        assertEquals(35_000, byCode.getValue("LIFETIME").priceUsdCents)
        assertNull(byCode.getValue("MONTHLY").monthlyCredits)
        assertNull(byCode.getValue("YEARLY").monthlyCredits)
        assertNull(byCode.getValue("LIFETIME").monthlyCredits)
    }

    @Test
    fun `Owner retains permanent access, all 9 themes, unlimited credits, and never pauses`() {
        val owner = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "isOwner" to true,
                "tier" to "OWNER",
                "status" to "ACTIVE"
            ),
            subscriptionData = mapOf(
                "status" to "SUSPENDED",
                "usageUsed" to 99999,
                "usageLimit" to 10
            ),
            walletData = mapOf(
                "usageUsed" to 99999,
                "usageLimit" to 10
            )
        )
        assertTrue(owner.isOwner)
        assertTrue(owner.isOwnerVerified)
        assertTrue(owner.isUnlimitedCredits)
        assertTrue(owner.hasActivePaidPlan)
        assertFalse(owner.isExpired)
        assertFalse(owner.isSuspendedOrPastDue)
        assertFalse(owner.isCreditsExhausted)
        assertFalse(owner.aiOperationsPaused)
        assertNull(owner.aiPauseReason)
        assertNull(owner.remainingCredits)
        assertTrue(KhizrThemeId.entries.all { owner.isThemeUnlocked(it) })
    }

    @Test
    fun `hard-blocked statuses suspend paid access and strip premium theme unlocks`() {
        listOf("REVOKED", "SUSPENDED", "PAST_DUE", "UNPAID", "PAUSED").forEach { blockedStatus ->
            val state = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
                entitlementData = mapOf(
                    "tier" to "YEARLY",
                    "planCode" to "YEARLY",
                    "premiumThemesUnlocked" to true,
                    "unlockedThemeIds" to listOf("ROYAL_GOLD", "HOLOGRAPHIC"),
                    "status" to "ACTIVE"
                ),
                subscriptionData = mapOf(
                    "planCode" to "YEARLY",
                    "status" to blockedStatus,
                    "expiresAtMillis" to System.currentTimeMillis() + 86_400_000L
                )
            )
            assertEquals(blockedStatus, state.status)
            assertTrue(state.isExpired)
            assertFalse(state.hasActivePaidPlan)
            assertFalse(state.premiumThemesUnlocked)
            assertTrue(state.unlockedThemeIds.isEmpty())
            assertFalse(state.isThemeUnlocked(KhizrThemeId.ROYAL_GOLD))
            assertTrue(state.isThemeUnlocked(KhizrThemeId.CLASSIC_BLUE))
        }
    }

    @Test
    fun `unpaid customer never leaks stale unlockedThemeIds`() {
        val state = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "NONE",
                "planCode" to "FREE",
                "status" to "SUBSCRIPTION_REQUIRED",
                "premiumThemesUnlocked" to false,
                "unlockedThemeIds" to listOf("ROYAL_GOLD", "COSMIC_NEXUS")
            ),
            subscriptionData = null
        )
        assertFalse(state.hasActivePaidPlan)
        assertEquals("NONE", state.planCode)
        assertTrue(state.unlockedThemeIds.isEmpty())
        assertFalse(state.isThemeUnlocked(KhizrThemeId.ROYAL_GOLD))
        assertTrue(state.isThemeUnlocked(KhizrThemeId.CLASSIC_BLUE))
    }

    @Test
    fun `wallet data drives remainingCredits and pauses AI only when server limit is exhausted`() {
        val activeWithCredits = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf("tier" to "MONTHLY", "planCode" to "MONTHLY", "status" to "ACTIVE"),
            subscriptionData = mapOf("planCode" to "MONTHLY", "status" to "ACTIVE"),
            walletData = mapOf("usageUsed" to 40, "usageLimit" to 100)
        )
        assertEquals(60, activeWithCredits.remainingCredits)
        assertFalse(activeWithCredits.isCreditsExhausted)
        assertFalse(activeWithCredits.aiOperationsPaused)
        assertNull(activeWithCredits.aiPauseReason)
        assertFalse(activeWithCredits.creditAllowancePending)

        val exhausted = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf("tier" to "MONTHLY", "planCode" to "MONTHLY", "status" to "ACTIVE"),
            subscriptionData = mapOf("planCode" to "MONTHLY", "status" to "ACTIVE"),
            walletData = mapOf("usageUsed" to 100, "usageLimit" to 100)
        )
        assertEquals(0, exhausted.remainingCredits)
        assertTrue(exhausted.isCreditsExhausted)
        assertTrue(exhausted.aiOperationsPaused)
        assertNotNull(exhausted.aiPauseReason)

        val pendingAllowance = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf("tier" to "LIFETIME", "planCode" to "LIFETIME", "isLifetime" to true, "status" to "ACTIVE"),
            subscriptionData = null,
            walletData = null
        )
        assertNull(pendingAllowance.usageLimit)
        assertNull(pendingAllowance.remainingCredits)
        assertTrue(pendingAllowance.creditAllowancePending)
        assertFalse(pendingAllowance.aiOperationsPaused)
        assertEquals("PENDING_APPROVAL", pendingAllowance.lifetimeCreditPolicy)
    }
}
