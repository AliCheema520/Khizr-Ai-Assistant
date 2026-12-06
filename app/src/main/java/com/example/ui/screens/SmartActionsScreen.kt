package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smart.KhizrSmartActionsHelper
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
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
fun SmartActionsScreen(
    uiState: KhizrUiState,
    onRefreshTelemetry: () -> Unit,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val telemetry = uiState.deviceTelemetry

    var appFilter by rememberSaveable { mutableStateOf("") }
    var mediaSlider by remember(telemetry.mediaVolumePercent) {
        mutableFloatStateOf(telemetry.mediaVolumePercent.toFloat())
    }
    var ringSlider by remember(telemetry.ringVolumePercent) {
        mutableFloatStateOf(telemetry.ringVolumePercent.toFloat())
    }
    var brightnessSlider by remember(telemetry.brightnessPercent) {
        mutableFloatStateOf(telemetry.brightnessPercent.toFloat())
    }

    LaunchedEffect(Unit) {
        onRefreshTelemetry()
    }

    val filteredApps = remember(uiState.installedApps, appFilter) {
        val q = appFilter.trim()
        val list = if (q.isEmpty()) uiState.installedApps
        else uiState.installedApps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
        list.take(24)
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
                title = "Smart Actions",
                subtitle = "Device controls & launchable installed apps",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Real Device Volume & Brightness Controls
                KhizrGlassCard(
                    highlighted = true,
                    accentGold = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Device Control (Android System APIs)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = BrightGold
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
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
                                colors = SliderDefaults.colors(
                                    thumbColor = IceCyan,
                                    activeTrackColor = ElectricCyan,
                                    inactiveTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("smart_media_volume_slider")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = BrightGold, modifier = Modifier.size(18.dp))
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
                                colors = SliderDefaults.colors(
                                    thumbColor = BrightGold,
                                    activeTrackColor = BrightGold,
                                    inactiveTrackColor = TacticalNavy
                                ),
                                modifier = Modifier.testTag("smart_ring_volume_slider")
                            )
                        }

                        HorizontalDivider(color = CyanBorderSubtle)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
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
                                    colors = SliderDefaults.colors(
                                        thumbColor = SilverChrome,
                                        activeTrackColor = ElectricCyan,
                                        inactiveTrackColor = TacticalNavy
                                    ),
                                    modifier = Modifier.testTag("smart_brightness_slider")
                                )
                            } else {
                                Text(
                                    text = "Android requires \"Modify system settings\" permission before KHIZR can change screen brightness.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TelemetrySlate
                                )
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

                // Real Installed App Launcher Section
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
                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = PulseEmerald)
                            Text(
                                text = "Installed Apps (${uiState.installedApps.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FrostWhite
                            )
                        }
                        Text(
                            text = "Discovered via standard Android CATEGORY_LAUNCHER intent query (Play-compliant).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelemetrySlate
                        )

                        OutlinedTextField(
                            value = appFilter,
                            onValueChange = { appFilter = it },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ElectricCyan) },
                            placeholder = { Text("Filter installed apps…") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = CyanBorderSubtle,
                                focusedTextColor = FrostWhite,
                                unfocusedTextColor = FrostWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("smart_apps_search_input")
                        )

                        if (filteredApps.isEmpty()) {
                            Text(
                                text = "No matching launchable apps found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilver
                            )
                        } else {
                            filteredApps.forEach { app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(DeepNavy.copy(alpha = 0.72f))
                                        .border(1.dp, CyanBorderSubtle, RoundedCornerShape(12.dp))
                                        .clickable {
                                            KhizrSmartActionsHelper.launchApp(context, app.packageName)
                                                .onFailure { err ->
                                                    onNotify(err.localizedMessage ?: "Failed to launch ${app.label}")
                                                }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = FrostWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TelemetrySlate,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = "Launch ${app.label}",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onRefreshTelemetry,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Refresh App & Device Status")
                        }
                    }
                }
            }
        }
    }
}
