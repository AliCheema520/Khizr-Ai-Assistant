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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.theme.LocalKhizrTheme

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
    onRequestContactsPermission: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onClearNotificationMemory: () -> Unit = {},
    onStartScreenSharing: () -> Unit = {},
    onStopScreenSharing: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    isAccessibilityEnabled: Boolean = false,
    isOverlayPermissionGranted: Boolean = false,
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenOverlaySettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val theme = LocalKhizrTheme.current
    var nameInput by remember(uiState.preferences.userName) { mutableStateOf(uiState.preferences.userName) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showNotificationDisclosure by remember { mutableStateOf(false) }

    if (showNotificationDisclosure) {
        AlertDialog(
            onDismissRequest = { showNotificationDisclosure = false },
            containerColor = theme.surfaceElevated,
            titleContentColor = theme.primaryAccent,
            textContentColor = theme.textSecondary,
            title = { Text("Enable Notification Access?") },
            text = {
                Text(
                    "KHIZR uses opt-in Notification Access so you can ask to read or reply to incoming chat messages.\n\n" +
                        "• OTPs, 2FA verification codes, banking/payment alerts, and protected app notifications are automatically ignored.\n" +
                        "• Up to 25 recent messages stay strictly in memory (never written to disk or uploaded) and clear immediately on disconnect or Clear Buffer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotificationDisclosure = false
                        onOpenNotificationSettings()
                    }
                ) {
                    Text("Continue to Settings", color = theme.primaryAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationDisclosure = false }) {
                    Text(stringResource(R.string.action_cancel), color = theme.textSecondary)
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = theme.surfaceElevated,
            titleContentColor = theme.primaryAccent,
            textContentColor = theme.textSecondary,
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAllHistory()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = theme.errorColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = theme.primaryAccent)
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
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = theme.secondaryAccent)
                            Text("Assistant Greeting Name", style = MaterialTheme.typography.titleMedium, color = theme.textPrimary)
                        }
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = theme.secondaryAccent,
                                unfocusedBorderColor = theme.borderSubtle,
                                focusedTextColor = theme.textPrimary,
                                unfocusedTextColor = theme.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onUpdateUserName(nameInput) },
                            enabled = nameInput.isNotBlank() && nameInput.trim() != uiState.preferences.userName,
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.secondaryAccent, contentColor = theme.onSecondaryAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Greeting Name")
                        }
                        if (onOpenEditProfile != null) {
                            OutlinedButton(
                                onClick = onOpenEditProfile,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Edit Full Profile & Avatar", color = theme.primaryAccent)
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
                                Icon(Icons.Rounded.Mic, contentDescription = null, tint = theme.primaryAccent)
                                Text("Microphone Control", style = MaterialTheme.typography.titleMedium, color = theme.textPrimary)
                            }
                            val permColor = if (uiState.hasMicPermission) theme.successColor else theme.errorColor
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
                            color = theme.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!uiState.hasMicPermission) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Allow Mic")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenWakeWordSettings,
                                    shape = theme.buttonShape,
                                    border = BorderStroke(1.dp, theme.borderSubtle),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Wake Privacy", color = theme.primaryAccent)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Android Settings", color = theme.textSecondary)
                            }
                        }
                    }
                }

                // Opt-In Permissions & Live Privacy Controls (Contacts, Notifications, Screen AI, Location)
                KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Opt-In Mobile & Screen Privacy Controls",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                        // Contacts Access
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Contacts, contentDescription = null, tint = theme.primaryAccent)
                                Column {
                                    Text("Contacts Lookup", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                                    Text("Used only when you ask to call or open someone's chat.", style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                }
                            }
                            Text(
                                text = if (uiState.hasContactsPermission) "GRANTED" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.hasContactsPermission) theme.successColor else theme.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!uiState.hasContactsPermission) {
                                Button(
                                    onClick = onRequestContactsPermission,
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Allow Contacts")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Manage in Settings", color = theme.textSecondary)
                            }
                        }

                        HorizontalDivider(color = theme.borderSubtle)

                        // Notification Reader
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = theme.secondaryAccent)
                                Column {
                                    Text("Notification Reader (Opt-In)", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                                    Text("Max 25 chat messages in RAM only; OTP & banking alerts ignored.", style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                }
                            }
                            Text(
                                text = if (uiState.isNotificationReaderEnabled) "ENABLED" else "DISABLED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isNotificationReaderEnabled) theme.successColor else theme.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (uiState.isNotificationReaderEnabled) onOpenNotificationSettings()
                                    else showNotificationDisclosure = true
                                },
                                shape = theme.buttonShape,
                                colors = ButtonDefaults.buttonColors(containerColor = theme.secondaryAccent, contentColor = theme.onSecondaryAccent),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(if (uiState.isNotificationReaderEnabled) "Notification Access" else "Enable Access")
                            }
                            OutlinedButton(
                                onClick = onClearNotificationMemory,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Clear Buffer", color = theme.textSecondary)
                            }
                        }

                        HorizontalDivider(color = theme.borderSubtle)

                        // Screen Sharing
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ScreenShare, contentDescription = null, tint = theme.primaryAccent)
                                Column {
                                    Text("Live Screen Understanding", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                                    Text("Shows persistent Android foreground notification; single-frame only.", style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                }
                            }
                            Text(
                                text = if (uiState.screenCaptureState.isSessionActive) "ACTIVE" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.screenCaptureState.isSessionActive) theme.successColor else theme.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (uiState.screenCaptureState.isSessionActive) {
                                Button(
                                    onClick = onStopScreenSharing,
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.errorColor, contentColor = theme.textPrimary),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Stop Screen Share")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onStartScreenSharing,
                                    shape = theme.buttonShape,
                                    border = BorderStroke(1.dp, theme.primaryAccent),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Opt In Screen AI", color = theme.primaryAccent)
                                }
                            }
                            OutlinedButton(
                                onClick = onRequestLocationPermission,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.borderSubtle),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (uiState.deviceTelemetry.hasCoarseLocation) "Location: ON" else "Weather Location",
                                    color = if (uiState.deviceTelemetry.hasCoarseLocation) theme.successColor else theme.textSecondary
                                )
                            }
                        }

                        HorizontalDivider(color = theme.borderSubtle)

                        // Accessibility & Floating Presence Overlay
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = theme.primaryAccent)
                                Column {
                                    Text("Accessibility Screen Assistant", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                                    Text("Opt-in UI help during Live Sessions; blocks passwords, OTPs & banking apps.", style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                }
                            }
                            Text(
                                text = if (isAccessibilityEnabled) "ENABLED" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAccessibilityEnabled) theme.successColor else theme.textMuted
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, tint = theme.secondaryAccent)
                                Column {
                                    Text("Floating KHIZR Overlay", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                                    Text("Optional floating control bubble; auto-hides on sensitive screens.", style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
                                }
                            }
                            Text(
                                text = if (isOverlayPermissionGranted) "READY" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOverlayPermissionGranted) theme.successColor else theme.textMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenAccessibilitySettings,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, if (isAccessibilityEnabled) theme.successColor else theme.borderSubtle),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("privacy_accessibility_button")
                            ) {
                                Text(
                                    text = if (isAccessibilityEnabled) "Manage Access" else "Accessibility",
                                    color = if (isAccessibilityEnabled) theme.successColor else theme.textSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenOverlaySettings,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, if (isOverlayPermissionGranted) theme.secondaryAccent else theme.borderSubtle),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("privacy_overlay_button")
                            ) {
                                Text(
                                    text = if (isOverlayPermissionGranted) "Manage Overlay" else "Floating Overlay",
                                    color = if (isOverlayPermissionGranted) theme.secondaryAccent else theme.textSecondary
                                )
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
                            Icon(Icons.Rounded.History, contentDescription = null, tint = theme.primaryAccent)
                            Text("Conversation History Controls", style = MaterialTheme.typography.titleMedium, color = theme.textPrimary)
                        }
                        Text(
                            text = "${uiState.sessions.size} conversation sessions stored locally on your device in Room SQLite.",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenHistory,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open Archive", color = theme.primaryAccent)
                            }
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                enabled = uiState.sessions.isNotEmpty(),
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_clear_history_button")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = theme.errorColor)
                                Spacer(Modifier.width(4.dp))
                                Text("Clear All", color = theme.errorColor)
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
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = theme.successColor)
                            Text(
                                text = "Secure API & Key Configuration",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.padding(top = 2.dp))
                            Text(
                                text = "KHIZR contains zero hardcoded API keys in Kotlin or Gradle source files. Gemini AI & dual Male/Female neural voice calls route through Firebase AI Logic protected by Firebase App Check.",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary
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
                            "Debug App Check (one-time sideload registration)"
                        } else {
                            "Google Play Integrity"
                        }
                        Text(
                            text = "Build Profile & Data Safety",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                        Text(
                            text = "Edition: $variantLabel\nApp ID: ${BuildConfig.APPLICATION_ID}\nApp Check: $appCheckLabel\nAutomation: Intent-Based + Opt-In Notification Reader, MediaProjection & Accessibility Service (protected by Safety Guard)\nAI Gateway: Direct Firebase AI Logic (Authenticated Backend Proxy pending deployment)\nCloud Backup: Disabled (local Room & DataStore stay on-device)",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.primaryAccent
                        )
                        Text(
                            text = "Only prompts, voice clips, or photos you explicitly submit are transmitted over TLS to Firebase AI Logic. Coarse location is strictly optional; manual Maps search works without it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textMuted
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
                                color = theme.textPrimary
                            )
                            uiState.recentActionHistory.take(5).forEach { entry ->
                                val color = when (entry.outcome) {
                                    com.example.intelligence.SecurityActionOutcome.EXECUTED -> theme.successColor
                                    com.example.intelligence.SecurityActionOutcome.AWAITING_CONFIRMATION -> theme.secondaryAccent
                                    else -> theme.errorColor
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
