package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TelemetrySlate

@Composable
fun PrivacySecurityScreen(
    uiState: KhizrUiState,
    onUpdateUserName: (String) -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenWakeWordSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onClearAllHistory: () -> Unit,
    onBack: () -> Unit,
    onOpenEditProfile: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var nameInput by remember(uiState.preferences.userName) { mutableStateOf(uiState.preferences.userName) }
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = DeepNavy,
            titleContentColor = IceCyan,
            textContentColor = BrushedSilver,
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAllHistory()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = AlertCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = IceCyan)
                }
            }
        )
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
                title = "Privacy & Security",
                subtitle = "Permissions, listening status, local data & API hygiene",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Personalization Name
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = BrightGold)
                            Text("Assistant Greeting Name", style = MaterialTheme.typography.titleMedium, color = FrostWhite)
                        }
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrightGold,
                                unfocusedBorderColor = CyanBorderSubtle,
                                focusedTextColor = FrostWhite,
                                unfocusedTextColor = FrostWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onUpdateUserName(nameInput) },
                            enabled = nameInput.isNotBlank() && nameInput.trim() != uiState.preferences.userName,
                            colors = ButtonDefaults.buttonColors(containerColor = BrightGold, contentColor = ObsidianVoid),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Greeting Name")
                        }
                        if (onOpenEditProfile != null) {
                            OutlinedButton(
                                onClick = onOpenEditProfile,
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Edit Full Profile & Avatar", color = IceCyan)
                            }
                        }
                    }
                }

                // Microphone & Clear Listening Status
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, tint = ElectricCyan)
                                Text("Microphone Control", style = MaterialTheme.typography.titleMedium, color = FrostWhite)
                            }
                            val permColor = if (uiState.hasMicPermission) PulseEmerald else AlertCoral
                            Surface(
                                color = permColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, permColor.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (uiState.hasMicPermission) "GRANTED" else "NOT GRANTED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = permColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "Live status: ${if (uiState.isListening) "Actively capturing audio" else if (uiState.isWakeServiceRunning) "Foreground Hey KHIZR listener active (notification visible)" else "Microphone idle (no background recording)"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilver
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!uiState.hasMicPermission) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Allow Mic")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenWakeWordSettings,
                                    border = BorderStroke(1.dp, CyanBorderSubtle),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Wake Privacy", color = IceCyan)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                border = BorderStroke(1.dp, CyanBorderSubtle),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Android Settings", color = BrushedSilver)
                            }
                        }
                    }
                }

                // Conversation History Controls
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = IceCyan)
                            Text("Conversation History Controls", style = MaterialTheme.typography.titleMedium, color = FrostWhite)
                        }
                        Text(
                            text = "${uiState.sessions.size} conversation sessions stored locally on your device in Room SQLite.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenHistory,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open Archive", color = IceCyan)
                            }
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                enabled = uiState.sessions.isNotEmpty(),
                                border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_clear_history_button")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = AlertCoral)
                                Spacer(Modifier.width(4.dp))
                                Text("Clear All", color = AlertCoral)
                            }
                        }
                    }
                }

                // Secure API Configuration
                KhizrGlassCard(accentGold = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = PulseEmerald)
                            Text(
                                text = "Secure API & Key Configuration",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FrostWhite
                            )
                        }
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = BrightGold, modifier = Modifier.padding(top = 2.dp))
                            Text(
                                text = "KHIZR contains zero hardcoded API keys in Kotlin or Gradle source files. Gemini AI & dual Male/Female neural voice calls route through Firebase AI Logic protected by Firebase App Check.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilver
                            )
                        }
                    }
                }

                // Build Profile, App ID & Data Safety Disclosure
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val variantLabel = if (BuildConfig.DEBUG) {
                            "Personal Build (Debug)"
                        } else {
                            "Google Play Public (Release)"
                        }
                        val appCheckLabel = if (BuildConfig.DEBUG) {
                            "Debug App Check Provider"
                        } else {
                            "Google Play Integrity"
                        }
                        Text(
                            text = "Build Profile & Data Safety",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FrostWhite
                        )
                        Text(
                            text = "Edition: $variantLabel\nApp ID: ${BuildConfig.APPLICATION_ID}\nApp Check: $appCheckLabel\nAutomation: Intent-Based (No Accessibility/Notification Access)\nCloud Backup: Disabled (local Room & DataStore stay on-device)",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceCyan
                        )
                        Text(
                            text = "Only prompts, voice clips, or photos you explicitly submit are transmitted over TLS to Firebase AI Logic. Coarse location is strictly optional; manual Maps search works without it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )
                    }
                }

                if (uiState.recentActionHistory.isNotEmpty()) {
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Recent Smart Action Security Log",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FrostWhite
                            )
                            uiState.recentActionHistory.take(5).forEach { entry ->
                                val color = when (entry.outcome) {
                                    com.example.intelligence.SecurityActionOutcome.EXECUTED -> PulseEmerald
                                    com.example.intelligence.SecurityActionOutcome.AWAITING_CONFIRMATION -> BrightGold
                                    else -> AlertCoral
                                }
                                Text(
                                    text = "[${entry.outcome.name}] ${entry.actionName}: ${entry.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
