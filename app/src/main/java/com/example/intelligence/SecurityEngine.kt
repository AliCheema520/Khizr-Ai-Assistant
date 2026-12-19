package com.example.intelligence

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.smart.AutomationActionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SecurityActionOutcome {
    EXECUTED,
    AWAITING_CONFIRMATION,
    BLOCKED_PERMISSION,
    REJECTED_BY_USER,
    FAILED
}

data class SecurityActionAuditEntry(
    val id: Long,
    val timestampMs: Long,
    val category: String,
    val actionName: String,
    val outcome: SecurityActionOutcome,
    val detail: String
)

data class KhizrPermissionSnapshot(
    val microphoneGranted: Boolean,
    val notificationsGranted: Boolean,
    val coarseLocationGranted: Boolean,
    val canWriteSystemSettings: Boolean,
    val dndPolicyGranted: Boolean,
    val contactsGranted: Boolean = false,
    val notificationReaderEnabled: Boolean = false,
    val screenCaptureActive: Boolean = false
) {
    val missingCorePermissions: List<String>
        get() = buildList {
            if (!microphoneGranted) add(Manifest.permission.RECORD_AUDIO)
            if (!notificationsGranted) add("android.permission.POST_NOTIFICATIONS")
        }
}

/**
 * Pure-Kotlin Security Engine logic: evaluates confirmation requirements, checks permission readiness,
 * and maintains a bounded thread-safe audit trail of KHIZR actions.
 */
object SecurityPolicyEvaluator {

    private val consequentialTypes = setOf(
        AutomationActionType.COMPOSE_WHATSAPP,
        AutomationActionType.COMPOSE_EMAIL,
        AutomationActionType.COMPOSE_SMS,
        AutomationActionType.DIAL_NUMBER_DRAFT,
        AutomationActionType.PREPARE_CONTACT_REPLY,
        AutomationActionType.CALL_CONTACT
    )

    fun requiresExplicitConfirmation(actionType: AutomationActionType): Boolean {
        return actionType in consequentialTypes
    }

    fun isExplicitActivationSatisfied(explicitlyActivated: Boolean, actionLabel: String): Result<Unit> {
        return if (explicitlyActivated) {
            Result.success(Unit)
        } else {
            Result.failure(
                SecurityException(
                    "$actionLabel requires explicit user activation and never runs silently in the background."
                )
            )
        }
    }
}

/**
 * Phase 2 — Security Engine:
 * Manages permission readiness checks, confirmation policies for sensitive/external actions,
 * and bounded live audit history of executed, confirmed, blocked, or failed KHIZR actions.
 */
class SecurityEngine(
    private val context: Context,
    private val maxAuditEntries: Int = 100
) {
    private val appContext = context.applicationContext
    private val auditLock = Any()
    private var nextEntryId = 1L

    private val _actionHistory = MutableStateFlow<List<SecurityActionAuditEntry>>(emptyList())
    val actionHistory: StateFlow<List<SecurityActionAuditEntry>> = _actionHistory.asStateFlow()

    fun inspectPermissions(): KhizrPermissionSnapshot {
        val mic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val location = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val contacts = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val canWriteSettings = Settings.System.canWrite(appContext)
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndGranted = nm?.isNotificationPolicyAccessGranted ?: false
        val notifReader = com.example.voice.KhizrNotificationReaderService.isListenerEnabled(appContext)
        val screenActive = com.example.vision.KhizrScreenCaptureManager.state.value.isSessionActive

        return KhizrPermissionSnapshot(
            microphoneGranted = mic,
            notificationsGranted = notifications,
            coarseLocationGranted = location,
            canWriteSystemSettings = canWriteSettings,
            dndPolicyGranted = dndGranted,
            contactsGranted = contacts,
            notificationReaderEnabled = notifReader,
            screenCaptureActive = screenActive
        )
    }

    fun requiresConfirmation(actionType: AutomationActionType): Boolean {
        return SecurityPolicyEvaluator.requiresExplicitConfirmation(actionType)
    }

    fun recordAction(
        category: String,
        actionName: String,
        outcome: SecurityActionOutcome,
        detail: String
    ): SecurityActionAuditEntry {
        synchronized(auditLock) {
            val entry = SecurityActionAuditEntry(
                id = nextEntryId++,
                timestampMs = System.currentTimeMillis(),
                category = category.trim().ifBlank { "GENERAL" },
                actionName = actionName.trim(),
                outcome = outcome,
                detail = detail.trim()
            )
            val updated = (listOf(entry) + _actionHistory.value).take(maxAuditEntries.coerceAtLeast(10))
            _actionHistory.value = updated
            return entry
        }
    }

    fun clearHistory() {
        synchronized(auditLock) {
            _actionHistory.value = emptyList()
        }
    }
}
