package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate

@Composable
fun WakeWordScreen(
    uiState: KhizrUiState,
    onToggleWakeWord: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onTestManualListening: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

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
                title = "Hey KHIZR Wake Word",
                subtitle = "Optional foreground microphone listener",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                KhizrGlassCard(
                    highlighted = uiState.isWakeServiceRunning,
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
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background((if (uiState.isWakeServiceRunning) PulseEmerald else BrightGold).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (uiState.isWakeServiceRunning) PulseEmerald else BrightGold
                                    )
                                }
                                Column {
                                    Text(
                                        text = "\"Hey KHIZR\" Activation",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = FrostWhite
                                    )
                                    Text(
                                        text = if (uiState.isWakeServiceRunning) "Foreground service active" else "Disabled (Manual mode)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (uiState.isWakeServiceRunning) PulseEmerald else BrushedSilver
                                    )
                                }
                            }

                            Switch(
                                checked = uiState.isWakeServiceRunning,
                                onCheckedChange = onToggleWakeWord,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianVoid,
                                    checkedTrackColor = PulseEmerald,
                                    uncheckedThumbColor = TelemetrySlate,
                                    uncheckedTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("wake_word_master_switch")
                            )
                        }

                        Surface(
                            color = (if (uiState.isWakeServiceRunning) PulseEmerald else ElectricCyan).copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                (if (uiState.isWakeServiceRunning) PulseEmerald else CyanBorderSubtle).copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Service Status: ${uiState.wakeStatusNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SilverChrome
                                )
                                if (uiState.wakeLastHeard.isNotBlank()) {
                                    Text(
                                        text = "Last captured snippet: \"${uiState.wakeLastHeard}\"",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onToggleWakeWord(true) },
                                enabled = !uiState.isWakeServiceRunning,
                                colors = ButtonDefaults.buttonColors(containerColor = PulseEmerald, contentColor = ObsidianVoid),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wake_start_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start Listening")
                            }
                            OutlinedButton(
                                onClick = { onToggleWakeWord(false) },
                                enabled = uiState.isWakeServiceRunning,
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
                            text = "You can always leave Wake Word off and tap the glowing KHIZR mic core or the bottom \"Hey KHIZR…\" bar whenever you want to speak.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!uiState.hasMicPermission) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Allow Microphone")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onTestManualListening,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Speak Manually Now", color = IceCyanForWake)
                                }
                            }
                        }
                    }
                }

                // Privacy & Battery Disclosures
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
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = BrightGold, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Transparent Foreground Notification",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "KHIZR never listens secretly in the background. When enabled, Android enforces a visible ongoing notification with a Stop button whenever the microphone foreground service is active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilver
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.BatteryAlert, contentDescription = null, tint = AmberTelemetry, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Battery & Android Device Restrictions",
                                style = MaterialTheme.typography.titleSmall,
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "Because Android phones do not expose the low-power DSP hotword chip to third-party apps, continuous speech-recognizer cycles use extra battery and network/recognition bandwidth. Some OEMs (Xiaomi, Samsung, Oppo, Vivo) may also pause background services unless battery optimization is adjusted in App Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )

                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            border = BorderStroke(1.dp, CyanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Android App & Battery Settings", color = SilverChrome)
                        }
                    }
                }
            }
        }
    }
}

private val IceCyanForWake = com.example.ui.theme.IceCyan
