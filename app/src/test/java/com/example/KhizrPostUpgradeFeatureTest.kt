package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.KhizrEntitlementRepository
import com.example.model.LanguageMode
import com.example.smart.AutomationActionType
import com.example.smart.ContactResolution
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrContactResolver
import com.example.smart.ResolvedContact
import com.example.ui.theme.KhizrThemeId
import com.example.vision.KhizrScreenCaptureManager
import com.example.voice.CapturedNotificationMessage
import com.example.voice.KhizrNotificationReaderService
import com.example.voice.KhizrNotificationStore
import com.example.weather.KhizrWeatherRepository
import com.example.weather.WeatherIntentQuery
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrPostUpgradeFeatureTest {

    @After
    fun tearDown() {
        KhizrNotificationStore.clearAll()
        KhizrNotificationStore.setListenerConnected(false)
    }

    // -------------------------------------------------------------------------
    // KhizrContactResolver
    // -------------------------------------------------------------------------

    @Test
    fun `contact resolver normalizes Pakistani local and international phone numbers for WhatsApp`() {
        assertEquals("923001234567", KhizrContactResolver.normalizePhoneForWhatsApp("0300-1234567"))
        assertEquals("923219876543", KhizrContactResolver.normalizePhoneForWhatsApp("321 987 6543"))
        assertEquals("923331112222", KhizrContactResolver.normalizePhoneForWhatsApp("+92 333 1112222"))
        assertEquals("447700900123", KhizrContactResolver.normalizePhoneForWhatsApp("0044 7700 900123"))
        assertEquals("", KhizrContactResolver.normalizePhoneForWhatsApp("   "))
    }

    @Test
    fun `contact resolver handles exact match, duplicate disambiguation, and ordinal replies`() {
        val contacts = listOf(
            ResolvedContact("1", "Ali Raza", "03001234567", "Mobile"),
            ResolvedContact("2", "Ali Khan", "03017654321", "Work"),
            ResolvedContact("3", "Sara Ahmed", "+923331112233", "Mobile")
        )

        val exact = KhizrContactResolver.resolveContactFromList("Sara Ahmed", contacts)
        assertTrue(exact is ContactResolution.ExactMatch)
        assertEquals("3", (exact as ContactResolution.ExactMatch).contact.id)

        val ambiguous = KhizrContactResolver.resolveContactFromList("Ali", contacts)
        assertTrue(ambiguous is ContactResolution.Ambiguous)
        val candidates = (ambiguous as ContactResolution.Ambiguous).candidates
        assertEquals(2, candidates.size)

        assertEquals("Ali Raza", KhizrContactResolver.parseDisambiguationReply("2", candidates)?.displayName)
        assertEquals("Ali Khan", KhizrContactResolver.parseDisambiguationReply("pehla", candidates)?.displayName)
        assertEquals("Ali Khan", KhizrContactResolver.parseDisambiguationReply("Ali Khan", candidates)?.displayName)
        assertNull(KhizrContactResolver.parseDisambiguationReply("99", candidates))

        assertTrue(KhizrContactResolver.resolveContactFromList("Unknown Person", contacts) is ContactResolution.NotFound)
    }

    // -------------------------------------------------------------------------
    // KhizrNotificationStore & KhizrNotificationReaderService helpers
    // -------------------------------------------------------------------------

    @Test
    fun `notification store enforces bounded buffer, detects hidden placeholders, and rejects reply without handle`() {
        KhizrNotificationStore.setListenerConnected(true)
        repeat(30) { idx ->
            KhizrNotificationStore.recordNotification(
                CapturedNotificationMessage(
                    key = "k_$idx",
                    packageName = "com.whatsapp",
                    appLabel = "WhatsApp",
                    senderTitle = if (idx == 29) "Ali Raza" else "Contact $idx",
                    messageBody = "Message body $idx",
                    timestampMillis = 1000L + idx,
                    hasDirectReply = false
                )
            )
        }

        assertEquals(25, KhizrNotificationStore.messages.value.size)
        val latest = KhizrNotificationStore.findLatestMessage(senderFilter = "ali")
        assertNotNull(latest)
        assertEquals("k_29", latest?.key)

        assertTrue(KhizrNotificationReaderService.isSummaryOrEncryptedPlaceholder("3 new messages"))
        assertTrue(KhizrNotificationReaderService.isSummaryOrEncryptedPlaceholder("Sensitive notification content hidden"))
        assertTrue(KhizrNotificationReaderService.isSummaryOrEncryptedPlaceholder("Unlock to view message"))
        assertFalse(KhizrNotificationReaderService.isSummaryOrEncryptedPlaceholder("Salam! Meeting is at 5pm."))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val replyResult = KhizrNotificationStore.sendConfirmedDirectReply(ctx, "k_29", "On my way")
        assertTrue(replyResult.isFailure)
    }

    // -------------------------------------------------------------------------
    // KhizrAppCommandEngine (Part 1 & Part 4)
    // -------------------------------------------------------------------------

    @Test
    fun `command engine parses WhatsApp chat, read message, reply draft, call contact, screen understanding, and weather compare`() {
        val waPlan = KhizrAppCommandEngine.parseAutomationPlan("Ali ka WhatsApp chat kholo")
        assertEquals(1, waPlan?.size)
        assertEquals(AutomationActionType.OPEN_CONTACT_WHATSAPP, waPlan?.first()?.type)
        assertEquals("Ali", waPlan?.first()?.argument)

        val readPlan = KhizrAppCommandEngine.parseAutomationPlan("Latest message parh kar sunao")
        assertEquals(1, readPlan?.size)
        assertEquals(AutomationActionType.READ_LATEST_MESSAGE, readPlan?.first()?.type)

        val replyPlan = KhizrAppCommandEngine.parseAutomationPlan("Ali ko reply likho: Main 10 minute mein aa raha hoon")
        assertEquals(1, replyPlan?.size)
        assertEquals(AutomationActionType.PREPARE_CONTACT_REPLY, replyPlan?.first()?.type)
        assertTrue(replyPlan?.first()?.requiresConfirmation == true)
        assertEquals("Ali|Main 10 minute mein aa raha hoon", replyPlan?.first()?.argument)

        val callPlan = KhizrAppCommandEngine.parseAutomationPlan("Sara ko call karo")
        assertEquals(1, callPlan?.size)
        assertEquals(AutomationActionType.CALL_CONTACT, callPlan?.first()?.type)
        assertTrue(callPlan?.first()?.requiresConfirmation == true)
        assertEquals("Sara", callPlan?.first()?.argument)

        val screenPlan = KhizrAppCommandEngine.parseAutomationPlan("KHIZR, meri screen ko samjho")
        assertEquals(1, screenPlan?.size)
        assertEquals(AutomationActionType.UNDERSTAND_SCREEN, screenPlan?.first()?.type)

        val comparePlan = KhizrAppCommandEngine.parseAutomationPlan("Islamabad aur Lahore ka weather compare karo")
        assertEquals(1, comparePlan?.size)
        assertEquals(AutomationActionType.WEATHER_COMPARE, comparePlan?.first()?.type)
        assertEquals("Islamabad|Lahore", comparePlan?.first()?.argument)

        // General non-weather comparisons must stay in Gemini chat, NOT weather compare
        assertNull(KhizrAppCommandEngine.parseAutomationPlan("Android aur iOS compare karo"))
    }

    @Test
    fun `command engine propagates lastContactContext across chained multi-action commands`() {
        val chained = KhizrAppCommandEngine.parseAutomationPlan(
            "Ali ka WhatsApp chat kholo aur reply draft karo: Assalam o Alaikum"
        )
        assertNotNull(chained)
        assertEquals(2, chained?.size)
        assertEquals(AutomationActionType.OPEN_CONTACT_WHATSAPP, chained?.get(0)?.type)
        assertEquals("Ali", chained?.get(0)?.argument)
        assertEquals(AutomationActionType.PREPARE_CONTACT_REPLY, chained?.get(1)?.type)
        assertEquals("Ali|Assalam o Alaikum", chained?.get(1)?.argument)
        assertTrue(chained?.get(1)?.requiresConfirmation == true)
    }

    // -------------------------------------------------------------------------
    // KhizrScreenCaptureManager helpers (Part 3)
    // -------------------------------------------------------------------------

    @Test
    fun `screen capture manager builds contextual prompts and downscales oversized bitmaps`() {
        val defaultPrompt = KhizrScreenCaptureManager.buildScreenQuestionPrompt("meri screen ko samjho")
        assertTrue(defaultPrompt.contains("live Android screen capture", ignoreCase = true))

        val specificPrompt = KhizrScreenCaptureManager.buildScreenQuestionPrompt("What error code is shown?")
        assertTrue(specificPrompt.contains("What error code is shown?"))

        val small = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val unchanged = KhizrScreenCaptureManager.downscaleBitmapIfNeeded(small, maxDim = 1024)
        assertEquals(400, unchanged.width)
        assertEquals(300, unchanged.height)
        small.recycle()

        val large = Bitmap.createBitmap(2048, 1024, Bitmap.Config.ARGB_8888)
        val scaled = KhizrScreenCaptureManager.downscaleBitmapIfNeeded(large, maxDim = 1024)
        assertEquals(1024, scaled.width)
        assertEquals(512, scaled.height)
        scaled.recycle()
    }

    // -------------------------------------------------------------------------
    // KhizrWeatherRepository (Part 6)
    // -------------------------------------------------------------------------

    @Test
    fun `weather repository parses geocoding, forecast JSON, spoken briefs, comparison brief, and voice commands`() {
        val geoJson = """
            {
              "results": [
                {
                  "name": "Lahore",
                  "admin1": "Punjab",
                  "country": "Pakistan",
                  "latitude": 31.5497,
                  "longitude": 74.3436,
                  "timezone": "Asia/Karachi"
                }
              ]
            }
        """.trimIndent()
        val locations = KhizrWeatherRepository.parseGeocodingJson(geoJson)
        assertEquals(1, locations.size)
        assertEquals("Lahore, Punjab, Pakistan", locations.first().displayTitle)

        val forecastJson = """
            {
              "current": {
                "time": "2026-12-18T12:00",
                "temperature_2m": 43.2,
                "apparent_temperature": 45.0,
                "relative_humidity_2m": 32,
                "wind_speed_10m": 48.5,
                "wind_direction_10m": 225,
                "weather_code": 95,
                "is_day": 1
              },
              "hourly": {
                "time": ["2026-12-18T12:00", "2026-12-18T13:00"],
                "temperature_2m": [43.2, 42.1],
                "precipitation_probability": [80, 60],
                "weather_code": [95, 61]
              },
              "daily": {
                "time": ["2026-12-18", "2026-12-19"],
                "temperature_2m_max": [44.0, 39.0],
                "temperature_2m_min": [28.0, 26.0],
                "weather_code": [95, 2],
                "precipitation_probability_max": [80, 20],
                "wind_speed_10m_max": [50.0, 18.0],
                "sunrise": ["2026-12-18T06:55", "2026-12-19T06:56"],
                "sunset": ["2026-12-18T17:01", "2026-12-19T17:02"]
              }
            }
        """.trimIndent()
        val lahoreReport = KhizrWeatherRepository.parseForecastJson(
            location = locations.first(),
            rawJson = forecastJson,
            fetchedAtMillis = 123456L
        )
        assertEquals(43.2, lahoreReport.currentTempC, 0.01)
        assertEquals("SW", lahoreReport.windDirectionCompass)
        assertTrue(lahoreReport.alerts.any { it.contains("Thunderstorm") })
        assertTrue(lahoreReport.alerts.any { it.contains("Extreme Heat") })
        assertTrue(lahoreReport.alerts.any { it.contains("High Wind") })

        val enBrief = KhizrWeatherRepository.formatSpokenWeatherBrief(lahoreReport, LanguageMode.ENGLISH)
        val romanBrief = KhizrWeatherRepository.formatSpokenWeatherBrief(lahoreReport, LanguageMode.ROMAN_URDU)
        val urduBrief = KhizrWeatherRepository.formatSpokenWeatherBrief(lahoreReport, LanguageMode.URDU)
        assertTrue(enBrief.contains("Lahore") && enBrief.contains("43°C"))
        assertTrue(romanBrief.contains("barish ka chance") && romanBrief.contains("Lahore"))
        assertTrue(urduBrief.contains("درجہ حرارت") && urduBrief.contains("Lahore"))

        val isbReport = lahoreReport.copy(
            location = locations.first().copy(name = "Islamabad", adminRegion = "ICT"),
            currentTempC = 31.0,
            rainProbabilityNow = 10
        )
        val compareEn = KhizrWeatherRepository.formatComparisonBrief(lahoreReport, isbReport, LanguageMode.ENGLISH)
        assertTrue(compareEn.contains("Lahore is warmer by 12°C"))

        val single = KhizrWeatherRepository.parseWeatherCommand("Lahore ka weather batao")
        assertTrue(single is WeatherIntentQuery.SingleCity && single.cityQuery == "Lahore")
        val area = KhizrWeatherRepository.parseWeatherCommand("mere area ka weather")
        assertTrue(area is WeatherIntentQuery.UseCurrentArea)
        val compare = KhizrWeatherRepository.parseWeatherCommand("Islamabad aur Karachi weather")
        assertTrue(compare is WeatherIntentQuery.CompareCities)
    }

    // -------------------------------------------------------------------------
    // KhizrEntitlementRepository subscription & expiry rules (Part 10)
    // -------------------------------------------------------------------------

    @Test
    fun `entitlement parser enforces no free plan default, active monthly, expired monthly downgrade, owner unlimited, and lifetime immunity`() {
        val now = System.currentTimeMillis()

        val unpaidState = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = null,
            subscriptionData = null,
            nowMillis = now
        )
        assertEquals("NONE", unpaidState.planCode)
        assertEquals("SUBSCRIPTION_REQUIRED", unpaidState.status)
        assertFalse(unpaidState.hasActivePaidPlan)
        assertFalse(unpaidState.premiumThemesUnlocked)
        assertNull(unpaidState.usageLimit)
        assertTrue(unpaidState.creditAllowancePending)
        assertFalse(unpaidState.isUnlimitedCredits)
        assertEquals(1, unpaidState.maxDevices)

        val activeMonthly = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "MONTHLY",
                "premiumThemesUnlocked" to true,
                "unlockedThemeIds" to listOf("ROYAL_GOLD")
            ),
            subscriptionData = mapOf(
                "planCode" to "MONTHLY",
                "status" to "ACTIVE",
                "isLifetime" to false,
                "expiresAtMillis" to (now + 86_400_000L),
                "maxDevices" to 2
            ),
            nowMillis = now
        )
        assertEquals("MONTHLY", activeMonthly.planCode)
        assertTrue(activeMonthly.hasActivePaidPlan)
        assertTrue(activeMonthly.premiumThemesUnlocked)
        assertFalse(activeMonthly.isExpired)
        assertNull(activeMonthly.usageLimit)
        assertTrue(activeMonthly.creditAllowancePending)
        assertTrue(KhizrThemeId.ROYAL_GOLD in activeMonthly.unlockedThemeIds)

        val expiredMonthly = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "MONTHLY",
                "premiumThemesUnlocked" to true,
                "unlockedThemeIds" to listOf("ROYAL_GOLD")
            ),
            subscriptionData = mapOf(
                "planCode" to "MONTHLY",
                "status" to "ACTIVE",
                "isLifetime" to false,
                "expiresAtMillis" to (now - 10_000L),
                "maxDevices" to 2
            ),
            nowMillis = now
        )
        assertEquals("NONE", expiredMonthly.planCode)
        assertEquals("EXPIRED", expiredMonthly.status)
        assertFalse(expiredMonthly.hasActivePaidPlan)
        assertFalse(expiredMonthly.premiumThemesUnlocked)
        assertTrue(expiredMonthly.unlockedThemeIds.isEmpty())

        val lifetime = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "LIFETIME",
                "premiumThemesUnlocked" to true,
                "unlockedThemeIds" to listOf("ROYAL_GOLD", "COSMIC_NEXUS")
            ),
            subscriptionData = mapOf(
                "planCode" to "LIFETIME",
                "status" to "LIFETIME_ACTIVE",
                "isLifetime" to true,
                "expiresAtMillis" to (now - 999_999_999L), // Must be ignored for lifetime plans
                "maxDevices" to 5
            ),
            nowMillis = now
        )
        assertEquals("LIFETIME", lifetime.planCode)
        assertEquals("LIFETIME_ACTIVE", lifetime.status)
        assertTrue(lifetime.hasActivePaidPlan)
        assertTrue(lifetime.isLifetime)
        assertTrue(lifetime.premiumThemesUnlocked)
        assertNull(lifetime.expiresAtMillis)
        assertNull(lifetime.usageLimit)
        assertEquals("PENDING_APPROVAL", lifetime.lifetimeCreditPolicy)
        assertEquals(5, lifetime.maxDevices)
        assertEquals(9, KhizrThemeId.entries.count { lifetime.isThemeUnlocked(it) })

        // Unpaid user keeps 3 core visual themes for UI viewing, but has no active paid plan
        assertEquals(3, KhizrThemeId.entries.count { unpaidState.isThemeUnlocked(it) })

        // Active Yearly renewed plan: all 9 themes unlocked
        val activeYearly = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "YEARLY",
                "premiumThemesUnlocked" to true
            ),
            subscriptionData = mapOf(
                "planCode" to "YEARLY",
                "status" to "RENEWED",
                "isLifetime" to false,
                "expiresAtMillis" to (now + 365L * 86_400_000L),
                "maxDevices" to 3
            ),
            nowMillis = now
        )
        assertEquals("YEARLY", activeYearly.planCode)
        assertEquals("RENEWED", activeYearly.status)
        assertTrue(activeYearly.hasActivePaidPlan)
        assertFalse(activeYearly.isExpired)
        assertTrue(activeYearly.premiumThemesUnlocked)
        assertEquals(9, KhizrThemeId.entries.count { activeYearly.isThemeUnlocked(it) })

        // Expiry stored only on entitlement doc (no subscription doc) still locks premium themes
        val expiredEntitlementOnly = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "MONTHLY",
                "status" to "ACTIVE",
                "premiumThemesUnlocked" to true,
                "expiresAtMillis" to (now - 5_000L)
            ),
            subscriptionData = null,
            nowMillis = now
        )
        assertTrue(expiredEntitlementOnly.isExpired)
        assertFalse(expiredEntitlementOnly.hasActivePaidPlan)
        assertFalse(expiredEntitlementOnly.premiumThemesUnlocked)
        assertEquals(3, KhizrThemeId.entries.count { expiredEntitlementOnly.isThemeUnlocked(it) })

        // Cancelled subscription locks premium themes
        val cancelledYearly = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "YEARLY",
                "premiumThemesUnlocked" to true
            ),
            subscriptionData = mapOf(
                "planCode" to "YEARLY",
                "status" to "CANCELLED",
                "isLifetime" to false,
                "expiresAtMillis" to (now + 86_400_000L)
            ),
            nowMillis = now
        )
        assertTrue(cancelledYearly.isExpired)
        assertFalse(cancelledYearly.hasActivePaidPlan)
        assertFalse(cancelledYearly.premiumThemesUnlocked)
        assertEquals(3, KhizrThemeId.entries.count { cancelledYearly.isThemeUnlocked(it) })

        // Owner account: all 9 themes unlocked permanently, explicit unlimited internal credits
        val ownerState = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "OWNER",
                "isOwner" to true,
                "premiumThemesUnlocked" to true,
                "status" to "ACTIVE"
            ),
            subscriptionData = null,
            nowMillis = now
        )
        assertTrue(ownerState.isOwner)
        assertTrue(ownerState.hasActivePaidPlan)
        assertTrue(ownerState.isLifetime)
        assertTrue(ownerState.isUnlimitedCredits)
        assertFalse(ownerState.creditAllowancePending)
        assertFalse(ownerState.isCreditsExhausted)
        assertNull(ownerState.usageLimit)
        assertFalse(ownerState.isExpired)
        assertEquals("OWNER", ownerState.tier)
        assertEquals("OWNER_ACTIVE", ownerState.status)
        assertTrue(ownerState.premiumThemesUnlocked)
        assertNull(ownerState.expiresAtMillis)
        assertEquals(9, KhizrThemeId.entries.count { ownerState.isThemeUnlocked(it) })

        // Owner stays unlocked even if stale expired subscription fields are present
        val ownerWithStaleSub = KhizrEntitlementRepository.parseSubscriptionAndEntitlementMaps(
            entitlementData = mapOf(
                "tier" to "OWNER",
                "isOwner" to true
            ),
            subscriptionData = mapOf(
                "planCode" to "MONTHLY",
                "status" to "EXPIRED",
                "isLifetime" to false,
                "expiresAtMillis" to (now - 999_999_999L)
            ),
            nowMillis = now
        )
        assertTrue(ownerWithStaleSub.isOwner)
        assertTrue(ownerWithStaleSub.isUnlimitedCredits)
        assertFalse(ownerWithStaleSub.isExpired)
        assertEquals(9, KhizrThemeId.entries.count { ownerWithStaleSub.isThemeUnlocked(it) })
    }
}
