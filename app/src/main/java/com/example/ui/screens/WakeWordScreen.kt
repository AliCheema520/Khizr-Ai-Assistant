package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberTelemetry
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import com.example.voice.AlwaysActivePhase
import com.example.voice.KhizrAlwaysActivePolicy
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WakeWordScreen(
    uiState: KhizrUiState,
    onToggleAlwaysActive: (Boolean) -> Unit,
    onToggleGreeting: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onAdjustQuietStartHour: (Int) -> Unit,
    onAdjustQuietEndHour: (Int) -> Unit,
    onPauseAlwaysActive: () -> Unit,
    onResumeAlwaysActive: () -> Unit,
    onStopAlwaysActive: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onTestManualListening: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isActiveOrPaused = uiState.isWakeServiceRunning || uiState.preferences.alwaysActiveEnabled
    val isPaused = uiState.isAlwaysActivePaused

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
                title = "Always Active Mode",
                subtitle = "Hands-free \"Hey KHIZR\" voice assistant & auto-reconnect",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                KhizrGlassCard(
                    highlighted = uiState.isWakeServiceRunning && !isPaused,
                    accentGold = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                val accentColor = when {
                                    isPaused -> AmberTelemetry
                                    uiState.isWakeServiceRunning -> PulseEmerald
                                    else -> BrightGold
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = accentColor
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Always Active Assistant",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = FrostWhite
                                    )
                                    Text(
                                        text = when {
                                            isPaused -> "Paused — Microphone muted"
                                            uiState.isWakeServiceRunning -> uiState.alwaysActivePhase.displayLabel
                                            else -> "Disabled (Opt-in required)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            isPaused -> AmberTelemetry
                                            uiState.isWakeServiceRunning -> PulseEmerald
                                            else -> BrushedSilver
                                        }
                                    )
                                }
                            }

                            Switch(
                                checked = isActiveOrPaused,
                                onCheckedChange = onToggleAlwaysActive,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianVoid,
                                    checkedTrackColor = PulseEmerald,
                                    uncheckedThumbColor = TelemetrySlate,
                                    uncheckedTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("wake_word_master_switch")
                            )
                        }

                        // Live Network, Gemini & Mic Telemetry Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                icon = if (uiState.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                label = "Network: ${uiState.networkLabel}",
                                tint = if (uiState.isOnline) PulseEmerald else AlertCoral
                            )
                            StatusPill(
                                icon = if (uiState.isGeminiConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                label = if (uiState.isGeminiConnected) "Gemini: Connected" else "Gemini: Standby",
                                tint = if (uiState.isGeminiConnected) ElectricCyan else AmberTelemetry
                            )
                            StatusPill(
                                icon = Icons.Rounded.Mic,
                                label = when {
                                    !uiState.hasMicPermission -> "Mic: Permission Needed"
                                    isPaused -> "Mic: Muted"
                                    uiState.alwaysActivePhase == AlwaysActivePhase.STANDBY_WAKE -> "Mic: Standby"
                                    uiState.alwaysActivePhase == AlwaysActivePhase.CAPTURING_COMMAND -> "Mic: Capturing"
                                    else -> "Mic: Ready"
                                },
                                tint = if (uiState.hasMicPermission && !isPaused) IceCyan else AmberTelemetry
                            )
                        }

                        Surface(
                            color = (if (uiState.isWakeServiceRunning && !isPaused) PulseEmerald else ElectricCyan).copy(alpha = 0.10f),
                            border = BorderStroke(
                                1.dp,
                                (if (uiState.isWakeServiceRunning && !isPaused) PulseEmerald else CyanBorderSubtle).copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Live Status: ${uiState.wakeStatusNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SilverChrome
                                )
                                if (uiState.wakeLastHeard.isNotBlank()) {
                                    Text(
                                        text = "Last wake transcript: \"${uiState.wakeLastHeard}\"",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }

                        // Immediate Pause / Resume / Start / Stop Controls
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            when {
                                !uiState.isWakeServiceRunning -> {
                                    Button(
                                        onClick = { onToggleAlwaysActive(true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PulseEmerald, contentColor = ObsidianVoid),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("wake_start_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Activate Now")
                                    }
                                }
                                isPaused -> {
                                    Button(
                                        onClick = onResumeAlwaysActive,
                                        colors = ButtonDefaults.buttonColors(containerColor = PulseEmerald, contentColor = ObsidianVoid),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("wake_resume_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Resume Mic")
                                    }
                                }
                                else -> {
                                    OutlinedButton(
                                        onClick = onPauseAlwaysActive,
                                        border = BorderStroke(1.dp, AmberTelemetry.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("wake_pause_button")
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null, tint = AmberTelemetry, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pause Mic", color = AmberTelemetry)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onStopAlwaysActive,
                                enabled = isActiveOrPaused,
                                border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wake_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = AlertCoral, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop Service", color = AlertCoral)
                            }
                        }
                    }
                }

                // Voice Greeting Preference Card
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = BrightGold)
                                Column {
                                    Text(
                                        text = "Voice Greeting on Ready / Unlock",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = FrostWhite
                                    )
                                    Text(
                                        text = "\"${KhizrAlwaysActivePolicy.VOICE_GREETING_MESSAGE}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrushedSilver
                                    )
                                }
                            }

                            Switch(
                                checked = uiState.preferences.alwaysActiveGreetingEnabled,
                                onCheckedChange = onToggleGreeting,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianVoid,
                                    checkedTrackColor = BrightGold,
                                    uncheckedThumbColor = TelemetrySlate,
                                    uncheckedTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("always_active_greeting_switch")
                            )
                        }
                        Text(
                            text = "Speaks once when Always Active connects online after activation, device unlock, or reconnect (90s cooldown).",
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetrySlate
                        )

                        HorizontalDivider(color = CyanBorderSubtle.copy(alpha = 0.25f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = IceCyan)
                                Column {
                                    Text(
                                        text = "Greeting Quiet Hours",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = FrostWhite
                                    )
                                    val windowLabel = KhizrAlwaysActivePolicy.formatHourWindow(
                                        uiState.preferences.quietHoursStartHour,
                                        uiState.preferences.quietHoursEndHour
                                    )
                                    Text(
                                        text = if (uiState.preferences.quietHoursEnabled) {
                                            "Muted between $windowLabel (wake commands still work)"
                                        } else {
                                            "Off • Unlock greeting allowed anytime ($windowLabel)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrushedSilver
                                    )
                                }
                            }

                            Switch(
                                checked = uiState.preferences.quietHoursEnabled,
                                onCheckedChange = onToggleQuietHours,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianVoid,
                                    checkedTrackColor = ElectricCyan,
                                    uncheckedThumbColor = TelemetrySlate,
                                    uncheckedTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("quiet_hours_switch")
                            )
                        }

                        if (uiState.preferences.quietHoursEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                QuietHourStepper(
                                    label = "Start",
                                    hour = uiState.preferences.quietHoursStartHour,
                                    onDecrement = { onAdjustQuietStartHour(-1) },
                                    onIncrement = { onAdjustQuietStartHour(1) },
                                    modifier = Modifier.weight(1f)
                                )
                                QuietHourStepper(
                                    label = "End",
                                    hour = uiState.preferences.quietHoursEndHour,
                                    onDecrement = { onAdjustQuietEndHour(-1) },
                                    onIncrement = { onAdjustQuietEndHour(1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Manual Mode Always Available
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = ElectricCyan)
                            Text(
                                text = "Manual Microphone Mode (Zero Background Drain)",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "You can always pause Always Active or tap the glowing KHIZR mic core manually whenever you want to speak.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!uiState.hasMicPermission) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wake_allow_mic_button")
                                ) {
                                    Text("Allow Microphone")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onTestManualListening,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wake_manual_speak_button")
                                ) {
                                    Text("Speak Manually Now", color = IceCyan)
                                }
                            }
                        }
                    }
                }

                // Privacy, Android 14/15/16 Boot Rules & Battery Disclosures
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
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
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = PulseEmerald, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Privacy & Explicit Activation Lock",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "KHIZR never records or sends conversations to Gemini until you explicitly say \"Hey KHIZR\" or tap a mic button. Tapping Pause immediately releases the microphone hardware.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilver
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = BrightGold, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Boot & Android 14/15/16 Security Rules",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "Android 14+ prohibits apps from auto-starting a background microphone service directly on reboot without user interaction. After phone reboot, KHIZR posts a one-tap \"Resume KHIZR\" standby notification (and auto-resumes as soon as you open KHIZR after unlock).",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilver
                        )

                        val batteryState = uiState.batteryOemReadiness
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.BatteryAlert, contentDescription = null, tint = AmberTelemetry, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Battery & ${batteryState.manufacturerLabel} Background Readiness",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = buildString {
                                append(
                                    if (batteryState.isIgnoringBatteryOptimizations) {
                                        "Battery Optimization: Unrestricted ✓"
                                    } else {
                                        "Battery Optimization: Restricted/Optimized (OS may pause standby)"
                                    }
                                )
                                if (batteryState.isPowerSaveMode) {
                                    append(" • System Power Saver is ON")
                                }
                                append("\n")
                                append(batteryState.oemGuidance)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (batteryState.isIgnoringBatteryOptimizations) PulseEmerald else TelemetrySlate
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenBatterySettings,
                                border = BorderStroke(1.dp, AmberTelemetry.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wake_battery_settings_button")
                            ) {
                                Text("Battery Optimization", color = AmberTelemetry)
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wake_open_settings_button")
                            ) {
                                Text("App Info", color = SilverChrome)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietHourStepper(
    label: String,
    hour: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TacticalNavy.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, CyanBorderSubtle.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("quiet_${label.lowercase(Locale.ROOT)}_minus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease $label hour",
                    tint = IceCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetrySlate
                )
                Text(
                    text = String.format(Locale.US, "%02d:00", hour),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
            }
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("quiet_${label.lowercase(Locale.ROOT)}_plus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase $label hour",
                    tint = IceCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = FrostWhite
            )
        }
    }
}
