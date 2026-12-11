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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.KhizrDestination
import com.example.smart.KhizrSmartActionsHelper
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
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TelemetrySlate

private enum class SmartFeatureDialog {
    WEATHER, CALENDAR, WEB_SEARCH, LOCATION_MAPS, ALARM_TIMER, SPOTIFY_MUSIC, EMAIL_SMS_DRAFT
}

@Composable
fun SmartFeaturesScreen(
    uiState: KhizrUiState,
    onRefreshTelemetry: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onNavigate: (KhizrDestination) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var activeDialog by remember { mutableStateOf<SmartFeatureDialog?>(null) }
    var dialogInput by remember { mutableStateOf("") }
    var draftIsEmail by remember { mutableStateOf(true) }
    var draftIsAlarm by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onRefreshTelemetry()
    }

    if (activeDialog != null) {
        val current = activeDialog!!
        AlertDialog(
            onDismissRequest = { activeDialog = null },
            containerColor = DeepNavy,
            titleContentColor = SilverChrome,
            textContentColor = BrushedSilver,
            title = {
                Text(
                    when (current) {
                        SmartFeatureDialog.WEATHER -> "Weather Updates (API Disclosure)"
                        SmartFeatureDialog.CALENDAR -> "Calendar & Reminders"
                        SmartFeatureDialog.WEB_SEARCH -> "Web Search"
                        SmartFeatureDialog.LOCATION_MAPS -> "Location & Maps"
                        SmartFeatureDialog.ALARM_TIMER -> "Alarms & Countdown Timers"
                        SmartFeatureDialog.SPOTIFY_MUSIC -> "Spotify & Music Search"
                        SmartFeatureDialog.EMAIL_SMS_DRAFT -> "Email & SMS Drafts"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (current) {
                        SmartFeatureDialog.WEATHER -> {
                            Text(
                                text = "Live in-app weather cards require an external weather provider API key (for example, OpenWeatherMap configured via Secrets / BuildConfig). KHIZR never fabricates weather readings.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "You can run a real live weather web search in your browser right now:",
                                style = MaterialTheme.typography.bodySmall,
                                color = IceCyan
                            )
                        }
                        SmartFeatureDialog.CALENDAR -> {
                            Text(
                                text = "Opens your device Calendar app via Android's CalendarContract insert intent (no Calendar storage permission required).",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        SmartFeatureDialog.WEB_SEARCH -> {
                            Text(
                                text = "Launches a live Android web search in your default search app or browser.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        SmartFeatureDialog.LOCATION_MAPS -> {
                            Text(
                                text = "Current location status: ${uiState.deviceTelemetry.locationLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.deviceTelemetry.hasCoarseLocation) PulseEmerald else BrightGold
                            )
                            Text(
                                text = "Coarse location is optional — you can search any place manually in Maps without granting location access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TelemetrySlate
                            )
                            if (!uiState.deviceTelemetry.hasCoarseLocation) {
                                TextButton(onClick = onRequestLocationPermission) {
                                    Text("Grant Optional Coarse Location", color = ElectricCyan)
                                }
                            }
                        }
                        SmartFeatureDialog.ALARM_TIMER -> {
                            Text(
                                text = "Sets an alarm or countdown timer via Android's Clock intent (SET_ALARM normal permission).",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { draftIsAlarm = true; dialogInput = "06:30" }) {
                                    Text("Alarm 6:30 AM", color = if (draftIsAlarm) BrightGold else BrushedSilver)
                                }
                                TextButton(onClick = { draftIsAlarm = false; dialogInput = "5" }) {
                                    Text("5 Min Timer", color = if (!draftIsAlarm) ElectricCyan else BrushedSilver)
                                }
                            }
                        }
                        SmartFeatureDialog.SPOTIFY_MUSIC -> {
                            Text(
                                text = "Opens Spotify or your default music player to search tracks, artists, or playlists cleanly via Intent.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        SmartFeatureDialog.EMAIL_SMS_DRAFT -> {
                            Text(
                                text = "Opens your Email or SMS app with a pre-filled draft (zero SMS or Contacts permissions needed; you press Send manually).",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { draftIsEmail = true }) {
                                    Text("Email (mailto:)", color = if (draftIsEmail) ElectricCyan else BrushedSilver)
                                }
                                TextButton(onClick = { draftIsEmail = false }) {
                                    Text("SMS (smsto:)", color = if (!draftIsEmail) BrightGold else BrushedSilver)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = dialogInput,
                        onValueChange = { dialogInput = it },
                        placeholder = {
                            Text(
                                when (current) {
                                    SmartFeatureDialog.WEATHER -> "City (e.g., Lahore weather today)"
                                    SmartFeatureDialog.CALENDAR -> "Event title (e.g., Project Review)"
                                    SmartFeatureDialog.WEB_SEARCH -> "Search query…"
                                    SmartFeatureDialog.LOCATION_MAPS -> "Place or address (e.g., Faisal Mosque)"
                                    SmartFeatureDialog.ALARM_TIMER -> if (draftIsAlarm) "Time HH:MM (e.g., 06:30)" else "Minutes (e.g., 10)"
                                    SmartFeatureDialog.SPOTIFY_MUSIC -> "Song, artist, or playlist…"
                                    SmartFeatureDialog.EMAIL_SMS_DRAFT -> if (draftIsEmail) "Email message body…" else "SMS message body…"
                                }
                            )
                        },
                        singleLine = current != SmartFeatureDialog.EMAIL_SMS_DRAFT,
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
                        val query = dialogInput.trim()
                        val res = when (current) {
                            SmartFeatureDialog.WEATHER -> KhizrSmartActionsHelper.openWebSearch(
                                context,
                                if (query.isBlank()) "current local weather" else "$query weather"
                            )
                            SmartFeatureDialog.CALENDAR -> KhizrSmartActionsHelper.openCalendarReminder(
                                context,
                                query.ifBlank { "KHIZR Reminder" }
                            )
                            SmartFeatureDialog.WEB_SEARCH -> KhizrSmartActionsHelper.openWebSearch(
                                context,
                                query.ifBlank { "KHIZR AI" }
                            )
                            SmartFeatureDialog.LOCATION_MAPS -> KhizrSmartActionsHelper.openMapsLocation(
                                context,
                                query.ifBlank { "nearest landmarks" }
                            )
                            SmartFeatureDialog.ALARM_TIMER -> {
                                if (draftIsAlarm) {
                                    val parts = query.split(":").mapNotNull { it.trim().toIntOrNull() }
                                    val h = (parts.getOrNull(0) ?: 7).coerceIn(0, 23)
                                    val m = (parts.getOrNull(1) ?: 0).coerceIn(0, 59)
                                    KhizrSmartActionsHelper.setAlarm(context, h, m)
                                } else {
                                    val mins = query.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 720) ?: 5
                                    KhizrSmartActionsHelper.setTimer(context, mins * 60)
                                }
                            }
                            SmartFeatureDialog.SPOTIFY_MUSIC -> KhizrSmartActionsHelper.openMusicSearch(
                                context,
                                query.ifBlank { "Coke Studio" }
                            )
                            SmartFeatureDialog.EMAIL_SMS_DRAFT -> {
                                if (draftIsEmail) {
                                    KhizrSmartActionsHelper.openEmailDraft(
                                        context = context,
                                        subject = "From KHIZR",
                                        body = query.ifBlank { "Assalam-o-Alaikum," }
                                    )
                                } else {
                                    KhizrSmartActionsHelper.openSmsDraft(
                                        context = context,
                                        message = query.ifBlank { "Assalam-o-Alaikum!" }
                                    )
                                }
                            }
                        }
                        res.onFailure { err -> onNotify(err.localizedMessage ?: "Unable to launch Android intent.") }
                        activeDialog = null
                        dialogInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
                ) {
                    Text(
                        when (current) {
                            SmartFeatureDialog.CALENDAR -> "Create Event"
                            SmartFeatureDialog.ALARM_TIMER -> if (draftIsAlarm) "Set Alarm" else "Start Timer"
                            SmartFeatureDialog.EMAIL_SMS_DRAFT -> "Open Draft"
                            else -> "Launch"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDialog = null }) {
                    Text(stringResource(R.string.action_cancel), color = BrushedSilver)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KhizrTopBar(
                title = "Smart Features",
                subtitle = "Permission-safe Android integrations & disclosures",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmartFeatureRowCard(
                    title = "App, Game & Website Builder",
                    subtitle = "Generate interactive websites, playable HTML5 games & Kotlin Compose UI",
                    icon = Icons.Rounded.Code,
                    iconTint = BrightGold,
                    trailingCheck = uiState.builderState.generatedCode.isNotBlank(),
                    onClick = { onNavigate(KhizrDestination.BUILDER_STUDIO) },
                    testTag = "smart_feature_builder_studio"
                )
                SmartFeatureRowCard(
                    title = "Video, Photo & Document Analyzer",
                    subtitle = "Pick videos (<18 MB), photos, PDFs, TXT or CSV with zero storage permissions",
                    icon = Icons.Rounded.MovieCreation,
                    iconTint = IceCyan,
                    onClick = { onNavigate(KhizrDestination.AI_TOOLS) },
                    testTag = "smart_feature_media_doc_analyzer"
                )
                SmartFeatureRowCard(
                    title = "Notes & To-Do List",
                    subtitle = "${uiState.notes.size} saved items in Room DB • Also works via voice & Share-to-KHIZR",
                    icon = Icons.Rounded.EditNote,
                    iconTint = ElectricCyan,
                    trailingCheck = uiState.notes.isNotEmpty(),
                    onClick = { onNavigate(KhizrDestination.NOTES) },
                    testTag = "smart_feature_notes_todo"
                )
                SmartFeatureRowCard(
                    title = "Alarms & Countdown Timers",
                    subtitle = "Set Clock alarms & timers cleanly via Android AlarmClock intent",
                    icon = Icons.Rounded.Alarm,
                    iconTint = BrightGold,
                    onClick = {
                        draftIsAlarm = true
                        dialogInput = "06:30"
                        activeDialog = SmartFeatureDialog.ALARM_TIMER
                    },
                    testTag = "smart_feature_alarm_timer"
                )
                SmartFeatureRowCard(
                    title = "Spotify & Music Search",
                    subtitle = "Launch Spotify or media search directly via Intent",
                    icon = Icons.Rounded.MusicNote,
                    iconTint = PulseEmerald,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.SPOTIFY_MUSIC
                    },
                    testTag = "smart_feature_spotify_music"
                )
                SmartFeatureRowCard(
                    title = "Email & SMS Drafts",
                    subtitle = "Compose pre-filled mailto: & smsto: drafts safely without SMS permissions",
                    icon = Icons.Rounded.Email,
                    iconTint = IceCyan,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.EMAIL_SMS_DRAFT
                    },
                    testTag = "smart_feature_email_sms_draft"
                )
                SmartFeatureRowCard(
                    title = "Open Apps",
                    subtitle = "(With Permission • ${uiState.installedApps.size} launchable apps discovered)",
                    icon = Icons.Rounded.Apps,
                    iconTint = PulseEmerald,
                    trailingCheck = uiState.installedApps.isNotEmpty(),
                    onClick = { onNavigate(KhizrDestination.SMART_ACTIONS) },
                    testTag = "smart_feature_open_apps"
                )
                SmartFeatureRowCard(
                    title = "Weather Updates",
                    subtitle = "External API disclosure • Browser search supported",
                    icon = Icons.Rounded.WbSunny,
                    iconTint = BrightGold,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.WEATHER
                    },
                    testTag = "smart_feature_weather"
                )
                SmartFeatureRowCard(
                    title = "Calendar & Reminders",
                    subtitle = "Android Calendar intent (no storage permission needed)",
                    icon = Icons.Rounded.CalendarMonth,
                    iconTint = ElectricCyan,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.CALENDAR
                    },
                    testTag = "smart_feature_calendar"
                )
                SmartFeatureRowCard(
                    title = "Web Search",
                    subtitle = "Real-time search via Android browser / Search intent",
                    icon = Icons.Rounded.Search,
                    iconTint = IceCyan,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.WEB_SEARCH
                    },
                    testTag = "smart_feature_web_search"
                )
                SmartFeatureRowCard(
                    title = "Device Control & Telemetry",
                    subtitle = buildString {
                        val tel = uiState.deviceTelemetry
                        if (tel.batteryPercent >= 0) append("Battery ${tel.batteryPercent}% • ")
                        if (tel.totalStorageGb > 0.0) {
                            append(String.format(java.util.Locale.US, "%.1f GB free • ", tel.freeStorageGb))
                        }
                        append("Volume, Brightness, Torch, DND & Panels")
                    },
                    icon = Icons.Rounded.Settings,
                    iconTint = SilverChrome,
                    onClick = { onNavigate(KhizrDestination.SMART_ACTIONS) },
                    testTag = "smart_feature_device_control"
                )
                SmartFeatureRowCard(
                    title = "Location & Maps",
                    subtitle = uiState.deviceTelemetry.locationLabel,
                    icon = Icons.Rounded.LocationOn,
                    iconTint = AlertCoral,
                    onClick = {
                        dialogInput = ""
                        activeDialog = SmartFeatureDialog.LOCATION_MAPS
                    },
                    testTag = "smart_feature_location_maps"
                )
            }
        }
    }
}

@Composable
private fun SmartFeatureRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    trailingCheck: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    KhizrGlassCard(
        cornerRadius = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.16f))
                    .border(1.dp, iconTint.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(22.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = FrostWhite
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TelemetrySlate
                )
            }

            if (trailingCheck) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Ready",
                    tint = PulseEmerald,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = BrushedSilver
                )
            }
        }
    }
}
