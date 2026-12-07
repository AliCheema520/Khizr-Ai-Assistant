package com.example.smart

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

private const val TAG = "KhizrAccessibilitySvc"

/**
 * Optional permission-based AccessibilityService for KHIZR Personal Full (debug) builds.
 * Excluded from public Google Play release builds.
 *
 * Security & Privacy guarantees:
 * - Only performs UI interactions or reads visible text when explicitly invoked by the user.
 * - Never records keystrokes or caches screen content in the background.
 * - Ignores password fields (isPassword), biometric/credential prompts, password managers, and banking/wallet apps.
 * - Provides immediate stop via disableSelf() when requested by the user.
 */
class KhizrAccessibilityService : AccessibilityService(), KhizrAccessibilityDelegate {

    companion object {
        private val RESTRICTED_PACKAGE_SUBSTRINGS = listOf(
            "com.android.systemui",
            "com.google.android.gms.auth",
            "com.android.vending.billing",
            "com.android.settings.password",
            "com.samsung.android.authfw",
            "com.oneplus.security",
            "com.miui.securitycenter",
            "com.lastpass",
            "com.x8bit.bitwarden",
            "com.onepassword",
            "keepass",
            "authenticator",
            "wallet",
            "paypal",
            "venmo",
            "easypaisa",
            "jazzcash",
            "nayapay",
            "sadapay",
            "hbl",
            "meezan",
            "ubldigital",
            "alfalah",
            "mcblive",
            "bank"
        )

        private val SENSITIVE_HINTS = listOf(
            "password",
            "passcode",
            "pin code",
            "mpin",
            "tpin",
            "cvv",
            "cvc",
            "card number",
            "iban",
            "account number",
            "routing",
            "otp",
            "verification code",
            "security code",
            "biometric",
            "fingerprint"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        KhizrAccessibilityBridge.attachService(
            service = this,
            activePackage = pkg,
            isProtected = isProtectedPackageOrWindow(pkg, rootInActiveWindow)
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
            ?: rootInActiveWindow?.packageName?.toString().orEmpty()
        if (pkg.isNotEmpty() && pkg != packageName) {
            val isProtected = isProtectedPackageOrWindow(pkg, rootInActiveWindow)
            KhizrAccessibilityBridge.updateForegroundWindow(pkg, isProtected)
        }
    }

    override fun onInterrupt() {
        KhizrAccessibilityBridge.setPausedByUser(true)
    }

    override fun onDestroy() {
        KhizrAccessibilityBridge.detachService("Accessibility Service disconnected.")
        super.onDestroy()
    }

    override fun stopServiceFromApp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { disableSelf() }
                .onFailure { err -> Log.w(TAG, "disableSelf failed: ${err.message}") }
        }
        KhizrAccessibilityBridge.detachService("Accessibility Service stopped by user.")
    }

    override fun performScroll(forward: Boolean): AccessibilityActionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityActionResult.Failure("No active app window available to scroll.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isProtectedPackageOrWindow(pkg, root)) {
            return AccessibilityActionResult.BlockedProtectedWindow(
                "Current window contains protected, financial, or credential fields and cannot be scrolled by KHIZR."
            )
        }

        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = findFirstNode(root) { node ->
            node.isScrollable && node.actionList.any { it.id == action }
        } ?: findFirstNode(root) { it.isScrollable }

