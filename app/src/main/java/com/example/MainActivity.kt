package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.configureAppCheck
import com.example.ui.KhizrApp
import com.example.ui.KhizrLaunchPayload
import com.example.ui.theme.KhizrTheme
import com.example.voice.KhizrBootUnlockReceiver
import com.example.widget.KhizrQuickWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingLaunchPayload = MutableStateFlow<KhizrLaunchPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with the launch Intent before any Compose UI or Firebase calls
        configureAppCheck(this, intent)
        if (savedInstanceState == null) {
            extractLaunchPayload(intent)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            KhizrTheme {
                val launchPayload by pendingLaunchPayload.collectAsStateWithLifecycle()
                KhizrApp(
                    launchPayload = launchPayload,
                    onConsumeLaunchPayload = { pendingLaunchPayload.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        extractLaunchPayload(intent)
    }

    private fun extractLaunchPayload(incoming: Intent?) {
        if (incoming == null) return

        if (incoming.getBooleanExtra(KhizrBootUnlockReceiver.EXTRA_RESUME_ALWAYS_ACTIVE, false)) {
            incoming.removeExtra(KhizrBootUnlockReceiver.EXTRA_RESUME_ALWAYS_ACTIVE)
            pendingLaunchPayload.value = KhizrLaunchPayload.ResumeAlwaysActive(id = System.nanoTime())
            return
        }

        val widgetAction = incoming.getStringExtra(KhizrQuickWidgetProvider.EXTRA_WIDGET_ACTION)
        if (!widgetAction.isNullOrBlank()) {
            incoming.removeExtra(KhizrQuickWidgetProvider.EXTRA_WIDGET_ACTION)
            pendingLaunchPayload.value = KhizrLaunchPayload.WidgetAction(
                id = System.nanoTime(),
                action = widgetAction
            )
            return
        }

        if (incoming.action == Intent.ACTION_SEND && incoming.type == "text/plain") {
            val shared = sanitizeSharedIntentText(incoming.getStringExtra(Intent.EXTRA_TEXT))
            if (shared != null) {
                incoming.removeExtra(Intent.EXTRA_TEXT)
                pendingLaunchPayload.value = KhizrLaunchPayload.SharedText(
                    id = System.nanoTime(),
                    text = shared
                )
            }
        }
    }

    companion object {
        internal const val MAX_SHARED_TEXT_CHARS = 12_000

        internal fun sanitizeSharedIntentText(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            return if (trimmed.length > MAX_SHARED_TEXT_CHARS) {
                trimmed.take(MAX_SHARED_TEXT_CHARS)
            } else {
                trimmed
            }
        }
    }
}

