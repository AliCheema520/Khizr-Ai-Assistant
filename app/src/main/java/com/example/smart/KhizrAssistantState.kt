package com.example.smart

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Live state of the optional Phase 2 AccessibilityService.
 */
data class AccessibilityBridgeState(
    val isServiceConnected: Boolean = false,
    val isPausedByUser: Boolean = false,
    val activePackage: String = "",
    val isProtectedWindow: Boolean = false,
    val lastStatusNote: String = "Optional Accessibility Service is not enabled."
) {
    val isReadyForInteraction: Boolean
        get() = isServiceConnected && !isPausedByUser && !isProtectedWindow
}

sealed interface AccessibilityActionResult {
    data class Success(val detail: String) : AccessibilityActionResult
    data class BlockedProtectedWindow(val reason: String) : AccessibilityActionResult
    data class Failure(val reason: String) : AccessibilityActionResult
}

interface KhizrAccessibilityDelegate {
    fun performScroll(forward: Boolean): AccessibilityActionResult
    fun performClickByText(targetText: String): AccessibilityActionResult
    fun performInputAndSearch(query: String, submitSearch: Boolean): AccessibilityActionResult
    fun performGlobalNavigation(globalAction: Int): AccessibilityActionResult
    fun readVisibleScreenSummary(): AccessibilityActionResult
    fun stopServiceFromApp()
}

/**
 * Thread-safe bridge between KhizrAccessibilityService and ViewModel/UI/AutomationEngine.
 * Never buffers passive screen snapshots in memory; screen text is read strictly on explicit request.
 */
object KhizrAccessibilityBridge {
    private val _state = MutableStateFlow(AccessibilityBridgeState())
    val state: StateFlow<AccessibilityBridgeState> = _state.asStateFlow()

    @Volatile
    private var delegate: KhizrAccessibilityDelegate? = null

    fun attachService(
        service: KhizrAccessibilityDelegate,
        activePackage: String = "",
        isProtected: Boolean = false
    ) {
        delegate = service
        _state.value = AccessibilityBridgeState(
            isServiceConnected = true,
            isPausedByUser = false,
            activePackage = activePackage,
            isProtectedWindow = isProtected,
            lastStatusNote = "Accessibility Helper active (responds only to your commands)."
        )
    }

    fun updateForegroundWindow(packageName: String, isProtected: Boolean) {
        val current = _state.value
        if (!current.isServiceConnected) return
        _state.value = current.copy(
            activePackage = packageName,
            isProtectedWindow = isProtected
        )
    }

    fun detachService(reason: String = "Accessibility Service disabled.") {
        delegate = null
        _state.value = AccessibilityBridgeState(
            isServiceConnected = false,
            isPausedByUser = false,
            activePackage = "",
            isProtectedWindow = false,
            lastStatusNote = reason
        )
    }

    fun setPausedByUser(paused: Boolean) {
        val current = _state.value
        _state.value = current.copy(
            isPausedByUser = paused,
            lastStatusNote = if (paused) {
                "Accessibility interaction paused by user."
            } else if (current.isServiceConnected) {
                "Accessibility Helper active."
            } else {
                current.lastStatusNote
            }
        )
    }

    fun stopImmediately() {
        val activeDelegate = delegate
        if (activeDelegate != null) {
            setPausedByUser(true)
            runCatching { activeDelegate.stopServiceFromApp() }
        } else {
            detachService("Accessibility Service stopped.")
        }
    }

    fun executeIfPermitted(action: (KhizrAccessibilityDelegate) -> AccessibilityActionResult): AccessibilityActionResult {
        val current = _state.value
        val active = delegate
        if (!current.isServiceConnected || active == null) {
            return AccessibilityActionResult.Failure(
                "KHIZR Screen Assistant is not enabled. Enable it in Android Accessibility Settings when you want screen interaction."
            )
        }
        if (current.isPausedByUser) {
            return AccessibilityActionResult.Failure(
                "Accessibility interaction is currently paused by you. Tap Resume in Mobile Control to allow screen actions."
            )
        }
        if (current.isProtectedWindow) {
            return AccessibilityActionResult.BlockedProtectedWindow(
                "Protected or credential screen detected; KHIZR will not read or automate restricted windows."
            )
        }
        return action(active)
    }
}

/**
 * Phase 3 notification item from user-selected packages only.
 */
data class KhizrNotificationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long,
    val canReply: Boolean = false
)

data class PendingNotificationReply(
    val notificationKey: String,
    val appName: String,
    val title: String,
    val replyText: String
)

fun interface KhizrNotificationReplyExecutor {
    fun sendReply(replyText: String): Result<Unit>
}

