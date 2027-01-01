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
        Regex("(?iu)\\b(one[- ]time\\s+pass(word|code)|verification\\s+code|enter\\s+(pin|otp|cvv)|otp\\s+code|pin\\s+code|password\\s+(daalo|likho|enter))\\b"),
        Regex("(پاس\\s*ورڈ|پن\\s*کوڈ|تصدیقی\\s*کوڈ)")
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
        "com.android.vending", // Play Store purchases require explicit manual user tap
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.keychain",
        "com.google.android.gms.auth",
        "com.agilebits.onepassword",
        "com.x8bit.bitwarden",
        "com.lastpass.lpandroid",
        "com.dashlane",
        "keepass2android.keepass2android"
    )

    // Strict segment-based matching avoids false positives on normal apps (e.g., WhatsApp, YouTube, Settings)
    private val SENSITIVE_PACKAGE_TOKENS = listOf(
        "authenticator", "password", "passkey", "keychain", "credential", "biometric",
        "banking", ".bank", "bank.", "mobibank", "mobilebank", "ibanking",
        "wallet", "jazzcash", "easypaisa", "sadapay", "nayapay", "hblmobile",
        "meezan", "ubldigital", "alfalah", "mcbmobile", "paypal", "paytm",
        "phonepe", "paisa", "upi", "gpay", "cashapp", "venmo", "revolut", "stripe",
        "binance", "coinbase", "metamask", "trustwallet", "myhbl", "alfapay",
        "konnect", "raast", "payoneer", "skrill", "wise"
    )

    private val NON_SENSITIVE_ALLOWLIST = setOf(
        "com.aistudio.khizr.kzrmqx",
        "com.aistudio.khizr.kzrmqx.play",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.youtube",
        "com.android.settings",
        "com.android.chrome",
        "com.google.android.gm",
        "com.google.android.apps.maps",
        "com.spotify.music"
    )

    /**
     * Returns true when [packageName] belongs to an authenticator, password manager,
     * Android permission/security prompt, or recognized banking/payment/wallet app.
     */
    fun isProtectedSensitivePackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isEmpty() || pkg in NON_SENSITIVE_ALLOWLIST) return false
        if (pkg in BLOCKED_PACKAGES) return true
        return SENSITIVE_PACKAGE_TOKENS.any { pkg.contains(it) }
    }

    /**
     * Returns true when normalized tap coordinates ([normX], [normY]) fall inside any visible password field.
     */
    fun isTapInsideProtectedNode(
        normX: Float,
        normY: Float,
        elements: List<LiveUiElement>
    ): Boolean {
        return elements.any { el ->
            el.isPasswordField &&
                normX in el.bounds.left..el.bounds.right &&
                normY in el.bounds.top..el.bounds.bottom
        }
    }

    /**
     * Returns true when live screen capture or cloud frame upload must be paused
     * because either a protected node/flag is active or the foreground app is sensitive.
     */
    fun shouldBlockFrameCapture(
        isProtectedScreenActive: Boolean,
        activePackage: String,
        hasVisiblePasswordField: Boolean = false
    ): Boolean {
        return isProtectedScreenActive ||
            hasVisiblePasswordField ||
            isProtectedSensitivePackage(activePackage)
    }

    fun evaluate(
        action: PlannedScreenAction,
        activePackage: String,
        screenSummary: String,
        targetIsPasswordField: Boolean = false,
        screenHasPasswordField: Boolean = false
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
        if (screenHasPasswordField &&
            action.type in setOf(LiveScreenActionType.TAP, LiveScreenActionType.TYPE_TEXT)
        ) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Password / PIN screen detected. Automated taps and typing are paused so you can enter credentials manually."
            )
        }
        if (action.type in setOf(LiveScreenActionType.TAP, LiveScreenActionType.TYPE_TEXT) &&
            isProtectedSensitivePackage(activePackage)
        ) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Protected banking, wallet, store billing, authenticator, or security screen detected. Please complete this step manually."
            )
        }
        if (RESTRICTED_PATTERNS.any { it.containsMatchIn(combinedText) }) {
            return SafetyDecision(
                risk = LiveSafetyRisk.BLOCKED_RESTRICTED,
                reason = "Restricted security or authentication screen detected (CAPTCHA / OTP / login bypass blocked). Please complete this step manually."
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
