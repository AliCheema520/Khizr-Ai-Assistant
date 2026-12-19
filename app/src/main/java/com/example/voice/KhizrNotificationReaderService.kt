package com.example.voice

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class CapturedNotificationMessage(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val senderTitle: String,
    val messageBody: String,
    val timestampMillis: Long,
    val isHiddenOrSummaryOnly: Boolean = false,
    val hasDirectReply: Boolean = false
)

internal data class NotificationReplyHandle(
    val actionIntent: PendingIntent,
    val remoteInput: android.app.RemoteInput
)

/**
 * Pure-Kotlin state store and policy helper for user-authorized incoming notifications.
 * Kept strictly in memory (bounded to latest 25 messages), never stored to disk or uploaded.
 */
object KhizrNotificationStore {
    private const val MAX_CAPTURED = 25
    private val lock = Any()

    private val _messages = MutableStateFlow<List<CapturedNotificationMessage>>(emptyList())
    val messages: StateFlow<List<CapturedNotificationMessage>> = _messages.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val replyHandles = LinkedHashMap<String, NotificationReplyHandle>()

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
        if (!connected) {
            clearAll()
        }
    }

    internal fun recordNotification(
        message: CapturedNotificationMessage,
        replyHandle: NotificationReplyHandle? = null
    ) {
        synchronized(lock) {
            val filtered = _messages.value.filterNot { it.key == message.key }
            val updated = (listOf(message) + filtered).take(MAX_CAPTURED)
            _messages.value = updated
            if (replyHandle != null) {
                replyHandles[message.key] = replyHandle
            }
            val validKeys = updated.mapTo(HashSet()) { it.key }
            replyHandles.keys.retainAll(validKeys)
        }
    }

    fun removeByKey(key: String) {
        synchronized(lock) {
            _messages.value = _messages.value.filterNot { it.key == key }
            replyHandles.remove(key)
        }
    }

    fun findLatestMessage(senderFilter: String? = null, appFilter: String? = null): CapturedNotificationMessage? {
        val list = _messages.value
        val sFilter = senderFilter?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        val aFilter = appFilter?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }

        return list.firstOrNull { msg ->
            val senderOk = sFilter == null || msg.senderTitle.lowercase(Locale.ROOT).contains(sFilter)
            val appOk = aFilter == null ||
                msg.appLabel.lowercase(Locale.ROOT).contains(aFilter) ||
                msg.packageName.lowercase(Locale.ROOT).contains(aFilter)
            senderOk && appOk
        }
    }

    fun sendConfirmedDirectReply(
        context: Context,
        notificationKey: String,
        replyText: String
    ): Result<String> {
        val clean = replyText.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Reply text cannot be empty."))
        }
        val handle = synchronized(lock) { replyHandles[notificationKey] }
            ?: return Result.failure(
                IllegalStateException("This notification does not expose an inline Android reply action.")
            )

        return runCatching {
            val intent = Intent()
            val bundle = Bundle()
            android.app.RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), intent, bundle.apply {
                putCharSequence(handle.remoteInput.resultKey, clean)
            })
            handle.actionIntent.send(context, 0, intent)
            "Reply sent via notification action."
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _messages.value = emptyList()
            replyHandles.clear()
        }
    }
}

/**
 * Strictly opt-in Android NotificationListenerService.
 * Only becomes active if the user explicitly enables Notification Access in Android Settings.
 * Never bypasses locked-device privacy or encrypted messaging protections.
 */
class KhizrNotificationReaderService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        KhizrNotificationStore.setListenerConnected(true)
        runCatching {
            activeNotifications?.forEach { sbn -> processStatusBarNotification(sbn) }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        KhizrNotificationStore.setListenerConnected(false)
    }

    override fun onDestroy() {
        KhizrNotificationStore.setListenerConnected(false)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn != null) {
            processStatusBarNotification(sbn)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn != null) {
            KhizrNotificationStore.removeByKey(sbn.key)
        }
    }

    private fun processStatusBarNotification(sbn: StatusBarNotification) {
        val pkg = sbn.packageName.orEmpty()
        if (pkg.isBlank() || pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val body = bigText.ifBlank { text }.ifBlank { subText }
        if (title.isBlank() && body.isBlank()) return

        val summaryOnly = isSummaryOrEncryptedPlaceholder(body)
        val appLabel = resolveAppLabel(pkg)

        val replyHandle = extractReplyHandle(notif)
        KhizrNotificationStore.recordNotification(
            message = CapturedNotificationMessage(
                key = sbn.key,
                packageName = pkg,
                appLabel = appLabel,
                senderTitle = title.ifBlank { appLabel },
                messageBody = body.ifBlank { "Notification details are hidden on this notification." },
                timestampMillis = sbn.postTime,
                isHiddenOrSummaryOnly = summaryOnly || body.isBlank(),
                hasDirectReply = replyHandle != null
            ),
            replyHandle = replyHandle
        )
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info)?.toString()?.trim()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg.substringAfterLast('.')
    }

    private fun extractReplyHandle(notif: Notification): NotificationReplyHandle? {
        val actions = notif.actions ?: return null
        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            val directInput = remoteInputs.firstOrNull { it.allowFreeFormInput } ?: remoteInputs.firstOrNull()
            val intent = action.actionIntent
            if (directInput != null && intent != null) {
                return NotificationReplyHandle(
                    actionIntent = intent,
                    remoteInput = directInput
                )
            }
        }
        return null
    }

    companion object {
        private val SUMMARY_OR_HIDDEN_PATTERNS = listOf(
            Regex("(?i)^\\d+\\s+new\\s+messages?$"),
            Regex("(?i)^checking\\s+for\\s+(new\\s+)?messages.*"),
            Regex("(?i).*contents?\\s+hidden.*"),
            Regex("(?i).*sensitive\\s+notification.*"),
            Regex("(?i).*unlock\\s+to\\s+view.*")
        )

        fun isSummaryOrEncryptedPlaceholder(body: String): Boolean {
            val clean = body.trim()
            if (clean.isEmpty()) return true
            return SUMMARY_OR_HIDDEN_PATTERNS.any { it.matches(clean) }
        }

        fun isListenerEnabled(context: Context): Boolean {
            return runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }.getOrDefault(false)
        }

        fun openNotificationListenerSettings(context: Context): Result<Unit> {
            return runCatching {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }
}
