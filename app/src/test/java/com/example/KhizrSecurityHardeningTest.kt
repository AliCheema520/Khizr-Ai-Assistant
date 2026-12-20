package com.example

import com.example.live.KhizrSafetyGuard
import com.example.live.LiveSafetyRisk
import com.example.live.LiveScreenActionType
import com.example.live.LiveUiElement
import com.example.live.NormalizedBounds
import com.example.live.PlannedScreenAction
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
}
