package com.example.live

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Lifecycle-safe Android Service that hosts the interactive Floating KHIZR Presence Logo
 * and compact Live Control Panel over other apps whenever the user grants overlay permission
 * and an authorized session is active.
 *
 * Play-policy note: does NOT register a prohibited `specialUse` foreground service; the
 * persistent foreground notifications are owned by [com.example.vision.KhizrScreenCaptureService]
 * (mediaProjection) and [com.example.voice.KhizrWakeWordService] (microphone) when active.
 */
class KhizrFloatingPresenceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        collectJob = scope.launch {
            combine(
                KhizrPresenceStateManager.snapshot,
                KhizrAccessibilityStore.isProtectedScreenActive
            ) { snap, isProtected -> snap to isProtected }.collectLatest { (snap, isProtected) ->
                if (!snap.isSessionActive ||
                    snap.isOverlayHiddenByUser ||
                    isProtected ||
                    !KhizrFloatingOverlayController.canDrawOverlays(this@KhizrFloatingPresenceService)
                ) {
                    KhizrFloatingLogoController.hide()
                    if (isProtected) {
                        KhizrFloatingOverlayController.hide()
                    }
                } else {
                    KhizrFloatingLogoController.showOrUpdate(this@KhizrFloatingPresenceService, snap)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE_AND_STOP -> {
                KhizrFloatingLogoController.hide()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PANEL -> KhizrPresenceStateManager.togglePanelExpanded()
            ACTION_PAUSE_RESUME -> KhizrPresenceStateManager.dispatchPauseOrResume()
            ACTION_STOP_SESSION -> {
                KhizrPresenceStateManager.dispatchStopSession()
                KhizrFloatingLogoController.hide()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val snap = KhizrPresenceStateManager.snapshot.value
                KhizrFloatingLogoController.showOrUpdate(this, snap)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        collectJob?.cancel()
        KhizrFloatingLogoController.hide()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW_OR_UPDATE = "com.example.action.FLOATING_PRESENCE_SHOW"
        const val ACTION_HIDE_AND_STOP = "com.example.action.FLOATING_PRESENCE_STOP"
        const val ACTION_TOGGLE_PANEL = "com.example.action.FLOATING_PRESENCE_TOGGLE_PANEL"
        const val ACTION_PAUSE_RESUME = "com.example.action.FLOATING_PRESENCE_PAUSE_RESUME"
        const val ACTION_STOP_SESSION = "com.example.action.FLOATING_PRESENCE_STOP_SESSION"

        fun sync(context: Context, snapshot: KhizrPresenceSnapshot) {
            val shouldRun = snapshot.isSessionActive &&
                !snapshot.isOverlayHiddenByUser &&
                KhizrFloatingOverlayController.canDrawOverlays(context)
            if (shouldRun) {
                runCatching {
                    context.startService(
                        Intent(context, KhizrFloatingPresenceService::class.java).apply {
                            action = ACTION_SHOW_OR_UPDATE
                        }
                    )
                }
            } else if (KhizrFloatingLogoController.isShowing()) {
                stop(context)
            }
        }

        fun stop(context: Context) {
            KhizrFloatingLogoController.hide()
            runCatching {
                context.stopService(Intent(context, KhizrFloatingPresenceService::class.java))
            }
        }
    }
}
