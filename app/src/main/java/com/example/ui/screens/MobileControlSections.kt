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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smart.AutomationStepStatus
import com.example.smart.KhizrSmartActionsHelper
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.theme.LocalKhizrTheme
import kotlin.math.roundToInt

@Composable
fun AutomationLiveBannerCard(
    uiState: KhizrUiState,
    onStopAutomation: () -> Unit,
    onConfirmStep: (Boolean) -> Unit,
    onDismissClarification: () -> Unit = {},
    onPauseAutomation: () -> Unit = {},
    onResumeAutomation: () -> Unit = {}
) {
    val theme = LocalKhizrTheme.current
    val auto = uiState.automationState
    val clarification = uiState.pendingActionClarification
    if (!auto.isRunning && auto.steps.isEmpty() && auto.pendingConfirmationStep == null && clarification == null) return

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
                            color = theme.primaryAccent,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = theme.secondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = auto.statusNote.ifBlank { "Assistant Automation" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (auto.isRunning || auto.pendingConfirmationStep != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (auto.isRunning && auto.pendingConfirmationStep == null) {
                            OutlinedButton(
                                onClick = if (auto.isPaused) onResumeAutomation else onPauseAutomation,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, if (auto.isPaused) theme.successColor else theme.secondaryAccent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(if (auto.isPaused) "automation_resume_button" else "automation_pause_button")
                            ) {
                                Text(
                                    text = if (auto.isPaused) "Resume" else "Pause",
                                    color = if (auto.isPaused) theme.successColor else theme.secondaryAccent
                                )
                            }
                        }
                        Button(
                            onClick = onStopAutomation,
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = theme.errorColor, contentColor = theme.textPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("automation_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop Automation", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                }
            }

            if (auto.steps.isNotEmpty()) {
                val doneCount = auto.steps.count { it.status == AutomationStepStatus.COMPLETED }
                LinearProgressIndicator(
                    progress = { (doneCount.toFloat() / auto.steps.size.toFloat()).coerceIn(0f, 1f) },
                    color = if (auto.isPaused) theme.warningColor else theme.primaryAccent,
                    trackColor = theme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (auto.currentGoal.isNotBlank()) {
                Text(
                    text = "Command: ${auto.currentGoal}",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            auto.steps.forEach { step ->
                val stepColor = when (step.status) {
                    AutomationStepStatus.COMPLETED -> theme.successColor
                    AutomationStepStatus.RUNNING -> theme.primaryAccent
                    AutomationStepStatus.PAUSED -> theme.warningColor
                    AutomationStepStatus.WAITING_CONFIRMATION -> theme.secondaryAccent
                    AutomationStepStatus.FAILED, AutomationStepStatus.CANCELLED -> theme.errorColor
                    AutomationStepStatus.SKIPPED, AutomationStepStatus.PENDING -> theme.textMuted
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
                        color = if (step.status == AutomationStepStatus.PENDING) theme.textSecondary else theme.textPrimary,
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
                HorizontalDivider(color = theme.borderSubtle)
                Text(
                    text = "Confirmation required before executing: ${pending.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.secondaryAccent
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onConfirmStep(true) },
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = theme.successColor, contentColor = theme.onPrimaryAccent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("automation_confirm_step_button")
                    ) {
                        Text("Confirm Action")
                    }
                    OutlinedButton(
                        onClick = { onConfirmStep(false) },
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.errorColor),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("automation_cancel_step_button")
                    ) {
                        Text("Cancel", color = theme.errorColor)
                    }
                }
            }
            clarification?.let { pending ->
                HorizontalDivider(color = theme.borderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Clarification Needed (${pending.actionType.name})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.secondaryAccent
                        )
                        Text(
                            text = pending.question,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textPrimary
                        )
                        if (pending.exampleHint.isNotBlank()) {
                            Text(
                                text = "Reply e.g. \"${pending.exampleHint}\" or \"Cancel\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textMuted
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDismissClarification,
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("cancel_action_clarification_button")
                    ) {
                        Text("Cancel", color = theme.errorColor)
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
    onRefreshTelemetry: () -> Unit = {},
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onToggleTorch: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenAppSettings: () -> Unit,
    onNotify: (String) -> Unit
) {
    val theme = LocalKhizrTheme.current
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
        // Live Battery, Storage & Network Telemetry
        KhizrGlassCard(
            highlighted = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("device_telemetry_health_card")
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
                    Text(
                        text = "Live System Health Telemetry",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.primaryAccent
                    )
                    IconButton(
                        onClick = onRefreshTelemetry,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("device_telemetry_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh device telemetry",
                            tint = theme.primaryAccent
                        )
                    }
                }

                val batteryLabel = if (telemetry.batteryPercent >= 0) {
                    val temp = telemetry.batteryTempCelsius?.let { String.format(java.util.Locale.US, " • %.1f°C", it) }.orEmpty()
                    val status = if (telemetry.isBatteryCharging) "Charging" else "On Battery"
                    "${telemetry.batteryPercent}% ($status$temp)"
                } else {
                    "Unavailable"
                }
                val storageLabel = if (telemetry.totalStorageGb > 0.0) {
                    String.format(java.util.Locale.US, "%.1f GB free / %.1f GB", telemetry.freeStorageGb, telemetry.totalStorageGb)
                } else {
                    "Unavailable"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (telemetry.isBatteryCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        contentDescription = null,
                        tint = if (telemetry.batteryPercent in 0..20) theme.errorColor else theme.successColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Battery", style = MaterialTheme.typography.bodySmall, color = theme.textSecondary, modifier = Modifier.weight(1f))
                    Text(batteryLabel, style = MaterialTheme.typography.labelMedium, color = theme.textPrimary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SdStorage, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                    Text("Internal Storage", style = MaterialTheme.typography.bodySmall, color = theme.textSecondary, modifier = Modifier.weight(1f))
                    Text(storageLabel, style = MaterialTheme.typography.labelMedium, color = theme.textPrimary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(18.dp))
                    Text("Network", style = MaterialTheme.typography.bodySmall, color = theme.textSecondary, modifier = Modifier.weight(1f))
                    Text(telemetry.networkStatusLabel, style = MaterialTheme.typography.labelMedium, color = theme.textPrimary)
                }
            }
        }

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
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = theme.primaryAccent)
                        Text(
                            text = "Permissions & Active Services",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                    }
                    OutlinedButton(onClick = onOpenAppSettings, shape = theme.buttonShape, border = BorderStroke(1.dp, theme.borderSubtle)) {
                        Text("App Info", color = theme.primaryAccent, style = MaterialTheme.typography.labelMedium)
                    }
                }
                StatusBadgeLine("App Discovery (<queries>)", if (uiState.installedApps.isNotEmpty()) "GRANTED" else "CHECKING", uiState.installedApps.isNotEmpty())
                StatusBadgeLine("Microphone (Voice)", if (uiState.hasMicPermission) "GRANTED" else "REQUIRED", uiState.hasMicPermission)
                StatusBadgeLine("Location (Optional)", if (telemetry.hasCoarseLocation) "GRANTED" else "OPTIONAL", telemetry.hasCoarseLocation)
                StatusBadgeLine("Intent Smart Automation", "PLAY-SAFE", true)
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
                    color = theme.secondaryAccent
                )

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Media Volume", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                        }
                        Text("${mediaSlider.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = theme.primaryAccent)
                    }
                    Slider(
                        value = mediaSlider,
                        onValueChange = { mediaSlider = it },
                        onValueChangeFinished = { onMediaVolumeChange(mediaSlider.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = theme.primaryAccent, activeTrackColor = theme.primaryAccent, inactiveTrackColor = theme.surfaceContainer),
                        modifier = Modifier.testTag("smart_media_volume_slider")
                    )
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ring Volume", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                        }
                        Text("${ringSlider.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = theme.secondaryAccent)
                    }
                    Slider(
                        value = ringSlider,
                        onValueChange = { ringSlider = it },
                        onValueChangeFinished = { onRingVolumeChange(ringSlider.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = theme.secondaryAccent, activeTrackColor = theme.secondaryAccent, inactiveTrackColor = theme.surfaceContainer),
                        modifier = Modifier.testTag("smart_ring_volume_slider")
                    )
                }

                HorizontalDivider(color = theme.borderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("System Brightness", style = MaterialTheme.typography.bodyMedium, color = theme.textPrimary)
                        }
                        Text(
                            text = if (telemetry.canWriteSystemSettings) "${brightnessSlider.roundToInt()}%" else "Permission Needed",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (telemetry.canWriteSystemSettings) theme.successColor else theme.secondaryAccent
                        )
                    }
                    if (telemetry.canWriteSystemSettings) {
                        Slider(
                            value = brightnessSlider,
                            onValueChange = { brightnessSlider = it },
                            onValueChangeFinished = { onBrightnessChange(brightnessSlider.roundToInt()) },
                            valueRange = 5f..100f,
                            colors = SliderDefaults.colors(thumbColor = theme.textPrimary, activeTrackColor = theme.primaryAccent, inactiveTrackColor = theme.surfaceContainer),
                            modifier = Modifier.testTag("smart_brightness_slider")
                        )
                    } else {
                        OutlinedButton(
                            onClick = { KhizrSmartActionsHelper.openModifyWriteSettings(context) },
                            shape = theme.buttonShape,
                            border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.6f))
                        ) {
                            Text("Allow Modify System Settings", color = theme.secondaryAccent)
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
                    color = theme.textPrimary
                )
                Text(
                    text = "Flashlight & DND use direct Android APIs; Wi-Fi, Bluetooth, Location, and Airplane Mode open official Android panels (required on Android 10+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textMuted
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (telemetry.hasFlashlight) {
                        Button(
                            onClick = { onToggleTorch(!uiState.isTorchOn) },
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isTorchOn) theme.secondaryAccent else theme.surfaceContainer,
                                contentColor = if (uiState.isTorchOn) theme.onSecondaryAccent else theme.textPrimary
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
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (telemetry.isDndActive) theme.primaryAccent else theme.surfaceContainer,
                            contentColor = if (telemetry.isDndActive) theme.onPrimaryAccent else theme.textPrimary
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
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.borderSubtle),
                        modifier = Modifier.testTag("device_wifi_panel")
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Wi-Fi (${if (telemetry.isWifiEnabled) "ON" else "OFF"})", color = theme.primaryAccent)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openBluetoothSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Bluetooth settings.") }
                        },
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.borderSubtle),
                        modifier = Modifier.testTag("device_bluetooth_panel")
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bluetooth (${if (telemetry.isBluetoothEnabled) "ON" else "OFF"})", color = theme.primaryAccent)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openLocationSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Location settings.") }
                        },
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.borderSubtle)
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Location", color = theme.textPrimary)
                    }

                    OutlinedButton(
                        onClick = {
                            KhizrSmartActionsHelper.openAirplaneModeSettings(context)
                                .onFailure { onNotify(it.localizedMessage ?: "Cannot open Airplane settings.") }
                        },
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.borderSubtle)
                    ) {
                        Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Airplane Mode", color = theme.textSecondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntentAutomationSection(
    uiState: KhizrUiState,
    onRunCommand: (String) -> Unit
) {
    val theme = LocalKhizrTheme.current
    var commandDraft by rememberSaveable { mutableStateOf("KHIZR, YouTube kholo aur Naat search karo") }

    val quickExamples = remember {
        listOf(
            "YouTube Search" to "KHIZR, YouTube kholo aur Naat search karo",
            "Alarm 6:30 AM" to "Subah 6:30 AM ka alarm lagao",
            "5 Min Timer" to "5 minute ka timer lagao",
            "Calendar Event" to "Project review ka reminder calendar mein add karo",
            "Spotify Music" to "Spotify par Coke Studio search karo",
            "Maps Mosque" to "Maps par Faisal Mosque search karo",
            "Play Store" to "Play Store par Telegram search karo",
            "Save To-Do" to "To-do add karo Pay electricity bill",
            "Email Draft" to "Email likho Assalam o Alaikum, please find today's update",
            "SMS Draft" to "SMS likho Main 10 minute mein aa raha hoon",
            "WhatsApp Draft" to "WhatsApp par Assalam-o-Alaikum message likho",
            "Focus Mode" to "Focus mode on karo",
            "Sleep Mode" to "Sleep mode start karo",
            "Battery & Storage" to "Battery aur storage check karo"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        KhizrGlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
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
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = theme.successColor)
                        Text(
                            text = "Intent-Based Smart Automation",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                    }
                    Surface(
                        color = theme.successColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, theme.successColor.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "PLAY-SAFE",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.successColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Executes multi-step voice or text commands using official Android Intents (Alarms, Timers, Calendar, Spotify/Music, YouTube, Maps, Play Store, Email/SMS/WhatsApp/Dialer drafts) plus Notes/To-Do and live Hardware Telemetry — with zero Accessibility, SMS, or Notification Listener permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary
                )
            }
        }

        KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = theme.secondaryAccent)
                    Text(
                        text = "Multi-Step Command Runner",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickExamples.forEach { (label, cmd) ->
                        FilterChip(
                            selected = commandDraft == cmd,
                            onClick = { commandDraft = cmd },
                            label = { Text(label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = theme.primaryAccent,
                                selectedLabelColor = theme.onPrimaryAccent,
                                containerColor = theme.surfaceContainer.copy(alpha = 0.85f),
                                labelColor = theme.primaryAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = commandDraft == cmd,
                                borderColor = theme.borderSubtle,
                                selectedBorderColor = theme.primaryAccent
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = commandDraft,
                    onValueChange = { commandDraft = it },
                    label = { Text("Smart command (English / Roman Urdu / Urdu)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.primaryAccent,
                        unfocusedBorderColor = theme.borderSubtle,
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_command_input")
                )

                Button(
                    onClick = { if (commandDraft.isNotBlank()) onRunCommand(commandDraft) },
                    enabled = commandDraft.isNotBlank() && !uiState.automationState.isRunning,
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.secondaryAccent, contentColor = theme.onSecondaryAccent),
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
private fun StatusBadgeLine(
    label: String,
    status: String,
    granted: Boolean
) {
    val theme = LocalKhizrTheme.current
    val badgeColor = if (granted) theme.successColor else theme.secondaryAccent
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
            Text(label, style = MaterialTheme.typography.bodySmall, color = theme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
