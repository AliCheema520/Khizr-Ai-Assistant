package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.KhizrAssistantRuntime
import com.example.core.KhizrLatencySnapshot
import com.example.core.KhizrLatencyTracker
import com.example.core.ensureAndReadDebugAppCheckSecret
import com.example.model.IntegrationState
import com.example.model.KhizrDefaults
import com.example.model.SystemModuleInfo
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme
import com.google.firebase.FirebaseApp

@Composable
fun IntegrationsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val theme = LocalKhizrTheme.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var debugToken by remember { mutableStateOf<String?>(null) }
    val projectId = remember {
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull().orEmpty()
    }
    val runtime = remember(context) { KhizrAssistantRuntime.getInstance(context) }
    val remoteConfig by runtime.remoteConfig.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (BuildConfig.DEBUG) {
            ensureAndReadDebugAppCheckSecret(context) { secret ->
                debugToken = secret
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            KhizrTopBar(
                title = "Integrations",
                subtitle = "Live Firebase AI Logic, Android SDK & API readiness",
                onBack = onBack
            )

            if (BuildConfig.DEBUG) {
                KhizrGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    accentGold = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = theme.secondaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "One-Time Debug App Check Setup",
                                style = MaterialTheme.typography.titleMedium,
                                color = theme.textPrimary
                            )
                        }

                        Text(
                            text = "KHIZR does not ask for API keys. On sideloaded Debug APKs, Firebase App Check requires registering this device's debug token ONCE in Firebase Console -> App Check -> Apps -> ${context.packageName} -> Manage debug tokens. Updates keep the saved token unless app data is cleared. Moving AI behind the future backend proxy removes debug token steps for customers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )

                        if (projectId.isNotBlank()) {
                            Text(
                                text = "Firebase Project: $projectId",
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.primaryAccent
                            )
                        }

                        Surface(
                            color = theme.surfaceContainer.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, theme.borderSubtle),
                            shape = theme.tileShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = debugToken ?: "Generating device debug token…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.secondaryAccent,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val token = debugToken
                                    if (!token.isNullOrBlank()) {
                                        clipboard.setText(AnnotatedString(token))
                                        Toast.makeText(
                                            context,
                                            "App Check debug token copied",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = !debugToken.isNullOrBlank(),
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.primaryAccent,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_appcheck_debug_token")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Token", style = MaterialTheme.typography.labelLarge)
                            }

                            if (projectId.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val url = "https://console.firebase.google.com/project/$projectId/appcheck/apps"
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            )
                                        }
                                    },
                                    shape = theme.buttonShape,
                                    border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_firebase_appcheck_console")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = theme.secondaryAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Console",
                                        color = theme.secondaryAccent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            KhizrGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .testTag("remote_config_status_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Backend Proxy & Remote Config",
                        style = MaterialTheme.typography.titleMedium,
                        color = theme.textPrimary
                    )
                    Text(
                        text = "Gateway: ${remoteConfig.modeSummaryLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (remoteConfig.isProxyConfigured) theme.successColor else theme.secondaryAccent
                    )
                    Text(
                        text = "Config Source: ${remoteConfig.source}" + if (remoteConfig.isFromCache) " (cached)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary
                    )
                    Text(
                        text = "Models: ${remoteConfig.primaryChatModel} / ${remoteConfig.fallbackChatModel} • TTS: ${remoteConfig.primaryTtsModel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textMuted
                    )
                    Text(
                        text = "Pricing: $${remoteConfig.monthlyPriceUsdCents / 100}/mo • $${remoteConfig.yearlyPriceUsdCents / 100}/yr • $${remoteConfig.lifetimePriceUsdCents / 100} Lifetime (No free customer plan • Credits & payment provider pending approval)",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textMuted
                    )
                }
            }

            val latencySnapshot by KhizrLatencyTracker.snapshot.collectAsStateWithLifecycle()
            PipelineLatencyTelemetryCard(
                snapshot = latencySnapshot,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            )

            KhizrGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KhizrDefaults.systemModules.forEachIndexed { index, module ->
                        SystemModuleRow(module = module)
                        if (index < KhizrDefaults.systemModules.lastIndex) {
                            HorizontalDivider(color = theme.borderSubtle.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineLatencyTelemetryCard(
    snapshot: KhizrLatencySnapshot,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val rows = listOf(
        "Wake-word detection" to snapshot.wakeWordDetectionMs,
        "Microphone initialization" to snapshot.micInitMs,
        "Speech recognition" to snapshot.speechRecognitionMs,
        "Command submission" to snapshot.commandSubmissionMs,
        "Gemini first-token" to snapshot.geminiFirstTokenMs,
        "Complete AI response" to snapshot.geminiCompleteMs,
        "Text-to-speech playback" to snapshot.ttsPlaybackStartMs
    )

    KhizrGlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = theme.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Pipeline Latency Telemetry (Live)",
                    style = MaterialTheme.typography.titleMedium,
                    color = theme.textPrimary
                )
            }
            rows.forEachIndexed { idx, (label, ms) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textMuted
                    )
                    Text(
                        text = if (ms == null) "—" else "${ms} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ms == null) theme.textMuted else theme.successColor
                    )
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = theme.borderSubtle.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun SystemModuleRow(module: SystemModuleInfo) {
    val theme = LocalKhizrTheme.current
    val badgeColor = when (module.state) {
        IntegrationState.ACTIVE -> theme.successColor
        IntegrationState.ON_DEVICE -> theme.primaryAccent
        IntegrationState.READY_FOR_API -> theme.warningColor
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = module.title,
                style = MaterialTheme.typography.titleMedium,
                color = theme.textPrimary
            )
            Text(
                text = module.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = theme.textMuted
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Surface(
            color = badgeColor.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = module.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
