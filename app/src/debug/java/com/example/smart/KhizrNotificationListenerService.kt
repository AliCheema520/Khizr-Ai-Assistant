package com.example.smart

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

private const val TAG = "KhizrNotifListener"

/**
 * Optional NotificationListenerService for KHIZR Personal Full (debug) builds.
 * Excluded from public Google Play release builds.
 *
 * Security & Privacy guarantees:
 * - Strictly reads notifications ONLY from packages explicitly selected by the user in KHIZR.
 * - Automatically redacts/skips OTP, 2FA, PIN, CVV, and sensitive financial alerts.
 * - Never triggers RemoteInput replies without explicit UI confirmation.
 */
class KhizrNotificationListenerService : NotificationListenerService(), KhizrNotificationSyncDelegate {

    override fun onListenerConnected() {
        super.onListenerConnected()
        KhizrNotificationBridge.attachService(this)
    }

    override fun onListenerDisconnected() {
        KhizrNotificationBridge.detachService()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName in KhizrNotificationBridge.getAllowedPackages()) {
            refreshFromAllowedPackages()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName in KhizrNotificationBridge.getAllowedPackages()) {
            refreshFromAllowedPackages()
        }
    }

    override fun refreshFromAllowedPackages() {
        val allowed = KhizrNotificationBridge.getAllowedPackages()
        if (allowed.isEmpty()) {
            KhizrNotificationBridge.replaceFilteredNotifications(emptyList(), emptyMap())
            return
        }

        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val pm = packageManager
        val items = mutableListOf<KhizrNotificationItem>()
        val replyMap = mutableMapOf<String, KhizrNotificationReplyExecutor>()

        for (sbn in active) {
            val pkg = sbn.packageName ?: continue
            if (pkg !in allowed || pkg == packageName) continue
            val notif = sbn.notification ?: continue
            if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0 &&
                (notif.flags and Notification.FLAG_NO_CLEAR) != 0
            ) {
                continue
            }

            val extras = notif.extras ?: Bundle.EMPTY
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
            if (title.isBlank() && text.isBlank()) continue

            // Never capture or forward OTP, 2FA, PIN, or financial credential notifications
            if (KhizrNotificationBridge.isSensitiveCredentialOrOtp(title, text)) {
                continue
            }

            val appName = runCatching {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(appInfo).toString()
            }.getOrDefault(pkg)

            val replyExecutor = extractReplyExecutor(notif)
            items.add(
                KhizrNotificationItem(
                    key = sbn.key,
                    packageName = pkg,
                    appName = appName,
                    title = title.ifBlank { appName },
                    text = text.take(280),
                    timestampMs = sbn.postTime,
                    canReply = replyExecutor != null
                )
            )
            if (replyExecutor != null) {
                replyMap[sbn.key] = replyExecutor
            }
        }

        KhizrNotificationBridge.replaceFilteredNotifications(items, replyMap)
    }

    private fun extractReplyExecutor(notification: Notification): KhizrNotificationReplyExecutor? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs
            if (!inputs.isNullOrEmpty() && action.actionIntent != null) {
                val remoteInput = inputs.first()
                return KhizrNotificationReplyExecutor { replyText ->
                    runCatching {
                        val fillIn = Intent()
                        val bundle = Bundle().apply {
                            putCharSequence(remoteInput.resultKey, replyText)
                        }
                        RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillIn, bundle)
                        action.actionIntent.send(this@KhizrNotificationListenerService, 0, fillIn)
                    }.onFailure { err ->
                        Log.w(TAG, "Reply intent failed: ${err.message}")
                    }
                }
            }
        }
        return null
    }
}
