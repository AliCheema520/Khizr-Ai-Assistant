package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.smart.InstalledAppInfo
import com.example.smart.KhizrNotificationItem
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
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate

private enum class MobileControlTab(val label: String) {
    APPS("Apps"),
    CONTROLS("Device"),
    SCREEN_AUTO("Screen & Auto"),
    ALERTS("Notifications")
}

@Composable
fun SmartActionsScreen(
    uiState: KhizrUiState,
    onRefreshTelemetry: () -> Unit,
    onMediaVolumeChange: (Int) -> Unit,
    onRingVolumeChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onToggleTorch: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenAppSettings: () -> Unit,
    onTogglePauseAccessibility: (Boolean) -> Unit,
    onStopAccessibilityImmediately: () -> Unit,
    onToggleAllowedNotificationPackage: (String, Boolean) -> Unit,
    onSummarizeNotifications: () -> Unit,
    onRequestNotificationReplyConfirmation: (KhizrNotificationItem, String) -> Unit,
    onRunAutomationCommand: (String) -> Unit,
    onStopAutomation: () -> Unit,
    onConfirmAutomationStep: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val personalAccessEnabled = BuildConfig.ENABLE_PERSONAL_DEVICE_ACCESS
    val availableTabs = remember(personalAccessEnabled) {
        if (personalAccessEnabled) {
            MobileControlTab.entries.toList()
        } else {
            listOf(MobileControlTab.APPS, MobileControlTab.CONTROLS)
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(MobileControlTab.APPS) }
    if (activeTab !in availableTabs) {
        activeTab = MobileControlTab.APPS
    }
    var appFilter by rememberSaveable { mutableStateOf("") }
    var showAllApps by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshTelemetry()
    }

    val allFilteredApps = remember(uiState.installedApps, appFilter) {
        val q = appFilter.trim()
        if (q.isEmpty()) uiState.installedApps
        else uiState.installedApps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
    }
    val visibleApps = remember(allFilteredApps, showAllApps, appFilter) {
        if (showAllApps || appFilter.isNotBlank()) allFilteredApps else allFilteredApps.take(18)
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
                title = "Mobile Control",
                subtitle = if (personalAccessEnabled) {
                    "Apps, device settings, optional screen helper & notifications"
                } else {
                    "Launch installed apps & manage supported device controls"
                },
                onBack = onBack
            )

            // Tab Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableTabs.forEach { tab ->
                    val selected = activeTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = tab },
                        label = {
                            Text(
                                text = when (tab) {
                                    MobileControlTab.APPS -> "Apps (${uiState.installedApps.size})"
                                    MobileControlTab.ALERTS -> "Alerts (${uiState.notifications.size})"
                                    else -> tab.label
                                },
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = ObsidianVoid,
                            containerColor = DeepNavy.copy(alpha = 0.85f),
                            labelColor = BrushedSilver
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CyanBorderSubtle,
                            selectedBorderColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("mobile_control_tab_${tab.name}")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!uiState.activeControlTask.isNullOrBlank()) {
                    KhizrGlassCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ElectricCyan,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = uiState.activeControlTask,
                                style = MaterialTheme.typography.bodyMedium,
                                color = FrostWhite
                            )
                        }
                    }
                }

                AutomationLiveBannerCard(
                    uiState = uiState,
                    onStopAutomation = onStopAutomation,
                    onConfirmStep = onConfirmAutomationStep
                )

                when (activeTab) {
                    MobileControlTab.APPS -> {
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
                                        text = "Mobile App Manager (${uiState.installedApps.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = FrostWhite
                                    )
                                }
                                Text(
                                    text = if (personalAccessEnabled) {
                                        "Voice or chat examples: \"KHIZR, YouTube kholo\", \"WhatsApp open karo\", \"KHIZR, YouTube kholo aur Naat search karo\"."
                                    } else {
                                        "Voice or chat examples: \"KHIZR, YouTube kholo\", \"WhatsApp open karo\", \"Settings kholo\", \"Flashlight on karo\"."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TelemetrySlate
                                )

                                OutlinedTextField(
                                    value = appFilter,
                                    onValueChange = { appFilter = it },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ElectricCyan) },
                                    placeholder = { Text("Search installed apps by name or package…") },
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

                                Text(
                                    text = "Showing ${visibleApps.size} of ${allFilteredApps.size} matching apps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrushedSilver
                                )

                                if (visibleApps.isEmpty()) {
                                    Text(
                                        text = "No matching launchable apps found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrushedSilver
                                    )
                                } else {
                                    visibleApps.forEach { app ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(DeepNavy.copy(alpha = 0.72f))
                                                .border(1.dp, CyanBorderSubtle, RoundedCornerShape(12.dp))
                                                .clickable { onLaunchApp(app) }
                                                .testTag("installed_app_row_${app.packageName}")
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (app.icon != null) {
                                                Image(
                                                    bitmap = app.icon,
                                                    contentDescription = "${app.label} icon",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(TacticalNavy),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Apps,
                                                        contentDescription = null,
                                                        tint = ElectricCyan,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }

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

                                if (appFilter.isBlank() && allFilteredApps.size > 18) {
                                    OutlinedButton(
                                        onClick = { showAllApps = !showAllApps },
                                        border = BorderStroke(1.dp, CyanBorderSubtle),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (showAllApps) "Show Fewer Apps" else "Show All ${allFilteredApps.size} Apps",
                                            color = IceCyan
                                        )
                                    }
                                }

                                Button(
                                    onClick = onRefreshTelemetry,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Refresh App & Service Status")
                                }
                            }
                        }
                    }

                    MobileControlTab.CONTROLS -> {
                        DeviceControlSection(
                            uiState = uiState,
                            onMediaVolumeChange = onMediaVolumeChange,
                            onRingVolumeChange = onRingVolumeChange,
                            onBrightnessChange = onBrightnessChange,
                            onToggleTorch = onToggleTorch,
                            onToggleDnd = onToggleDnd,
                            onOpenAppSettings = onOpenAppSettings,
                            onNotify = onNotify
                        )
                    }

                    MobileControlTab.SCREEN_AUTO -> {
                        if (personalAccessEnabled) {
                            AccessibilityAutomationSection(
                                uiState = uiState,
                                onOpenAccessibilitySettings = {
                                    KhizrSmartActionsHelper.openAccessibilitySettings(context)
                                        .onFailure { onNotify(it.localizedMessage ?: "Unable to open Accessibility Settings.") }
                                },
                                onTogglePauseAccessibility = onTogglePauseAccessibility,
                                onStopAccessibilityImmediately = onStopAccessibilityImmediately,
                                onRunCommand = onRunAutomationCommand
                            )
                        }
                    }

                    MobileControlTab.ALERTS -> {
                        if (personalAccessEnabled) {
                            NotificationsManagerSection(
                                uiState = uiState,
                                onOpenNotificationSettings = {
                                    KhizrSmartActionsHelper.openNotificationListenerSettings(context)
                                        .onFailure { onNotify(it.localizedMessage ?: "Unable to open Notification Settings.") }
                                },
                                onToggleAllowedPackage = onToggleAllowedNotificationPackage,
                                onSummarizeNotifications = onSummarizeNotifications,
                                onRequestReplyConfirmation = onRequestNotificationReplyConfirmation
                            )
                        }
                    }
                }
            }
        }
    }
}
