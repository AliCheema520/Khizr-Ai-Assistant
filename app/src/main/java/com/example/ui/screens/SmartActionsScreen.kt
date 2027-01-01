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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smart.InstalledAppInfo
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.LocalKhizrTheme

private enum class MobileControlTab(val label: String) {
    APPS("Apps"),
    CONTROLS("Device"),
    SMART_AUTO("Smart Auto")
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
    onRunAutomationCommand: (String) -> Unit,
    onStopAutomation: () -> Unit,
    onConfirmAutomationStep: (Boolean) -> Unit,
    onDismissActionClarification: () -> Unit = {},
    onPauseAutomation: () -> Unit = {},
    onResumeAutomation: () -> Unit = {},
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val theme = LocalKhizrTheme.current

    var activeTab by rememberSaveable { mutableStateOf(MobileControlTab.APPS) }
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
                subtitle = "Launch apps, adjust device controls & run Intent smart actions",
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
                MobileControlTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = tab },
                        label = {
                            Text(
                                text = if (tab == MobileControlTab.APPS) {
                                    "Apps (${uiState.installedApps.size})"
                                } else {
                                    tab.label
                                },
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = theme.primaryAccent,
                            selectedLabelColor = theme.onPrimaryAccent,
                            containerColor = theme.surfaceContainer.copy(alpha = 0.85f),
                            labelColor = theme.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = theme.borderSubtle,
                            selectedBorderColor = theme.primaryAccent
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
                                color = theme.primaryAccent,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = uiState.activeControlTask,
                                style = MaterialTheme.typography.bodyMedium,
                                color = theme.textPrimary
                            )
                        }
                    }
                }

                AutomationLiveBannerCard(
                    uiState = uiState,
                    onStopAutomation = onStopAutomation,
                    onConfirmStep = onConfirmAutomationStep,
                    onDismissClarification = onDismissActionClarification,
                    onPauseAutomation = onPauseAutomation,
                    onResumeAutomation = onResumeAutomation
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
                                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = theme.successColor)
                                    Text(
                                        text = "Mobile App Manager (${uiState.installedApps.size})",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = theme.textPrimary
                                    )
                                }
                                Text(
                                    text = "Voice or chat examples: \"KHIZR, YouTube kholo\", \"WhatsApp open karo\", \"KHIZR, YouTube kholo aur Naat search karo\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textMuted
                                )

                                OutlinedTextField(
                                    value = appFilter,
                                    onValueChange = { appFilter = it },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = theme.primaryAccent) },
                                    placeholder = { Text("Search installed apps by name or package…") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = theme.primaryAccent,
                                        unfocusedBorderColor = theme.borderSubtle,
                                        focusedTextColor = theme.textPrimary,
                                        unfocusedTextColor = theme.textPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("smart_apps_search_input")
                                )

                                Text(
                                    text = "Showing ${visibleApps.size} of ${allFilteredApps.size} matching apps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.textSecondary
                                )

                                if (visibleApps.isEmpty()) {
                                    Text(
                                        text = "No matching launchable apps found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
                                    )
                                } else {
                                    visibleApps.forEach { app ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(theme.tileShape)
                                                .background(theme.surfaceContainer.copy(alpha = 0.72f))
                                                .border(1.dp, theme.borderSubtle, theme.tileShape)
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
                                                        .clip(theme.tileShape)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(theme.tileShape)
                                                        .background(theme.surfaceElevated),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Apps,
                                                        contentDescription = null,
                                                        tint = theme.primaryAccent,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = app.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = theme.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = app.packageName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = theme.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "Launch ${app.label}",
                                                tint = theme.primaryAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (appFilter.isBlank() && allFilteredApps.size > 18) {
                                    OutlinedButton(
                                        onClick = { showAllApps = !showAllApps },
                                        shape = theme.buttonShape,
                                        border = BorderStroke(1.dp, theme.borderSubtle),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (showAllApps) "Show Fewer Apps" else "Show All ${allFilteredApps.size} Apps",
                                            color = theme.primaryAccent
                                        )
                                    }
                                }

                                Button(
                                    onClick = onRefreshTelemetry,
                                    shape = theme.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = theme.onPrimaryAccent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Refresh App & Device Status")
                                }
                            }
                        }
                    }

                    MobileControlTab.CONTROLS -> {
                        DeviceControlSection(
                            uiState = uiState,
                            onRefreshTelemetry = onRefreshTelemetry,
                            onMediaVolumeChange = onMediaVolumeChange,
                            onRingVolumeChange = onRingVolumeChange,
                            onBrightnessChange = onBrightnessChange,
                            onToggleTorch = onToggleTorch,
                            onToggleDnd = onToggleDnd,
                            onOpenAppSettings = onOpenAppSettings,
                            onNotify = onNotify
                        )
                    }

                    MobileControlTab.SMART_AUTO -> {
                        IntentAutomationSection(
                            uiState = uiState,
                            onRunCommand = onRunAutomationCommand
                        )
                    }
                }
            }
        }
    }
}
