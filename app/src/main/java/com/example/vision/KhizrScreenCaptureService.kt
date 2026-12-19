package com.example.vision

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

import com.example.live.KhizrFloatingPresenceService
import com.example.live.KhizrPresenceStateManager

/**
 * Android 14+ MediaProjection Foreground Service for explicit, user-authorized Live Screen Understanding.
 * Displays a persistent status bar indicator with Pause/Resume and instant Stop Sharing actions.
 */
class KhizrScreenCaptureService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SCREEN_SHARE -> {
                KhizrPresenceStateManager.dispatchStopSession()
                KhizrScreenCaptureManager.stopSession(this)
                KhizrFloatingPresenceService.stop(this)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_RESUME_LIVE -> {
                KhizrPresenceStateManager.dispatchPauseOrResume()
                return START_NOT_STICKY
            }
        }

        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val attached = KhizrScreenCaptureManager.attachProjectionFromService(this)
        if (!attached) {
            KhizrScreenCaptureManager.reportError(
                "Could not start live screen sharing session. Please grant permission again."
            )
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        KhizrScreenCaptureManager.stopSession(null)
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.screen_capture_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.screen_capture_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            510,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, KhizrScreenCaptureService::class.java).apply {
            action = ACTION_PAUSE_RESUME_LIVE
        }
        val pausePi = PendingIntent.getService(
            this,
            512,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, KhizrScreenCaptureService::class.java).apply {
            action = ACTION_STOP_SCREEN_SHARE
        }
        val stopPi = PendingIntent.getService(
            this,
            511,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_khizr_notification)
            .setContentTitle(getString(R.string.screen_capture_active_title))
            .setContentText(getString(R.string.screen_capture_active_body))
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.screen_capture_pause_resume),
                pausePi
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.screen_capture_stop),
                stopPi
            )
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "khizr_screen_understanding"
        private const val NOTIFICATION_ID = 4409
        const val ACTION_STOP_SCREEN_SHARE = "com.example.action.STOP_SCREEN_SHARE"
        const val ACTION_PAUSE_RESUME_LIVE = "com.example.action.PAUSE_RESUME_LIVE"

        fun start(context: Context) {
            val intent = Intent(context, KhizrScreenCaptureService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KhizrScreenCaptureService::class.java)
            context.stopService(intent)
        }
    }
}
