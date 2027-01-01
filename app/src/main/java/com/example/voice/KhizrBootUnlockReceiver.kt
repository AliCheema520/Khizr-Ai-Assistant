package com.example.voice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.KhizrAssistantRuntime
import com.example.data.local.KhizrPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "KhizrBootUnlockReceiver"

/**
 * Handles device boot and package replacement events within Android 14/15/16
 * ForegroundService rules:
 * - Only resumes if the user explicitly opted into Always Active mode AND granted RECORD_AUDIO.
 * - On Android 14+ (API 34+), posts an interactive standby notification on BOOT_COMPLETED rather
 *   than violating OS restrictions on starting a `microphone` FGS directly from boot.
 * - Never records or transmits audio unless explicitly woken by the user.
 */
class KhizrBootUnlockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val appContext = context.applicationContext

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val completed = withTimeoutOrNull(8_000L) {
                    val hasMic = ContextCompat.checkSelfPermission(
                        appContext,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    val prefs = KhizrPreferencesRepository(appContext).preferencesFlow.first()
                    val optedIn = prefs.alwaysActiveEnabled || prefs.wakeWordEnabled

                    when (action) {
                        Intent.ACTION_BOOT_COMPLETED,
                        Intent.ACTION_MY_PACKAGE_REPLACED -> {
                            when (KhizrAlwaysActivePolicy.decideBootAction(Build.VERSION.SDK_INT, optedIn, hasMic)) {
                                BootAction.DO_NOTHING -> Unit
                                BootAction.START_MICROPHONE_FGS -> {
                                    val started = KhizrWakeWordService.startSafely(appContext, reason = "boot")
                                    if (!started) {
                                        postStandbyResumeNotification(appContext)
                                    }
                                }
                                BootAction.POST_STANDBY_NOTIFICATION -> {
                                    postStandbyResumeNotification(appContext)
                                }
                            }
                        }
                    }
                    true
                }
                if (completed == null) {
                    Log.w(TAG, "Boot receiver timed out reading preferences ($action).")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error handling boot/package broadcast ($action, ${e::class.java.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val STANDBY_NOTIFICATION_ID = 4103
        const val EXTRA_RESUME_ALWAYS_ACTIVE = "com.example.extra.RESUME_ALWAYS_ACTIVE"
        const val ACTION_PAUSE_BOOT_NOTIFICATION = "com.example.voice.ACTION_PAUSE_BOOT_NOTIFICATION"
        const val ACTION_STOP_BOOT_NOTIFICATION = "com.example.voice.ACTION_STOP_BOOT_NOTIFICATION"

        fun postStandbyResumeNotification(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    KhizrWakeWordService.CHANNEL_ID,
                    context.getString(R.string.wake_notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.wake_notification_channel_desc)
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(channel)
            }

            val openAppIntent = PendingIntent.getActivity(
                context,
                201,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_RESUME_ALWAYS_ACTIVE, true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val serviceIntent = Intent(context, KhizrWakeWordService::class.java).apply {
                action = KhizrWakeWordService.ACTION_START_FROM_NOTIFICATION
                putExtra(KhizrWakeWordService.EXTRA_START_REASON, "notification")
            }
            val resumeServiceIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    context,
                    202,
                    serviceIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            } else {
                PendingIntent.getService(
                    context,
                    202,
                    serviceIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }

            val pauseIntent = PendingIntent.getBroadcast(
                context,
                203,
                Intent(context, KhizrBootNotificationActionReceiver::class.java).apply {
                    action = ACTION_PAUSE_BOOT_NOTIFICATION
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val stopIntent = PendingIntent.getBroadcast(
                context,
                204,
                Intent(context, KhizrBootNotificationActionReceiver::class.java).apply {
                    action = ACTION_STOP_BOOT_NOTIFICATION
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val notification = NotificationCompat.Builder(context, KhizrWakeWordService.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_khizr_notification)
                .setContentTitle(context.getString(R.string.always_active_boot_ready_title))
                .setContentText(context.getString(R.string.always_active_boot_ready_body))
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(context.getString(R.string.always_active_boot_ready_body))
                )
                .setAutoCancel(true)
                .setContentIntent(openAppIntent)
                .addAction(0, context.getString(R.string.wake_notification_resume), resumeServiceIntent)
                .addAction(0, context.getString(R.string.wake_notification_pause), pauseIntent)
                .addAction(0, context.getString(R.string.wake_notification_stop), stopIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            runCatching { nm.notify(STANDBY_NOTIFICATION_ID, notification) }
                .onFailure { Log.w(TAG, "Unable to post standby boot notification", it) }
        }

        fun dismissStandbyNotification(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            runCatching { nm.cancel(STANDBY_NOTIFICATION_ID) }
        }
    }
}

/**
 * Non-exported receiver strictly for internal standby-notification Pause/Stop PendingIntents.
 */
class KhizrBootNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        when (action) {
            KhizrBootUnlockReceiver.ACTION_PAUSE_BOOT_NOTIFICATION -> {
                KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
                runCatching {
                    KhizrAssistantRuntime.getInstance(appContext).pauseAlwaysActive(notifyService = false)
                }
            }
            KhizrBootUnlockReceiver.ACTION_STOP_BOOT_NOTIFICATION -> {
                KhizrBootUnlockReceiver.dismissStandbyNotification(appContext)
                runCatching {
                    KhizrAssistantRuntime.getInstance(appContext).stopAlwaysActiveCompletely(notifyService = true)
                }
            }
        }
    }
}
