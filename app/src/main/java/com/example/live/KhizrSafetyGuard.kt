package com.example.live

import java.util.Locale

/**
 * Safety & Policy Guard operating before every Live Interaction action.
 * Blocks restricted security/auth/CAPTCHA bypasses and enforces explicit user confirmation
 * before consequential actions (sending, calling, purchasing, deleting, account changes).
 */
object KhizrSafetyGuard {

    private val RESTRICTED_PATTERNS = listOf(
        Regex("(?iu)\\b(captcha|recaptcha|hcaptcha|turnstile|i'?m not a robot)\\b"),
        Regex("(?iu)\\b(bypass\\s+(login|auth|security|password|pin|otp|2fa)|crack\\s+password|hack\\s+account)\\b"),
        Regex("(?iu)\\b(one[- ]time\\s+pass(word|code)|verification\\s+code|enter\\s+(pin|otp|cvv))\\b")
    )

    private val SENSITIVE_ACTION_KEYWORDS = listOf(
        "send", "bhejo", "pay", "purchase", "buy", "checkout", "order", "confirm order",
        "delete", "remove", "erase", "uninstall", "factory reset", "transfer", "wire",
        "publish", "post", "submit", "sign out", "logout", "deactivate", "call",
        "share", "password", "security", "permission", "payment", "khareed", "hatao",
        "بھیجو", "حذف", "ادائیگی", "خرید", "کال"
    )

    private val BLOCKED_PACKAGES = setOf(
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        "com.android.vending" // Play Store purchases require explicit manual user tap
    )

    fun evaluate(
        action: PlannedScreenAction,
        activePackage: String,
        screenSummary: String,
        targetIsPasswordField: Boolean = false
    ): SafetyDecision {
        val combinedText = listOf(
            action.targetLabel,
            action.textInput,
            action.stepDescription,
            screenSummary
        ).joinToString(" ").lowercase(Locale.ROOT)

        // 1. Hard blocks (no override permitted)
        if (targetIsPasswordField) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Password / PIN fields are protected. Please type sensitive credentials manually."
            )
        }
        if (RESTRICTED_PATTERNS.any { it.containsMatchIn(combinedText) }) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Restricted security or authentication screen detected (CAPTCHA / OTP / login bypass blocked). Please complete this step manually."
            )
        }
        if (action.type == LiveScreenActionType.TAP && activePackage in BLOCKED_PACKAGES &&
            (combinedText.contains("buy") || combinedText.contains("install") || combinedText.contains("pay") || combinedText.contains("code"))
        ) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Purchases and authenticator codes require manual user interaction."
            )
        }

        // 2. Always preserve model-flagged blocks/confirmations
        if (action.safetyRisk == LiveSafetyRisk.BLOCKED_RESTRICTED) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = action.safetyReason.ifBlank { "This action is restricted for your safety." }
            )
        }

        // 3. Read-only / safe navigation actions
        if (action.type in setOf(
                LiveScreenActionType.GUIDE_ONLY,
                LiveScreenActionType.WAIT,
                LiveScreenActionType.STOP,
                LiveScreenActionType.SCROLL_DOWN,
                LiveScreenActionType.SCROLL_UP,
                LiveScreenActionType.NAVIGATE_BACK
            )
        ) {
            return SafetyDecision(LiveSafetyRisk.SAFE, "")
        }

        // 4. Consequential actions require explicit user confirmation
        if (action.safetyRisk == LiveSafetyRisk.NEEDS_CONFIRMATION ||
            SENSITIVE_ACTION_KEYWORDS.any { combinedText.contains(it) }
        ) {
            return SafetyDecision(
                risk = LiveSafetyRisk.NEEDS_CONFIRMATION,
                reason = action.safetyReason.ifBlank {
                    "Confirm before KHIZR executes \"${action.stepDescription.ifBlank { action.targetLabel }}\"."
                }
            )
        }

        return SafetyDecision(LiveSafetyRisk.SAFE, "")
    }
}

data class SafetyDecision(
    val risk: LiveSafetyRisk,
    val reason: String
)
