package com.example

import com.example.data.remote.KhizrEntitlementRepository
import com.example.live.KhizrAccessibilityStore
import com.example.live.KhizrSafetyGuard
import com.example.live.LiveSafetyRisk
import com.example.live.LiveScreenActionType
import com.example.live.LiveUiElement
import com.example.live.NormalizedBounds
import com.example.live.PlannedScreenAction
import com.example.ui.screens.isAllowedBuilderSandboxUrl
import com.example.voice.KhizrNotificationReaderService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrSecurityHardeningTest {

    @Test
    fun protectedPackages_blockBankingAuthPasswordManagersAndPermissionController() {
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.google.android.apps.authenticator2"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.x8bit.bitwarden"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.android.permissioncontroller"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.google.android.permissioncontroller"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("pk.com.telenor.phoenix.easypaisa"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.techlogix.mobilinkcustomer.jazzcash"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.sadapay.app"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.nayapay.app"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.example.mobilebanking"))
        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.paypal.android.p2pmobile"))
    }

    @Test
    fun protectedPackages_allowNormalAssistantAndUserApps() {
        assertFalse(KhizrSafetyGuard.isProtectedSensitivePackage("com.aistudio.khizr.kzrmqx"))
        assertFalse(KhizrSafetyGuard.isProtectedSensitivePackage("com.whatsapp"))
        assertFalse(KhizrSafetyGuard.isProtectedSensitivePackage("com.google.android.youtube"))
        assertFalse(KhizrSafetyGuard.isProtectedSensitivePackage("com.android.settings"))
        assertFalse(KhizrSafetyGuard.isProtectedSensitivePackage("com.android.chrome"))
    }

    @Test
    fun safetyGuard_blocksTapAndTypeOnProtectedFinancialScreen() {
        val tap = PlannedScreenAction(
            type = LiveScreenActionType.TAP,
            targetLabel = "Confirm",
            stepDescription = "Tap Confirm"
        )
        val decision = KhizrSafetyGuard.evaluate(
            action = tap,
            activePackage = "com.sadapay.app",
            screenSummary = "Transfer screen"
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, decision.risk)

        val type = PlannedScreenAction(
            type = LiveScreenActionType.TYPE_TEXT,
            targetLabel = "Amount",
            textInput = "5000",
            stepDescription = "Enter amount"
        )
        val typeDecision = KhizrSafetyGuard.evaluate(
            action = type,
            activePackage = "com.x8bit.bitwarden",
            screenSummary = "Vault"
        )
        assertEquals(LiveSafetyRisk.BLOCKED_RESTRICTED, typeDecision.risk)
    }

    @Test
    fun tapInsideProtectedNode_blocksCoordinatesOverPasswordField() {
        val elements = listOf(
            LiveUiElement(
                id = "pw_1",
                role = "EditText",
                label = "Protected Password Field",
                bounds = NormalizedBounds(0.1f, 0.4f, 0.9f, 0.5f),
                isEditable = true,
                isPasswordField = true
            ),
            LiveUiElement(
                id = "btn_1",
                role = "Button",
                label = "Next",
                bounds = NormalizedBounds(0.2f, 0.7f, 0.8f, 0.8f),
                isClickable = true,
                isPasswordField = false
            )
        )
        assertTrue(KhizrSafetyGuard.isTapInsideProtectedNode(0.5f, 0.45f, elements))
        assertFalse(KhizrSafetyGuard.isTapInsideProtectedNode(0.5f, 0.75f, elements))
    }

    @Test
    fun notificationFilter_blocksOtpFinancialAndProtectedApps_allowsNormalChat() {
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Bank Alert",
                body = "Your OTP is 482910. Do not share this code with anyone."
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Verification",
                body = "739201 is your verification code for login."
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Card Alert",
                body = "PKR 15,000 debited from your card ending in 1234."
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.authenticator2",
                title = "Google",
                body = "Sign-in prompt"
            )
        )
        assertFalse(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.whatsapp",
                title = "Ali",
                body = "Assalam o Alaikum! Kal meeting 5 bajay hai."
            )
        )
        assertFalse(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.whatsapp",
                title = "Sara",
                body = "Please review the UI design file when you are free."
            )
        )
    }

    @Test
    fun notificationFilter_blocksUrduAndRomanUrduOtpAndBanking_allowsNormalMessages() {
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Alert",
                body = "آپ کا تصدیقی کوڈ 582914 ہے۔ کسی کے ساتھ شیئر نہ کریں۔"
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Bank",
                body = "آپ کے بینک اکاؤنٹ سے رقم 10000 نکالی گئی ہے۔"
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "SMS",
                body = "Aap ka tasdeeqi code 928471 hai. Yeh kisi ke sath share na karein."
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Alert",
                body = "Aap ke account se raqam 5000 debit ho gayi hai."
            )
        )
        assertTrue(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.google.android.apps.messaging",
                title = "Security",
                body = "اپنا پاس ورڈ تبدیل کریں"
            )
        )
        assertFalse(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.whatsapp",
                title = "Ahmed",
                body = "آج شام چائے پر ملتے ہیں ان شاءاللہ۔"
            )
        )
        assertFalse(
            KhizrNotificationReaderService.isSensitiveFinancialOrOtpNotification(
                packageName = "com.whatsapp",
                title = "Bilal",
                body = "Yar kal office jaldi aana hai, file ready rakhna."
            )
        )
    }

    @Test
    fun shouldBlockFrameCapture_blocksProtectedFlagOrSensitivePackage() {
        assertTrue(
            KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = true,
                activePackage = "com.android.chrome"
            )
        )
        assertTrue(
            KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = false,
                activePackage = "com.sadapay.app"
            )
        )
        assertTrue(
            KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = false,
                activePackage = "com.google.android.apps.authenticator2"
            )
        )
        assertFalse(
            KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = false,
                activePackage = "com.whatsapp"
            )
        )
    }

    @Test
    fun safetyGuard_blocksTapAndTypeWhenPasswordFieldExistsOnScreen_allowsSafeNavigation() {
        val tap = PlannedScreenAction(
            type = LiveScreenActionType.TAP,
            targetLabel = "Sign In",
            stepDescription = "Tap Sign In button"
        )
        val type = PlannedScreenAction(
            type = LiveScreenActionType.TYPE_TEXT,
            targetLabel = "Email",
            textInput = "user@example.com",
            stepDescription = "Enter email"
        )
        val back = PlannedScreenAction(
            type = LiveScreenActionType.NAVIGATE_BACK,
            stepDescription = "Go back"
        )
        val guide = PlannedScreenAction(
            type = LiveScreenActionType.GUIDE_ONLY,
            stepDescription = "Please enter your password manually"
        )

        assertEquals(
            LiveSafetyRisk.BLOCKED_RESTRICTED,
            KhizrSafetyGuard.evaluate(
                action = tap,
                activePackage = "com.android.chrome",
                screenSummary = "Login page",
                targetIsPasswordField = false,
                screenHasPasswordField = true
            ).risk
        )
        assertEquals(
            LiveSafetyRisk.BLOCKED_RESTRICTED,
            KhizrSafetyGuard.evaluate(
                action = type,
                activePackage = "com.android.chrome",
                screenSummary = "Login page",
                targetIsPasswordField = false,
                screenHasPasswordField = true
            ).risk
        )
        assertEquals(
            LiveSafetyRisk.SAFE,
            KhizrSafetyGuard.evaluate(
                action = back,
                activePackage = "com.android.chrome",
                screenSummary = "Login page",
                targetIsPasswordField = false,
                screenHasPasswordField = true
            ).risk
        )
        assertEquals(
            LiveSafetyRisk.SAFE,
            KhizrSafetyGuard.evaluate(
                action = guide,
                activePackage = "com.android.chrome",
                screenSummary = "Login page",
                targetIsPasswordField = false,
                screenHasPasswordField = true
            ).risk
        )
    }

    @Test
    fun builderSandboxUrlAllowlist_allowsLocalOriginAndBlocksExternalOrSpoofedUrls() {
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/"))
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/index.html"))
        assertTrue(isAllowedBuilderSandboxUrl("data:image/png;base64,abc123"))
        assertTrue(isAllowedBuilderSandboxUrl("blob:https://khizr.local/1234"))
        assertFalse(isAllowedBuilderSandboxUrl("https://khizr.local.attacker.example/collect"))
        assertFalse(isAllowedBuilderSandboxUrl("https://example.com/script.js"))
        assertFalse(isAllowedBuilderSandboxUrl("http://khizr.local/"))
        assertFalse(isAllowedBuilderSandboxUrl("file:///etc/passwd"))
    }

    @Test
    fun generateInstallDeviceId_returnsRandomFirestoreValidIdentifier() {
        val id1 = KhizrEntitlementRepository.generateInstallDeviceId()
        val id2 = KhizrEntitlementRepository.generateInstallDeviceId()
        val validRegex = Regex("^inst_[a-zA-Z0-9]{24}$")
        assertTrue("Expected valid install ID format, got: $id1", validRegex.matches(id1))
        assertTrue("Expected valid install ID format, got: $id2", validRegex.matches(id2))
        assertFalse("Each generated install ID should be random and unique", id1 == id2)
        assertFalse("Install ID must not use legacy and_ ANDROID_ID prefix", id1.startsWith("and_"))
    }

    @Test
    fun playStore_blocksTapTypeCaptureAndHierarchyScraping_allowsSafeNavigation() {
        val tapBilling = PlannedScreenAction(
            type = LiveScreenActionType.TAP,
            targetLabel = "Subscribe",
            stepDescription = "Tap Subscribe button"
        )
        val typeCard = PlannedScreenAction(
            type = LiveScreenActionType.TYPE_TEXT,
            targetLabel = "Card number",
            textInput = "4111",
            stepDescription = "Enter card"
        )
        val back = PlannedScreenAction(
            type = LiveScreenActionType.NAVIGATE_BACK,
            stepDescription = "Go back"
        )
        val guide = PlannedScreenAction(
            type = LiveScreenActionType.GUIDE_ONLY,
            stepDescription = "Complete billing manually"
        )

        assertTrue(KhizrSafetyGuard.isProtectedSensitivePackage("com.android.vending"))
        assertTrue(
            KhizrSafetyGuard.shouldBlockFrameCapture(
                isProtectedScreenActive = false,
                activePackage = "com.android.vending"
            )
        )
        assertEquals(
            LiveSafetyRisk.BLOCKED_RESTRICTED,
            KhizrSafetyGuard.evaluate(tapBilling, activePackage = "com.android.vending", screenSummary = "Billing sheet").risk
        )
        assertEquals(
            LiveSafetyRisk.BLOCKED_RESTRICTED,
            KhizrSafetyGuard.evaluate(typeCard, activePackage = "com.android.vending", screenSummary = "Payment dialog").risk
        )
        assertEquals(
            LiveSafetyRisk.SAFE,
            KhizrSafetyGuard.evaluate(back, activePackage = "com.android.vending", screenSummary = "Billing sheet").risk
        )
        assertEquals(
            LiveSafetyRisk.SAFE,
            KhizrSafetyGuard.evaluate(guide, activePackage = "com.android.vending", screenSummary = "Billing sheet").risk
        )

        val sampleElement = LiveUiElement(
            id = "el_1",
            role = "Button",
            label = "Buy",
            bounds = NormalizedBounds(0.1f, 0.7f, 0.9f, 0.8f),
            isClickable = true
        )
        try {
            KhizrAccessibilityStore.updateSnapshot("com.android.vending", listOf(sampleElement), hasProtectedNode = false)
            assertTrue(KhizrAccessibilityStore.isProtectedScreenActive.value)
            assertTrue(KhizrAccessibilityStore.visibleElements.value.isEmpty())
            assertTrue(
                KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = KhizrAccessibilityStore.activePackage.value
                )
            )
        } finally {
            KhizrAccessibilityStore.updateSnapshot("com.whatsapp", emptyList(), hasProtectedNode = false)
        }
    }

    @Test
    fun accessibilityStore_passwordNodeTriggersLiveScreenCaptureBlock() {
        val sampleElement = LiveUiElement(
            id = "pw_1",
            role = "EditText",
            label = "Protected Password Field",
            bounds = NormalizedBounds(0.1f, 0.3f, 0.9f, 0.4f),
            isEditable = true,
            isPasswordField = true
        )
        try {
            KhizrAccessibilityStore.updateSnapshot("com.android.chrome", listOf(sampleElement), hasProtectedNode = true)
            assertTrue(KhizrAccessibilityStore.isProtectedScreenActive.value)
            assertTrue(
                KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = KhizrAccessibilityStore.activePackage.value
                )
            )

            // Normal screen without protected node unblocks frame capture
            KhizrAccessibilityStore.updateSnapshot("com.android.chrome", emptyList(), hasProtectedNode = false)
            assertFalse(KhizrAccessibilityStore.isProtectedScreenActive.value)
            assertFalse(
                KhizrSafetyGuard.shouldBlockFrameCapture(
                    isProtectedScreenActive = KhizrAccessibilityStore.isProtectedScreenActive.value,
                    activePackage = KhizrAccessibilityStore.activePackage.value
                )
            )
        } finally {
            KhizrAccessibilityStore.updateSnapshot("com.whatsapp", emptyList(), hasProtectedNode = false)
        }
    }
}
