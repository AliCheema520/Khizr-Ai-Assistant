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

        // Never store OTPs, 2FA verification codes, banking/payment alerts, or protected security notifications
        if (isSensitiveFinancialOrOtpNotification(pkg, title, body, notif.category)) {
            return
        }

        val summaryOnly = isSummaryOrEncryptedPlaceholder(body)
        val appLabel = resolveAppLabel(pkg)

        val replyHandle = extractReplyHandle(pkg, notif)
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

    private fun extractReplyHandle(pkg: String, notif: Notification): NotificationReplyHandle? {
        if (!isMessagingNotification(pkg, notif)) return null
        val actions = notif.actions ?: return null
        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            val directInput = remoteInputs.firstOrNull { it.allowFreeFormInput } ?: continue
            val intent = action.actionIntent
            if (intent != null) {
                return NotificationReplyHandle(
                    actionIntent = intent,
                    remoteInput = directInput
                )
            }
        }
        return null
    }

    private fun isMessagingNotification(pkg: String, notif: Notification): Boolean {
        if (notif.category == Notification.CATEGORY_MESSAGE) return true
        val lowerPkg = pkg.lowercase(Locale.ROOT)
        if (KNOWN_MESSAGING_PACKAGES.any { lowerPkg == it }) return true
        return notif.extras?.containsKey(Notification.EXTRA_MESSAGES) == true
    }

    companion object {
        private val KNOWN_MESSAGING_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.facebook.orca",
            "org.thoughtcrime.securesms",
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.viber.voip",
            "com.instagram.android",
            "com.discord",
            "com.slack"
        )

        private val SUMMARY_OR_HIDDEN_PATTERNS = listOf(
            Regex("(?i)^\\d+\\s+new\\s+messages?$"),
            Regex("(?i)^checking\\s+for\\s+(new\\s+)?messages.*"),
            Regex("(?i).*contents?\\s+hidden.*"),
            Regex("(?i).*sensitive\\s+notification.*"),
            Regex("(?i).*unlock\\s+to\\s+view.*")
        )

        private val SENSITIVE_OTP_OR_FINANCIAL_PATTERNS = listOf(
            Regex("(?iu)\\b(otp|one[- ]time\\s+pass(word|code)|2fa\\s+code|two[- ]factor)\\b"),
            Regex("(?iu)\\b(verification|security|login|sign[- ]?in|confirmation)\\s+code\\b.{0,24}\\b\\d{4,8}\\b"),
            Regex("(?iu)\\b\\d{4,8}\\b.{0,24}\\b(is\\s+your\\s+(otp|verification|security|login|pin)\\s+code|verification\\s+code)\\b"),
            Regex("(?iu)\\b(do\\s+not\\s+share\\s+(this|your)\\s+(code|otp|pin)|never\\s+share\\s+your\\s+otp)\\b"),
            Regex("(?iu)\\b(cvv|cvc|card\\s+ending\\s+in|account\\s+(debited|credited)|transaction\\s+alert|upi\\s+pin|atm\\s+pin|mpin)\\b"),
            Regex("(?iu)\\b(rs\\.?|pkr|usd|\\$)\\s?[\\d,]+(?:\\.\\d{2})?\\s+(debited|credited|transferred|withdrawn)\\b"),
            // Roman-Urdu OTP, PIN, and financial alerts
            Regex("(?iu)\\b(aap|ap)\\s+ka\\s+(verification|tasdeeqi|khufia|security|login|otp|pin)?\\s*(code|otp|pin)\\b"),
            Regex("(?iu)\\b(tasdeeqi|khufia|security)\\s+code\\b"),
            Regex("(?iu)\\b(ye|yeh|is)\\s*(code|otp|pin)?\\s*kisi\\s+ke\\s+sath\\s+share\\s+na\\s+kar(ein|en|o)\\b"),
            Regex("(?iu)\\b(raqam|amount|balance|paisa|paise)\\b.{0,32}\\b(debit|credit|transfer|nikl|bhej|kati|wasool)\\w*\\b"),
            Regex("(?iu)\\b(bank|account|khata)\\b.{0,24}\\b\\d{4,8}\\b.{0,24}\\b(code|otp|pin)\\b"),
            // Urdu-script OTP, password, PIN, and banking alerts
            Regex("(آپ\\s+کا|اپنا).{0,24}(کوڈ|او\\s*ٹی\\s*پی|پن|پاس\\s*ورڈ)"),
            Regex("(تصدیقی\\s+کوڈ|خفیہ\\s+کوڈ|سیکیورٹی\\s+کوڈ|او\\s*ٹی\\s*پی|پاس\\s*ورڈ)"),
            Regex("کسی\\s+کے\\s+ساتھ\\s+شیئر\\s+نہ\\s+کریں"),
            Regex("(بینک|کھاتہ|اکاؤنٹ).{0,40}(ڈیبٹ|کریڈٹ|منقطع|منتقل|نکالی|وصول)"),
            Regex("رقم.{0,32}(نکالی|منتقل|موصول|ڈیبٹ|کریڈٹ|کاٹی)")
        )

        fun isSensitiveFinancialOrOtpNotification(
            packageName: String,
            title: String,
            body: String,
            category: String? = null
        ): Boolean {
            if (com.example.live.KhizrSafetyGuard.isProtectedSensitivePackage(packageName)) {
                return true
            }
            val combined = "$title $body"
            return SENSITIVE_OTP_OR_FINANCIAL_PATTERNS.any { it.containsMatchIn(combined) }
        }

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
