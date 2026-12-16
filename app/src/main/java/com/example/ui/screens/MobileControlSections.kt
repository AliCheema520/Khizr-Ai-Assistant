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
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import kotlin.math.roundToInt

@Composable
fun AutomationLiveBannerCard(
    uiState: KhizrUiState,
    onStopAutomation: () -> Unit,
    onConfirmStep: (Boolean) -> Unit,
    onDismissClarification: () -> Unit = {}
) {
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
            clarification?.let { pending ->
                HorizontalDivider(color = CyanBorderSubtle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Clarification Needed (${pending.actionType.name})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BrightGold
                        )
                        Text(
                            text = pending.question,
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostWhite
                        )
                        if (pending.exampleHint.isNotBlank()) {
                            Text(
                                text = "Reply e.g. \"${pending.exampleHint}\" or \"Cancel\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetrySlate
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDismissClarification,
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("cancel_action_clarification_button")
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
    onRefreshTelemetry: () -> Unit = {},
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
                        color = IceCyan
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
                            tint = ElectricCyan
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
                        tint = if (telemetry.batteryPercent in 0..20) AlertCoral else PulseEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Battery", style = MaterialTheme.typography.bodySmall, color = BrushedSilver, modifier = Modifier.weight(1f))
                    Text(batteryLabel, style = MaterialTheme.typography.labelMedium, color = FrostWhite)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SdStorage, contentDescription = null, tint = BrightGold, modifier = Modifier.size(18.dp))
                    Text("Internal Storage", style = MaterialTheme.typography.bodySmall, color = BrushedSilver, modifier = Modifier.weight(1f))
                    Text(storageLabel, style = MaterialTheme.typography.labelMedium, color = FrostWhite)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text("Network", style = MaterialTheme.typography.bodySmall, color = BrushedSilver, modifier = Modifier.weight(1f))
                    Text(telemetry.networkStatusLabel, style = MaterialTheme.typography.labelMedium, color = FrostWhite)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntentAutomationSection(
    uiState: KhizrUiState,
    onRunCommand: (String) -> Unit
) {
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
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = PulseEmerald)
                        Text(
                            text = "Intent-Based Smart Automation",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FrostWhite
                        )
                    }
                    Surface(
                        color = PulseEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, PulseEmerald.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "PLAY-SAFE",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Executes multi-step voice or text commands using official Android Intents (Alarms, Timers, Calendar, Spotify/Music, YouTube, Maps, Play Store, Email/SMS/WhatsApp/Dialer drafts) plus Notes/To-Do and live Hardware Telemetry — with zero Accessibility, SMS, or Notification Listener permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrushedSilver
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
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BrightGold)
                    Text(
                        text = "Multi-Step Command Runner",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = FrostWhite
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
                                selectedContainerColor = ElectricCyan,
                                selectedLabelColor = ObsidianVoid,
                                containerColor = DeepNavy.copy(alpha = 0.85f),
                                labelColor = IceCyan
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = commandDraft == cmd,
                                borderColor = CyanBorderSubtle,
                                selectedBorderColor = ElectricCyan
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = commandDraft,
                    onValueChange = { commandDraft = it },
                    label = { Text("Smart command (English / Roman Urdu / Urdu)") },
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
