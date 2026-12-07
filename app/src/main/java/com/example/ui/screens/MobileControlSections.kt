package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.smart.AutomationStepStatus
import com.example.smart.KhizrNotificationItem
import com.example.smart.KhizrSmartActionsHelper
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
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
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AutomationLiveBannerCard(
    uiState: KhizrUiState,
    onStopAutomation: () -> Unit,
    onConfirmStep: (Boolean) -> Unit
) {
    val auto = uiState.automationState
    if (!auto.isRunning && auto.steps.isEmpty() && auto.pendingConfirmationStep == null) return

    KhizrGlassCard(
        highlighted = auto.isRunning || auto.pendingConfirmationStep != null,
        accentGold = auto.pendingConfirmationStep != null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("automation_live_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (auto.isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ElectricCyan,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = BrightGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = auto.statusNote.ifBlank { "Assistant Automation" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = FrostWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (auto.isRunning || auto.pendingConfirmationStep != null) {
                    Button(
                        onClick = onStopAutomation,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCoral, contentColor = FrostWhite),
                        modifier = Modifier.testTag("automation_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop Automation", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            }

            if (auto.currentGoal.isNotBlank()) {
                Text(
                    text = "Command: ${auto.currentGoal}",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrushedSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            auto.steps.forEach { step ->
                val stepColor = when (step.status) {
                    AutomationStepStatus.COMPLETED -> PulseEmerald
                    AutomationStepStatus.RUNNING -> ElectricCyan
                    AutomationStepStatus.WAITING_CONFIRMATION -> BrightGold
                    AutomationStepStatus.FAILED, AutomationStepStatus.CANCELLED -> AlertCoral
                    AutomationStepStatus.PENDING -> TelemetrySlate
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${step.id}.",
                        style = MaterialTheme.typography.labelSmall,
                        color = stepColor
                    )
                    Text(
                        text = step.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (step.status == AutomationStepStatus.PENDING) BrushedSilver else FrostWhite,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = step.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = stepColor
                    )
                }
            }

            auto.pendingConfirmationStep?.let { pending ->
                HorizontalDivider(color = CyanBorderSubtle)
                Text(
                    text = "Confirmation required before executing: ${pending.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrightGold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onConfirmStep(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = PulseEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("automation_confirm_step_button")
                    ) {
                        Text("Confirm Action")
                    }
                    OutlinedButton(
                        onClick = { onConfirmStep(false) },
                        border = BorderStroke(1.dp, AlertCoral),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("automation_cancel_step_button")
                    ) {
                        Text("Cancel", color = AlertCoral)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceControlSection(
    uiState: KhizrUiState,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onToggleTorch: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenAppSettings: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val telemetry = uiState.deviceTelemetry

    var mediaSlider by remember(telemetry.mediaVolumePercent) {
        mutableFloatStateOf(telemetry.mediaVolumePercent.toFloat())
    }
    var ringSlider by remember(telemetry.ringVolumePercent) {
        mutableFloatStateOf(telemetry.ringVolumePercent.toFloat())
    }
    var brightnessSlider by remember(telemetry.brightnessPercent) {
        mutableFloatStateOf(telemetry.brightnessPercent.toFloat())
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Permissions Overview
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricCyan)
                        Text(
                            text = "Permissions & Active Services",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FrostWhite
                        )
                    }
                    OutlinedButton(onClick = onOpenAppSettings, border = BorderStroke(1.dp, CyanBorderSubtle)) {
                        Text("App Info", color = IceCyan, style = MaterialTheme.typography.labelMedium)
                    }
                }
                StatusBadgeLine("App Discovery (<queries>)", if (uiState.installedApps.isNotEmpty()) "GRANTED" else "CHECKING", uiState.installedApps.isNotEmpty())
                StatusBadgeLine("Microphone (Voice)", if (uiState.hasMicPermission) "GRANTED" else "REQUIRED", uiState.hasMicPermission)
                StatusBadgeLine("Location (Optional)", if (telemetry.hasCoarseLocation) "GRANTED" else "OPTIONAL", telemetry.hasCoarseLocation)
                if (BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS) {
                    StatusBadgeLine("Accessibility Assistant", if (uiState.accessibilityState.isServiceConnected) "ACTIVE" else if (telemetry.isAccessibilityEnabled) "ENABLED" else "OFF", uiState.accessibilityState.isServiceConnected || telemetry.isAccessibilityEnabled)
                    StatusBadgeLine("Notification Listener", if (telemetry.isNotificationListenerEnabled) "GRANTED" else "OPTIONAL", telemetry.isNotificationListenerEnabled)
                } else {
                    StatusBadgeLine("Public Play Build", "COMPLIANT", true)
                }
                StatusBadgeLine("Modify System Settings", if (telemetry.canWriteSystemSettings) "GRANTED" else "OPTIONAL", telemetry.canWriteSystemSettings)
                StatusBadgeLine("Do Not Disturb Policy", if (telemetry.isDndPolicyGranted) "GRANTED" else "OPTIONAL", telemetry.isDndPolicyGranted)
            }
        }

        // Audio & Display Sliders
        KhizrGlassCard(highlighted = true, accentGold = true, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Volume & Display Controls",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = BrightGold
                )

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Media Volume", style = MaterialTheme.typography.bodyMedium, color = FrostWhite)
                        }
                        Text("${mediaSlider.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = mediaSlider,
                        onValueChange = { mediaSlider = it },
                        onValueChangeFinished = { onMediaVolumeChange(mediaSlider.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = IceCyan, activeTrackColor = ElectricCyan, inactiveTrackColor = TacticalNavy),
                        modifier = Modifier.testTag("smart_media_volume_slider")
                    )
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = BrightGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ring Volume", style = MaterialTheme.typography.bodyMedium, color = FrostWhite)
                        }
                        Text("${ringSlider.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = BrightGold)
                    }
                    Slider(
                        value = ringSlider,
                        onValueChange = { ringSlider = it },
                        onValueChangeFinished = { onRingVolumeChange(ringSlider.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = BrightGold, activeTrackColor = BrightGold, inactiveTrackColor = TacticalNavy),
                        modifier = Modifier.testTag("smart_ring_volume_slider")
                    )
                }

                HorizontalDivider(color = CyanBorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = SilverChrome, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("System Brightness", style = MaterialTheme.typography.bodyMedium, color = FrostWhite)
                        }
                        Text(
                            text = if (telemetry.canWriteSystemSettings) "${brightnessSlider.roundToInt()}%" else "Permission Needed",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (telemetry.canWriteSystemSettings) PulseEmerald else BrightGold
                        )
                    }
                    if (telemetry.canWriteSystemSettings) {
                        Slider(
                            value = brightnessSlider,
                            onValueChange = { brightnessSlider = it },
                            onValueChangeFinished = { onBrightnessChange(brightnessSlider.roundToInt()) },
                            valueRange = 5f..100f,
                            colors = SliderDefaults.colors(thumbColor = SilverChrome, activeTrackColor = ElectricCyan, inactiveTrackColor = TacticalNavy),
                            modifier = Modifier.testTag("smart_brightness_slider")
                        )
                    } else {
                        OutlinedButton(
                            onClick = { KhizrSmartActionsHelper.openModifyWriteSettings(context) },
                            border = BorderStroke(1.dp, BrightGold.copy(alpha = 0.6f))
                        ) {
                            Text("Allow Modify System Settings", color = BrightGold)
                        }
                    }
                }
            }
        }

        // Phase 4 Quick Controls & Supported Android Settings Panels
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Hardware & System Panels (Android APIs)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
                Text(
                    text = "Flashlight & DND use direct Android APIs; Wi-Fi, Bluetooth, Location, and Airplane Mode open official Android panels (required on Android 10+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TelemetrySlate
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (telemetry.hasFlashlight) {
                        Button(
                            onClick = { onToggleTorch(!uiState.isTorchOn) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isTorchOn) BrightGold else TacticalNavy,
                                contentColor = if (uiState.isTorchOn) ObsidianVoid else FrostWhite
                            ),
                            modifier = Modifier.testTag("device_torch_toggle")
                        ) {
                            Icon(Icons.Rounded.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (uiState.isTorchOn) "Flashlight: ON" else "Flashlight: OFF")
                        }
                    }

                    Button(
                        onClick = {
                            if (telemetry.isDndPolicyGranted) {
                                onToggleDnd(!telemetry.isDndActive)
                            } else {
                                KhizrSmartActionsHelper.openDndPolicySettings(context)
                                    .onFailure { onNotify(it.localizedMessage ?: "Cannot open DND settings.") }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (telemetry.isDndActive) ElectricCyan else TacticalNavy,
                            contentColor = if (telemetry.isDndActive) ObsidianVoid else FrostWhite
                        ),
                        modifier = Modifier.testTag("device_dnd_toggle")
                    ) {
                        Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                !telemetry.isDndPolicyGranted -> "Grant DND Access"
                                telemetry.isDndActive -> "DND: ON"
                                else -> "DND: OFF"
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openWifiPanel(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Wi-Fi panel.") }
                        },
                        border = BorderStroke(1.dp, CyanBorderSubtle),
                        modifier = Modifier.testTag("device_wifi_panel")
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Wi-Fi (${if (telemetry.isWifiEnabled) "ON" else "OFF"})", color = IceCyan)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openBluetoothSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Bluetooth settings.") }
                        },
                        border = BorderStroke(1.dp, CyanBorderSubtle),
                        modifier = Modifier.testTag("device_bluetooth_panel")
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bluetooth (${if (telemetry.isBluetoothEnabled) "ON" else "OFF"})", color = IceCyan)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openLocationSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Location settings.") }
                        },
                        border = BorderStroke(1.dp, CyanBorderSubtle)
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = BrightGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Location", color = SilverChrome)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openAirplaneModeSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Airplane settings.") }
                        },
                        border = BorderStroke(1.dp, CyanBorderSubtle)
                    ) {
                        Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, tint = SilverChrome, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Airplane Mode", color = SilverChrome)
                    }
                }
            }
        }
    }
}

