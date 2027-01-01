package com.example

import com.example.data.remote.KhizrEntitlementRepository
import com.example.data.remote.KhizrRemoteAppConfig
import com.example.data.remote.KhizrRemoteConfigRepository
import com.example.model.KhizrDefaults
import com.example.model.KhizrSubscriptionCatalog
import com.example.ui.theme.KhizrEntitlementState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrFoundationConfigTest {

    @Test
    fun `remote config defaults preserve approved prices, no free plan, and pending allowances`() {
        val defaults = KhizrRemoteAppConfig()
        assertEquals(2000, defaults.monthlyPriceUsdCents)
        assertEquals(9000, defaults.yearlyPriceUsdCents)
        assertEquals(35000, defaults.lifetimePriceUsdCents)
        assertNull(defaults.monthlyCreditAllowance)
        assertNull(defaults.yearlyCreditAllowance)
        assertNull(defaults.lifetimeCreditAllowance)
        assertEquals("PENDING_APPROVAL", defaults.lifetimeCreditRenewalPolicy)
        assertEquals("PENDING", defaults.paymentIntegrationStatus)
        assertFalse(defaults.customerFreePlanEnabled)
        assertFalse(defaults.isProxyConfigured)
    }

    @Test
    fun `remote config parser enforces https proxy urls and ignores customerFreePlanEnabled flag`() {
        val insecure = KhizrRemoteConfigRepository.parseConfigMap(
            mapOf(
                "aiProxyBaseUrl" to "http://insecure.example.com",
                "proxyEnabled" to true,
                "customerFreePlanEnabled" to true,
                "primaryChatModel" to "gemini-4-hydrogen"
            )
        )
        assertFalse(insecure.isProxyConfigured)
        assertEquals("", insecure.aiProxyBaseUrl)
        assertFalse(insecure.customerFreePlanEnabled)

        val valid = KhizrRemoteConfigRepository.parseConfigMap(
            mapOf(
                "aiProxyBaseUrl" to "https://proxy.cheemaaitech.com/",
                "proxyEnabled" to true,
                "monthlyPriceUsdCents" to 2000,
                "yearlyPriceUsdCents" to 9000,
                "lifetimePriceUsdCents" to 35000,
                "customerFreePlanEnabled" to true
            )
        )
        assertTrue(valid.isProxyConfigured)
        assertEquals("https://proxy.cheemaaitech.com", valid.aiProxyBaseUrl)
        assertFalse(valid.customerFreePlanEnabled)
        assertNull(valid.monthlyCreditAllowance)
        assertEquals(KhizrRemoteAppConfig.SOURCE_FIRESTORE_CONFIG, valid.source)
    }

    @Test
    fun `subscription catalog removes free plan and matches approved prices with pending policies`() {
        assertFalse(KhizrSubscriptionCatalog.CUSTOMER_FREE_PLAN_ENABLED)
        assertEquals("PENDING", KhizrSubscriptionCatalog.PAYMENT_INTEGRATION_STATUS)
        assertEquals("PENDING_APPROVAL", KhizrSubscriptionCatalog.LIFETIME_CREDIT_RENEWAL_POLICY)
        assertEquals(3, KhizrSubscriptionCatalog.plans.size)
        assertTrue(KhizrSubscriptionCatalog.plans.none { it.code.equals("FREE", ignoreCase = true) })

        val monthly = KhizrSubscriptionCatalog.plans.first { it.code == "MONTHLY" }
        val yearly = KhizrSubscriptionCatalog.plans.first { it.code == "YEARLY" }
        val lifetime = KhizrSubscriptionCatalog.plans.first { it.code == "LIFETIME" }
        assertEquals(2000, monthly.priceUsdCents)
        assertEquals("$20", monthly.priceUsdLabel)
        assertNull(monthly.monthlyCredits)
        assertEquals(9000, yearly.priceUsdCents)
        assertEquals("$90", yearly.priceUsdLabel)
        assertNull(yearly.monthlyCredits)
        assertEquals(35000, lifetime.priceUsdCents)
        assertEquals("$350", lifetime.priceUsdLabel)
        assertNull(lifetime.monthlyCredits)
    }

    @Test
    fun `legacy FREE firestore docs resolve to NONE and credits exhaustion pauses non-owner accounts only when limit configured`() {
        val legacyFree = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf("tier" to "FREE", "planCode" to "FREE"),
            subscriptionData = null
        )
        assertEquals("NONE", legacyFree.planCode)
        assertEquals("SUBSCRIPTION_REQUIRED", legacyFree.status)
        assertFalse(legacyFree.hasActivePaidPlan)
        assertNull(legacyFree.usageLimit)
        assertFalse(legacyFree.isCreditsExhausted)

        val exhaustedPaid = KhizrEntitlementState(
            tier = "MONTHLY",
            planCode = "MONTHLY",
            status = "ACTIVE",
            usageUsed = 50,
            usageLimit = 50,
            isUnlimitedCredits = false
        )
        assertTrue(exhaustedPaid.isCreditsExhausted)

        val ownerExhaustedCheck = KhizrEntitlementState(
            tier = "OWNER",
            planCode = "OWNER",
            status = "OWNER_ACTIVE",
            isOwner = true,
            isUnlimitedCredits = true,
            usageUsed = 999_999,
            usageLimit = 10
        )
        assertFalse(ownerExhaustedCheck.isCreditsExhausted)
    }

    @Test
    fun `system modules contain accurate model names, accessibility disclosure, and proxy entries`() {
        val geminiCore = KhizrDefaults.systemModules.first { it.id == "gemini_core" }
        assertTrue(geminiCore.subtitle.contains("gemini-4-hydrogen"))
        assertFalse(geminiCore.subtitle.contains("Gemini 3.8 Flash"))

        val smartIntents = KhizrDefaults.systemModules.first { it.id == "smart_intents" }
        assertFalse(smartIntents.subtitle.contains("zero Accessibility", ignoreCase = true))
        assertTrue(smartIntents.subtitle.contains("Accessibility Service"))

        assertTrue(KhizrDefaults.systemModules.any { it.id == "remote_config" })
        assertTrue(KhizrDefaults.systemModules.any { it.id == "ai_backend_proxy" })
    }
}
