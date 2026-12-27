package com.example.live

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class ScreenActionExecutionResult(
    val dispatched: Boolean,
    val verifiedChanged: Boolean,
    val message: String,
    val activePackageAfter: String = ""
)

/**
 * Pure-Kotlin state bridge between [KhizrAccessibilityService] and the Live Interaction Coordinator.
 * Never records or uploads UI trees; operates strictly while the user keeps Live Session active.
 */
object KhizrAccessibilityStore {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _activePackage = MutableStateFlow("")
    val activePackage: StateFlow<String> = _activePackage.asStateFlow()

    private val _visibleElements = MutableStateFlow<List<LiveUiElement>>(emptyList())
    val visibleElements: StateFlow<List<LiveUiElement>> = _visibleElements.asStateFlow()

    private val _isProtectedScreenActive = MutableStateFlow(false)
    val isProtectedScreenActive: StateFlow<Boolean> = _isProtectedScreenActive.asStateFlow()

    private val _manualInterruptionEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val manualInterruptionEvents: SharedFlow<String> = _manualInterruptionEvents.asSharedFlow()

    @Volatile
    var isLiveSessionMonitoring: Boolean = false

    @Volatile
    var agentActionInFlightUntilMs: Long = 0L

    @Volatile
    internal var activeService: KhizrAccessibilityService? = null

    fun setServiceConnected(service: KhizrAccessibilityService?) {
        activeService = service
        _isConnected.value = service != null
        if (service == null) {
            _visibleElements.value = emptyList()
            _isProtectedScreenActive.value = false
        }
    }

    internal fun setProtectedScreenActive(pkg: String, isProtected: Boolean) {
        if (pkg.isNotBlank()) _activePackage.value = pkg
        _isProtectedScreenActive.value = isProtected
        if (isProtected) {
            _visibleElements.value = emptyList()
        }
    }

    internal fun updateSnapshot(pkg: String, elements: List<LiveUiElement>, hasProtectedNode: Boolean = false) {
        if (pkg.isNotBlank()) _activePackage.value = pkg
        val pkgProtected = KhizrSafetyGuard.isProtectedSensitivePackage(pkg)
        _isProtectedScreenActive.value = pkgProtected || hasProtectedNode
        _visibleElements.value = if (pkgProtected) emptyList() else elements.take(40)
    }

    internal fun emitManualInterruptionIfUserInitiated(eventType: Int, pkg: String, nowMs: Long = System.currentTimeMillis()) {
        if (!isLiveSessionMonitoring) return
        if (nowMs <= agentActionInFlightUntilMs) return
        if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED || eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            _manualInterruptionEvents.tryEmit(
                "Manual interaction detected in ${pkg.substringAfterLast('.').ifBlank { "app" }} — agent paused."
            )
        }
    }

    fun computeElementsSignature(elements: List<LiveUiElement>): Int {
        return elements.joinToString("|") {
            "${it.role}:${it.label.take(24)}:${(it.bounds.left * 20).toInt()},${(it.bounds.top * 20).toInt()}"
        }.hashCode()
    }

    fun findBestMatchingElement(
        queryLabel: String,
        elements: List<LiveUiElement>
    ): LiveUiElement? {
        val clean = queryLabel.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return null
        return elements.firstOrNull { it.label.trim().lowercase(Locale.ROOT) == clean }
            ?: elements.firstOrNull { it.label.lowercase(Locale.ROOT).contains(clean) }
            ?: elements.firstOrNull { clean.contains(it.label.trim().lowercase(Locale.ROOT)) && it.label.length >= 3 }
    }

    fun isAccessibilityEnabledInSettings(context: Context): Boolean {
        val expected = ComponentName(context, KhizrAccessibilityService::class.java).flattenToString()
        val enabled = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        if (enabled.isBlank()) return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    fun openAccessibilitySettings(context: Context): Result<Unit> = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun executeAction(
        action: PlannedScreenAction,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): ScreenActionExecutionResult {
        val svc = activeService
            ?: return ScreenActionExecutionResult(
                dispatched = false,
                verifiedChanged = false,
                message = "Accessibility control is not enabled. Enable KHIZR Screen Assistant in Android Settings or follow the visual guide manually."
            )

        agentActionInFlightUntilMs = System.currentTimeMillis() + 900L
        return svc.performAuthorizedAction(action, screenWidthPx, screenHeightPx)
    }
}