        if (scrollable == null) {
            return AccessibilityActionResult.Failure("No scrollable view found on the current screen.")
        }
        val ok = scrollable.performAction(action)
        return if (ok) {
            AccessibilityActionResult.Success(if (forward) "Scrolled down." else "Scrolled up.")
        } else {
            AccessibilityActionResult.Failure("The current app did not accept the scroll request.")
        }
    }

    override fun performClickByText(targetText: String): AccessibilityActionResult {
        val query = targetText.trim()
        if (query.isEmpty()) return AccessibilityActionResult.Failure("Specify which button or item to tap.")

        val root = rootInActiveWindow
            ?: return AccessibilityActionResult.Failure("No active app window available.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isProtectedPackageOrWindow(pkg, root)) {
            return AccessibilityActionResult.BlockedProtectedWindow(
                "Protected screen detected; KHIZR will not tap controls on security, banking, or credential screens."
            )
        }

        val candidates = collectNodes(root).filter { node ->
            !node.isPassword && (
                node.text?.toString()?.contains(query, ignoreCase = true) == true ||
                    node.contentDescription?.toString()?.contains(query, ignoreCase = true) == true
                )
        }

        val chosen = candidates.firstOrNull { node ->
            val label = node.text?.toString() ?: node.contentDescription?.toString().orEmpty()
            label.equals(query, ignoreCase = true)
        } ?: candidates.firstOrNull()

        if (chosen == null) {
            return AccessibilityActionResult.Failure("Could not find a visible item matching \"$query\".")
        }

        val clickableTarget = findClickableAncestorOrSelf(chosen)
            ?: return AccessibilityActionResult.Failure("\"$query\" was found, but this control does not allow accessibility clicks.")

        val clicked = clickableTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return if (clicked) {
            AccessibilityActionResult.Success("Selected \"$query\".")
        } else {
            AccessibilityActionResult.Failure("Unable to click \"$query\" on this app interface.")
        }
    }

    override fun performInputAndSearch(query: String, submitSearch: Boolean): AccessibilityActionResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return AccessibilityActionResult.Failure("Search query is empty.")

        val root = rootInActiveWindow
            ?: return AccessibilityActionResult.Failure("No active app window available.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isProtectedPackageOrWindow(pkg, root)) {
            return AccessibilityActionResult.BlockedProtectedWindow(
                "Protected screen detected; KHIZR cannot enter text on restricted screens."
            )
        }

        var editNode = findFirstNode(root) { node ->
            node.isEditable && !node.isPassword && node.isVisibleToUser
        }

        if (editNode == null && submitSearch) {
            val searchTrigger = findFirstNode(root) { node ->
                !node.isPassword && node.isVisibleToUser && (
                    node.contentDescription?.toString()?.contains("search", ignoreCase = true) == true ||
                        node.text?.toString()?.contains("search", ignoreCase = true) == true
                    )
            }
            val clickableTrigger = searchTrigger?.let { findClickableAncestorOrSelf(it) }
            if (clickableTrigger != null) {
                clickableTrigger.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                Thread.sleep(450)
                val updatedRoot = rootInActiveWindow
                if (updatedRoot != null) {
                    editNode = findFirstNode(updatedRoot) { node ->
                        node.isEditable && !node.isPassword && node.isVisibleToUser
                    }
                }
            }
        }

        val targetInput = editNode
            ?: return AccessibilityActionResult.Failure("No editable search or text field is open on this screen.")

        targetInput.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanQuery)
        }
        val typed = targetInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!typed) {
            return AccessibilityActionResult.Failure("This app blocked automated text input.")
        }

        if (submitSearch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            targetInput.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }

        return AccessibilityActionResult.Success(
            if (submitSearch) "Entered \"$cleanQuery\" and submitted search." else "Entered \"$cleanQuery\"."
        )
    }

    override fun performGlobalNavigation(globalAction: Int): AccessibilityActionResult {
        val ok = performGlobalAction(globalAction)
        return if (ok) {
            AccessibilityActionResult.Success("Completed system navigation action.")
        } else {
            AccessibilityActionResult.Failure("Android declined the requested navigation action.")
        }
    }

    override fun readVisibleScreenSummary(): AccessibilityActionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityActionResult.Failure("No active window is visible to read.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isProtectedPackageOrWindow(pkg, root)) {
            return AccessibilityActionResult.BlockedProtectedWindow(
                "Protected, banking, password, or restricted screen content cannot be read by KHIZR."
            )
        }

        val snippets = linkedSetOf<String>()
        for (node in collectNodes(root)) {
            if (!node.isVisibleToUser || node.isPassword) continue
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val value = text.ifBlank { desc }
            if (value.length in 2..160 && !containsSensitiveKeyword(value)) {
                snippets.add(value)
                if (snippets.size >= 35) break
            }
        }

        if (snippets.isEmpty()) {
            return AccessibilityActionResult.Failure(
                "No readable non-sensitive text was exposed by the current window ($pkg)."
            )
        }

        return AccessibilityActionResult.Success(
            "Visible window ($pkg):\n" + snippets.joinToString("\n")
        )
    }

    private fun isProtectedPackageOrWindow(pkg: String, root: AccessibilityNodeInfo?): Boolean {
        val lowerPkg = pkg.lowercase(Locale.ROOT)
        if (RESTRICTED_PACKAGE_SUBSTRINGS.any { lowerPkg.startsWith(it) || lowerPkg.contains(it) }) {
            return true
        }
        if (root == null) return false
        return findFirstNode(root) { node ->
            node.isPassword
        } != null
    }

    private fun containsSensitiveKeyword(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        return SENSITIVE_HINTS.any { it in lower }
    }

    private fun findClickableAncestorOrSelf(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable) return cur
            cur = cur.parent
            depth++
        }
        return null
    }

    private fun findFirstNode(
        root: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 220) {
            val node = queue.removeFirst()
            visited++
            if (predicate(node)) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && out.size < 220) {
            val node = queue.removeFirst()
            out.add(node)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return out
    }
}
