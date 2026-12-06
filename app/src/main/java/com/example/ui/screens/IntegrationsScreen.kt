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
import com.example.core.KhizrLatencySnapshot
import com.example.core.KhizrLatencyTracker
import com.example.core.ensureAndReadDebugAppCheckSecret
import com.example.model.IntegrationState
import com.example.model.KhizrDefaults
import com.example.model.SystemModuleInfo
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.AmberTelemetry
import com.example.ui.theme.BrightGold
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import com.google.firebase.FirebaseApp

@Composable
fun IntegrationsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var debugToken by remember { mutableStateOf<String?>(null) }
    val projectId = remember {
        runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull().orEmpty()
    }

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
                                tint = BrightGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Phone Debug App Check Token",
                                style = MaterialTheme.typography.titleMedium,
                                color = FrostWhite
                            )
                        }

                        Text(
                            text = "If you installed this Debug APK directly on your phone and see \"Firebase App Check token is invalid\", copy this device's debug token and register it once in Firebase Console -> App Check -> Apps -> ${context.packageName} -> Manage debug tokens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )

                        if (projectId.isNotBlank()) {
                            Text(
                                text = "Firebase Project: $projectId",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }

                        Surface(
                            color = TacticalNavy.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, CyanBorderSubtle),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = debugToken ?: "Generating device debug token…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrightGold,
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
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianVoid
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
                                    border = BorderStroke(1.dp, MetallicGold.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_firebase_appcheck_console")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = BrightGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Console",
                                        color = BrightGold,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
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
                            HorizontalDivider(color = CyanBorderSubtle.copy(alpha = 0.5f))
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
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Pipeline Latency Telemetry (Live)",
                    style = MaterialTheme.typography.titleMedium,
                    color = FrostWhite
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
                        color = TelemetrySlate
                    )
                    Text(
                        text = if (ms == null) "—" else "${ms} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ms == null) TelemetrySlate else PulseEmerald
                    )
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = CyanBorderSubtle.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun SystemModuleRow(module: SystemModuleInfo) {
    val badgeColor = when (module.state) {
        IntegrationState.ACTIVE -> PulseEmerald
        IntegrationState.ON_DEVICE -> ElectricCyan
        IntegrationState.READY_FOR_API -> AmberTelemetry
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
                color = FrostWhite
            )
            Text(
                text = module.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TelemetrySlate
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