@Composable
fun AccessibilityAutomationSection(
    uiState: KhizrUiState,
    onOpenAccessibilitySettings: () -> Unit,
    onTogglePauseAccessibility: (Boolean) -> Unit,
    onStopAccessibilityImmediately: () -> Unit,
    onRunCommand: (String) -> Unit
) {
    val a11y = uiState.accessibilityState
    var commandDraft by rememberSaveable { mutableStateOf("KHIZR, YouTube kholo aur Naat search karo") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Phase 2 Optional Accessibility Service Card
        KhizrGlassCard(
            highlighted = a11y.isServiceConnected,
            accentGold = a11y.isPausedByUser || a11y.isProtectedWindow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = ElectricCyan)
                        Text(
                            text = "Screen Assistant (Phase 2)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FrostWhite
                        )
                    }
                    val statusLabel = when {
                        !a11y.isServiceConnected -> "OFF"
                        a11y.isPausedByUser -> "PAUSED"
                        a11y.isProtectedWindow -> "PROTECTED"
                        else -> "ACTIVE"
                    }
                    val statusColor = when {
                        !a11y.isServiceConnected -> TelemetrySlate
                        a11y.isPausedByUser || a11y.isProtectedWindow -> BrightGold
                        else -> PulseEmerald
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Why it is needed: Optional Accessibility permission lets KHIZR scroll supported apps, tap visible buttons, type search text, or read non-sensitive screen content ONLY when you ask. Password fields, lock screens, and credential screens are blocked automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrushedSilver
                )

                if (a11y.activePackage.isNotBlank()) {
                    Text(
                        text = "Current foreground window: ${a11y.activePackage}" +
                            if (a11y.isProtectedWindow) " (Protected — automation paused)" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (a11y.isProtectedWindow) BrightGold else IceCyan
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("a11y_open_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (a11y.isServiceConnected) "Android Settings" else "Enable in Settings")
                    }

                    if (a11y.isServiceConnected) {
                        OutlinedButton(
                            onClick = { onTogglePauseAccessibility(!a11y.isPausedByUser) },
                            border = BorderStroke(1.dp, BrightGold),
                            modifier = Modifier.testTag("a11y_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (a11y.isPausedByUser) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = BrightGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (a11y.isPausedByUser) "Resume" else "Pause", color = BrightGold)
                        }
                    }
                }

                if (a11y.isServiceConnected) {
                    Button(
                        onClick = onStopAccessibilityImmediately,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCoral, contentColor = FrostWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("a11y_immediate_stop_button")
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop & Deactivate Accessibility Service")
                    }
                }
            }
        }

        // Phase 5 Multi-Step Automation Runner
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrightGold)
                    Text(
                        text = "Multi-Step Assistant Automation (Phase 5)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = FrostWhite
                    )
                }
                Text(
                    text = "Run multi-step commands in English, Roman Urdu, or Urdu. High-impact taps pause for your confirmation, and Stop halts execution immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TelemetrySlate
                )
                OutlinedTextField(
                    value = commandDraft,
                    onValueChange = { commandDraft = it },
                    label = { Text("Assistant command") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CyanBorderSubtle,
                        focusedTextColor = FrostWhite,
                        unfocusedTextColor = FrostWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_command_input")
                )
                Button(
                    onClick = { if (commandDraft.isNotBlank()) onRunCommand(commandDraft) },
                    enabled = commandDraft.isNotBlank() && !uiState.automationState.isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = BrightGold, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_run_command_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run Command")
                }
            }
        }
    }
}