interface KhizrNotificationSyncDelegate {
    fun refreshFromAllowedPackages()
}

/**
 * Thread-safe bridge for NotificationListenerService.
 * Strictly stores notifications ONLY for packages present in [allowedPackages].
 */
object KhizrNotificationBridge {
    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _notifications = MutableStateFlow<List<KhizrNotificationItem>>(emptyList())
    val notifications: StateFlow<List<KhizrNotificationItem>> = _notifications.asStateFlow()

    @Volatile
    private var allowedPackages: Set<String> = emptySet()

    @Volatile
    private var syncDelegate: KhizrNotificationSyncDelegate? = null

    private val replyExecutors = ConcurrentHashMap<String, KhizrNotificationReplyExecutor>()

    fun attachService(delegate: KhizrNotificationSyncDelegate) {
        syncDelegate = delegate
        _isServiceConnected.value = true
        delegate.refreshFromAllowedPackages()
    }

    fun detachService() {
        syncDelegate = null
        _isServiceConnected.value = false
        _notifications.value = emptyList()
        replyExecutors.clear()
    }

    fun updateAllowedPackages(packages: Set<String>) {
        allowedPackages = packages
        // Immediately purge notifications from any unselected apps
        val filtered = _notifications.value.filter { it.packageName in packages }
        _notifications.value = filtered
        replyExecutors.keys.retainAll(filtered.map { it.key }.toSet())
        syncDelegate?.refreshFromAllowedPackages()
    }

    fun getAllowedPackages(): Set<String> = allowedPackages

    private val SENSITIVE_NOTIFICATION_REGEX = Regex(
        "(?iu)(?:\\b(?:otp|one[-\\s]?time\\s+password|verification\\s+code|auth(?:entication)?\\s+code|security\\s+code|2fa|cvv|cvc|mpin|tpin|atm\\s+pin|(?:use|enter|your|card|upi|bank)\\s+pin|pin\\s*(?::|is|#|\\d{3,8})|debit\\s+card|credit\\s+card|password\\s+reset|do\\s+not\\s+share\\s+(?:this\\s+)?code)\\b|کوڈ|او\\s*ٹی\\s*پی|پاس\\s*ورڈ)"
    )

    fun isSensitiveCredentialOrOtp(title: String, text: String): Boolean {
        val combined = "$title\n$text".trim()
        if (combined.isEmpty()) return false
        return SENSITIVE_NOTIFICATION_REGEX.containsMatchIn(combined)
    }

    fun replaceFilteredNotifications(
        items: List<KhizrNotificationItem>,
        executors: Map<String, KhizrNotificationReplyExecutor>
    ) {
        val allowed = allowedPackages
        val strictItems = items
            .filter { it.packageName in allowed && !isSensitiveCredentialOrOtp(it.title, it.text) }
            .sortedByDescending { it.timestampMs }
            .take(40)
        val validKeys = strictItems.map { it.key }.toSet()
        replyExecutors.clear()
        executors.forEach { (k, exec) ->
            if (k in validKeys) replyExecutors[k] = exec
        }
        _notifications.value = strictItems
    }

    fun sendConfirmedReply(notificationKey: String, replyText: String): Result<Unit> {
        val executor = replyExecutors[notificationKey]
            ?: return Result.failure(IllegalStateException("This notification no longer supports direct reply."))
        return executor.sendReply(replyText)
    }
}

/**
 * Phase 5 Automation step and live execution models.
 */
enum class AutomationStepStatus {
    PENDING,
    RUNNING,
    WAITING_CONFIRMATION,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class AutomationActionType {
    OPEN_APP,
    SEARCH_IN_APP,
    SCROLL_DOWN,
    SCROLL_UP,
    CLICK_TARGET,
    NAVIGATE_BACK,
    NAVIGATE_HOME,
    NAVIGATE_RECENTS,
    READ_SCREEN,
    READ_NOTIFICATIONS,
    SET_VOLUME,
    SET_BRIGHTNESS,
    SET_DND,
    SET_TORCH,
    OPEN_WIFI_PANEL,
    OPEN_BLUETOOTH_SETTINGS
}

data class AutomationStep(
    val id: Int,
    val type: AutomationActionType,
    val description: String,
    val argument: String = "",
    val numericArg: Int? = null,
    val boolArg: Boolean? = null,
    val requiresConfirmation: Boolean = false,
    val status: AutomationStepStatus = AutomationStepStatus.PENDING
)

data class AutomationExecutionState(
    val isRunning: Boolean = false,
    val currentGoal: String = "",
    val steps: List<AutomationStep> = emptyList(),
    val currentStepIndex: Int = -1,
    val pendingConfirmationStep: AutomationStep? = null,
    val statusNote: String = ""
)