/**
 * Strictly opt-in Android AccessibilityService for supervised Live Interaction.
 * - Never performs hidden monitoring when no live session is active.
 * - Never bypasses password/PIN/OTP fields or security dialogs.
 * - Immediately pauses agent actions when manual user input is detected.
 */
class KhizrAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        KhizrAccessibilityStore.setServiceConnected(this)
    }

    override fun onDestroy() {
        KhizrAccessibilityStore.setServiceConnected(null)
        super.onDestroy()
    }

    override fun onInterrupt() {
        KhizrAccessibilityStore.emitManualInterruptionIfUserInitiated(
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            KhizrAccessibilityStore.activePackage.value
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == packageName) return

        // Only inspect screen hierarchy while the user explicitly started a Live Session
        if (!KhizrAccessibilityStore.isLiveSessionMonitoring) return

        KhizrAccessibilityStore.emitManualInterruptionIfUserInitiated(event.eventType, pkg)

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            refreshVisibleElements(pkg)
        }
    }

    fun refreshVisibleElements(pkgHint: String = ""): List<LiveUiElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val pkg = pkgHint.ifBlank { root.packageName?.toString().orEmpty() }
        // Never scrape UI hierarchy from protected banking, wallet, authenticator, or security screens
        if (KhizrSafetyGuard.isProtectedSensitivePackage(pkg)) {
            KhizrAccessibilityStore.setProtectedScreenActive(pkg, true)
            return emptyList()
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1).toFloat()
        val h = dm.heightPixels.coerceAtLeast(1).toFloat()
        val list = mutableListOf<LiveUiElement>()
        val rect = Rect()
        var foundPasswordNode = false

        fun visit(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || list.size >= 40) return
            if (node.isPassword) foundPasswordNode = true
            val label = (node.text?.toString() ?: node.contentDescription?.toString()).orEmpty().trim()
            val interesting = node.isClickable || node.isEditable || node.isPassword ||
                (label.isNotBlank() && label.length <= 64)
            if (interesting && node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                val norm = NormalizedBounds(
                    left = (rect.left / w).coerceIn(0f, 1f),
                    top = (rect.top / h).coerceIn(0f, 1f),
                    right = (rect.right / w).coerceIn(0f, 1f),
                    bottom = (rect.bottom / h).coerceIn(0f, 1f)
                )
                if (norm.isValid()) {
                    list.add(
                        LiveUiElement(
                            id = "node_${list.size}",
                            role = node.className?.toString()?.substringAfterLast('.').orEmpty().ifBlank { "View" },
                            label = if (node.isPassword) "Protected Password Field" else label.ifBlank { "Control" },
                            bounds = norm,
                            isClickable = node.isClickable,
                            isEditable = node.isEditable,
                            isPasswordField = node.isPassword
                        )
                    )
                }
            }
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) {
                    visit(child, depth + 1)
                }
            }
        }

        runCatching { visit(root, 0) }
        KhizrAccessibilityStore.updateSnapshot(pkg, list, hasProtectedNode = foundPasswordNode)
        return list
    }

    internal fun performAuthorizedAction(
        action: PlannedScreenAction,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): ScreenActionExecutionResult {
        val beforePkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        val beforeElements = refreshVisibleElements(beforePkg)
        val beforeSig = KhizrAccessibilityStore.computeElementsSignature(beforeElements)

        // Defense-in-depth: enforce KhizrSafetyGuard directly inside the AccessibilityService
        val hasPasswordFieldOnScreen = beforeElements.any { it.isPasswordField }
        val targetIsPassword = beforeElements.any {
            it.isPasswordField &&
                action.targetLabel.isNotBlank() &&
                it.label.equals(action.targetLabel, ignoreCase = true)
        }
        val guardDecision = KhizrSafetyGuard.evaluate(
            action = action,
            activePackage = beforePkg,
            screenSummary = "",
            targetIsPasswordField = targetIsPassword,
            screenHasPasswordField = hasPasswordFieldOnScreen
        )
        if (guardDecision.risk == LiveSafetyRisk.BLOCKED_RESTRICTED) {
            return ScreenActionExecutionResult(
                dispatched = false,
                verifiedChanged = false,
                message = guardDecision.reason,
                activePackageAfter = beforePkg
            )
        }

        val dispatched = when (action.type) {
            LiveScreenActionType.NAVIGATE_BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            LiveScreenActionType.SCROLL_DOWN -> performScroll(forward = true, screenWidthPx, screenHeightPx)
            LiveScreenActionType.SCROLL_UP -> performScroll(forward = false, screenWidthPx, screenHeightPx)
            LiveScreenActionType.TAP -> performTap(action, beforeElements, screenWidthPx, screenHeightPx)
            LiveScreenActionType.TYPE_TEXT -> performTypeText(action)
            LiveScreenActionType.GUIDE_ONLY,
            LiveScreenActionType.WAIT,
            LiveScreenActionType.STOP,
            LiveScreenActionType.OPEN_APP -> false
        }

        if (!dispatched) {
            return ScreenActionExecutionResult(
                dispatched = false,
                verifiedChanged = false,
                message = "Could not perform \"${action.stepDescription.ifBlank { action.type.name }}\" on the current screen. This app may restrict automated interaction — please follow the visual highlight manually.",
                activePackageAfter = beforePkg
            )
        }

        // Wait briefly to observe whether UI state actually changed (honest verification!)
        runCatching { Thread.sleep(320L) }
        val afterPkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        val afterElements = refreshVisibleElements(afterPkg)
        val afterSig = KhizrAccessibilityStore.computeElementsSignature(afterElements)
        val verified = afterPkg != beforePkg || afterSig != beforeSig

        return ScreenActionExecutionResult(
            dispatched = true,
            verifiedChanged = verified,
            message = if (verified) {
                "Action verified: screen updated after \"${action.stepDescription.ifBlank { action.targetLabel }}\"."
            } else {
                "Action dispatched, but the screen looks unchanged. Please verify the result manually."
            },
            activePackageAfter = afterPkg
        )
    }

    private fun performTap(
        action: PlannedScreenAction,
        elements: List<LiveUiElement>,
        w: Int,
        h: Int
    ): Boolean {
        val targetMatch = KhizrAccessibilityStore.findBestMatchingElement(action.targetLabel, elements)
        if (targetMatch?.isPasswordField == true) return false
        val normX = action.targetX ?: targetMatch?.bounds?.centerX ?: return false
        val normY = action.targetY ?: targetMatch?.bounds?.centerY ?: return false
        if (KhizrSafetyGuard.isTapInsideProtectedNode(normX, normY, elements)) return false

        // Duplicate-click protection
        val clickKey = "${action.targetLabel}|${(normX * 20).toInt()},${(normY * 20).toInt()}"
        if (!KhizrLiveScreenStreamEngine.shouldAllowActionClick(clickKey)) {
            return false
        }

        val px = (normX.coerceIn(0.02f, 0.98f) * w)
        val py = (normY.coerceIn(0.02f, 0.98f) * h)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun performTypeText(action: PlannedScreenAction): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root, action.targetLabel) ?: return false
        if (target.isPassword) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.textInput)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findEditableNode(root: AccessibilityNodeInfo, labelHint: String): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var fallbackEditable: AccessibilityNodeInfo? = null
        val lowerHint = labelHint.trim().lowercase(Locale.ROOT)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable && !node.isPassword && node.isVisibleToUser) {
                if (node.isFocused) return node
                val nodeText = (node.hintText?.toString() ?: node.text?.toString() ?: node.contentDescription?.toString()).orEmpty()
                if (lowerHint.isNotBlank() && nodeText.lowercase(Locale.ROOT).contains(lowerHint)) {
                    return node
                }
                if (fallbackEditable == null) fallbackEditable = node
            }
            for (i in 0 until node.childCount) {
                runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return fallbackEditable
    }

    private fun performScroll(forward: Boolean, w: Int, h: Int): Boolean {
        val startX = w * 0.5f
        val startY = if (forward) h * 0.72f else h * 0.30f
        val endY = if (forward) h * 0.28f else h * 0.74f
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