@Composable
fun NotificationsManagerSection(
    uiState: KhizrUiState,
    onOpenNotificationSettings: () -> Unit,
    onToggleAllowedPackage: (String, Boolean) -> Unit,
    onSummarizeNotifications: () -> Unit,
    onRequestReplyConfirmation: (KhizrNotificationItem, String) -> Unit
) {
    val allowedSet = uiState.preferences.allowedNotificationPackages
    val isEnabled = uiState.deviceTelemetry.isNotificationListenerEnabled
    var appFilter by rememberSaveable { mutableStateOf("") }
    var replyTargetItem by remember { mutableStateOf<KhizrNotificationItem?>(null) }
    var replyDraft by remember { mutableStateOf("") }
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    if (replyTargetItem != null) {
        val target = replyTargetItem!!
        AlertDialog(
            onDismissRequest = { replyTargetItem = null },
            containerColor = DeepNavy,
            titleContentColor = BrightGold,
            textContentColor = BrushedSilver,
            title = { Text("Draft Reply (${target.appName})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Replying to: ${target.title}\nNext step will show a final confirmation before Android sends anything.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        placeholder = { Text("Type your reply…") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CyanBorderSubtle,
                            focusedTextColor = FrostWhite,
                            unfocusedTextColor = FrostWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val draft = replyDraft
                        replyTargetItem = null
                        replyDraft = ""
                        onRequestReplyConfirmation(target, draft)
                    },
                    enabled = replyDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
                ) {
                    Text("Review Reply")
                }
            },
            dismissButton = {
                TextButton(onClick = { replyTargetItem = null }) {
                    Text("Cancel", color = BrushedSilver)
                }
            }
        )
    }

    val filteredApps = remember(uiState.installedApps, appFilter) {
        val q = appFilter.trim()
        val list = if (q.isEmpty()) uiState.installedApps
        else uiState.installedApps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
        // Sort already-selected apps to the top for easy management
        list.sortedWith(compareByDescending<com.example.smart.InstalledAppInfo> { it.packageName in allowedSet }
            .thenBy { it.label.lowercase(Locale.ROOT) })
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Notification Listener Status Card
        KhizrGlassCard(highlighted = isEnabled, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = ElectricCyan)
                        Text(
                            text = "Notification Manager (Phase 3)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FrostWhite
                        )
                    }
                    Surface(
                        color = (if (isEnabled) PulseEmerald else BrightGold).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, (if (isEnabled) PulseEmerald else BrightGold).copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isEnabled) "ENABLED" else "PERMISSION NEEDED",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isEnabled) PulseEmerald else BrightGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "KHIZR reads notifications ONLY after you grant Notification Access AND select allowed apps below. Replies always require explicit confirmation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrushedSilver
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        border = BorderStroke(1.dp, CyanBorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notif_open_settings_button")
                    ) {
                        Text(if (isEnabled) "Notification Settings" else "Grant Notification Access", color = IceCyan)
                    }

                    Button(
                        onClick = onSummarizeNotifications,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notif_summarize_button")
                    ) {
                        Text("Summarize (${uiState.notifications.size})")
                    }
                }
            }
        }

        // Active Filtered Notifications List
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Active Selected Notifications (${uiState.notifications.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
                if (uiState.notifications.isEmpty()) {
                    Text(
                        text = if (!isEnabled) {
                            "Enable Notification Access above and pick allowed apps below to view summaries here."
                        } else if (allowedSet.isEmpty()) {
                            "No apps selected yet. Check the apps below that you want KHIZR to monitor."
                        } else {
                            "No active notifications from your ${allowedSet.size} selected app(s)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TelemetrySlate
                    )
                } else {
                    uiState.notifications.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DeepNavy.copy(alpha = 0.72f))
                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.appName} • ${item.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = BrightGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = timeFormatter.format(Date(item.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TelemetrySlate
                                )
                            }
                            if (item.text.isNotBlank()) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FrostWhite
                                )
                            }
                            if (item.canReply) {
                                OutlinedButton(
                                    onClick = {
                                        replyDraft = ""
                                        replyTargetItem = item
                                    },
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reply (Needs Confirmation)", color = IceCyan, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Allowed Apps Selector
        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Allowed Notification Apps (${allowedSet.size} selected)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
                OutlinedTextField(
                    value = appFilter,
                    onValueChange = { appFilter = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ElectricCyan) },
                    placeholder = { Text("Filter apps to allow/block…") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = CyanBorderSubtle,
                        focusedTextColor = FrostWhite,
                        unfocusedTextColor = FrostWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                filteredApps.take(16).forEach { app ->
                    val checked = app.packageName in allowedSet
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleAllowedPackage(app.packageName, !checked) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.bodyMedium, color = FrostWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = TelemetrySlate, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked -> onToggleAllowedPackage(app.packageName, isChecked) },
                            colors = CheckboxDefaults.colors(checkedColor = ElectricCyan, uncheckedColor = BrushedSilver)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgeLine(
    label: String,
    status: String,
    granted: Boolean
) {
    val badgeColor = if (granted) PulseEmerald else BrightGold
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = BrushedSilver, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Surface(
            color = badgeColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = badgeColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}
