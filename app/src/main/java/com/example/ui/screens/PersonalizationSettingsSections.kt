package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.personalization.KhizrPersonalizationHelper
import com.example.smart.KhizrSmartActionsHelper
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.theme.LocalKhizrTheme
import java.util.Calendar
import java.util.Locale

@Composable
fun AssistantBehaviourCard(
    uiState: KhizrUiState,
    onToggleContinuousVoice: (Boolean) -> Unit,
    onToggleAlwaysActiveGreeting: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onAdjustQuietStartHour: (Int) -> Unit,
    onAdjustQuietEndHour: (Int) -> Unit
) {
    val theme = LocalKhizrTheme.current
    val prefs = uiState.preferences
    val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val quietNow = KhizrPersonalizationHelper.isWithinQuietHours(
        currentHour = currentHour,
        enabled = prefs.quietHoursEnabled,
        startHour = prefs.quietHoursStartHour,
        endHour = prefs.quietHoursEndHour
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Tune, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(18.dp))
        Text(
            text = "Assistant Behaviour & Quiet Hours",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary
        )
    }

    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(theme.cardPad),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BehaviourToggleRow(
                title = "Continuous Hands-Free Mode",
                subtitle = "Keep listening for follow-up turns after KHIZR finishes speaking",
                checked = uiState.continuousVoiceMode,
                onCheckedChange = onToggleContinuousVoice,
                testTag = "settings_continuous_voice_switch"
            )
            HorizontalDivider(color = theme.borderSubtle)
            BehaviourToggleRow(
                title = "Wake Activation Greeting",
                subtitle = "Speak a brief greeting when hands-free wake listening starts",
                checked = prefs.alwaysActiveGreetingEnabled,
                onCheckedChange = onToggleAlwaysActiveGreeting,
                testTag = "settings_wake_greeting_switch"
            )
            HorizontalDivider(color = theme.borderSubtle)
            BehaviourToggleRow(
                title = "Quiet Hours",
                subtitle = if (quietNow) {
                    "Active now (${KhizrPersonalizationHelper.formatHour24(prefs.quietHoursStartHour)} – ${KhizrPersonalizationHelper.formatHour24(prefs.quietHoursEndHour)})"
                } else {
                    "Pause proactive greetings and check-in reminders during rest hours"
                },
                checked = prefs.quietHoursEnabled,
                onCheckedChange = onToggleQuietHours,
                testTag = "settings_quiet_hours_switch"
            )

            if (prefs.quietHoursEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HourStepperBox(
                        label = "Start",
                        valueText = KhizrPersonalizationHelper.formatHour24(prefs.quietHoursStartHour),
                        onDecrement = { onAdjustQuietStartHour(-1) },
                        onIncrement = { onAdjustQuietStartHour(1) },
                        tagPrefix = "quiet_start",
                        modifier = Modifier.weight(1f)
                    )
                    HourStepperBox(
                        label = "End",
                        valueText = KhizrPersonalizationHelper.formatHour24(prefs.quietHoursEndHour),
                        onDecrement = { onAdjustQuietEndHour(-1) },
                        onIncrement = { onAdjustQuietEndHour(1) },
                        tagPrefix = "quiet_end",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun OptInRemindersCard(
    uiState: KhizrUiState,
    onToggleOptInReminders: (Boolean) -> Unit,
    onAdjustReminderHour: (Int) -> Unit,
    onAdjustReminderMinute: (Int) -> Unit,
    onSaveReminderLabel: (String) -> Unit,
    onDismissTodayReminder: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    val context = LocalContext.current
    val prefs = uiState.preferences

    var draftLabel by remember(prefs.reminderLabel) { mutableStateOf(prefs.reminderLabel) }
    var notificationGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted
    }

    val now = remember { Calendar.getInstance() }
    val currentHour = now.get(Calendar.HOUR_OF_DAY)
    val currentMinute = now.get(Calendar.MINUTE)
    val todayKey = remember {
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
    }
    val quietNow = KhizrPersonalizationHelper.isWithinQuietHours(
        currentHour = currentHour,
        enabled = prefs.quietHoursEnabled,
        startHour = prefs.quietHoursStartHour,
        endHour = prefs.quietHoursEndHour
    )
    val reminderDue = KhizrPersonalizationHelper.shouldSurfaceCheckInReminder(
        enabled = prefs.optInRemindersEnabled,
        reminderHour = prefs.reminderHour,
        reminderMinute = prefs.reminderMinute,
        currentHour = currentHour,
        currentMinute = currentMinute,
        lastShownDate = prefs.lastReminderDate,
        todayDate = todayKey,
        quietHoursActive = quietNow
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (prefs.optInRemindersEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
            contentDescription = null,
            tint = theme.secondaryAccent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Opt-In Reminders",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary
        )
    }

    KhizrGlassCard(
        highlighted = reminderDue,
        accentGold = reminderDue,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(theme.cardPad),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BehaviourToggleRow(
                title = "Daily Check-In Reminder",
                subtitle = "Strictly opt-in (off by default). Respects Quiet Hours and shows inside KHIZR or via your Calendar app.",
                checked = prefs.optInRemindersEnabled,
                onCheckedChange = onToggleOptInReminders,
                testTag = "settings_opt_in_reminders_switch"
            )

            if (reminderDue) {
                Surface(
                    shape = theme.tileShape,
                    color = theme.secondaryAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, theme.secondaryAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_reminder_due_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reminder Due: ${prefs.reminderLabel}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Scheduled for ${KhizrPersonalizationHelper.formatTime24(prefs.reminderHour, prefs.reminderMinute)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textSecondary
                            )
                        }
                        TextButton(
                            onClick = onDismissTodayReminder,
                            modifier = Modifier.testTag("settings_dismiss_reminder_button")
                        ) {
                            Text("Dismiss", color = theme.secondaryAccent)
                        }
                    }
                }
            }

            if (prefs.optInRemindersEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HourStepperBox(
                        label = "Hour",
                        valueText = String.format(Locale.US, "%02d", prefs.reminderHour),
                        onDecrement = { onAdjustReminderHour(-1) },
                        onIncrement = { onAdjustReminderHour(1) },
                        tagPrefix = "reminder_hour",
                        modifier = Modifier.weight(1f)
                    )
                    HourStepperBox(
                        label = "Minute",
                        valueText = String.format(Locale.US, "%02d", prefs.reminderMinute),
                        onDecrement = { onAdjustReminderMinute(-15) },
                        onIncrement = { onAdjustReminderMinute(15) },
                        tagPrefix = "reminder_minute",
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it.take(60) },
                    label = { Text("Reminder Label") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = theme.secondaryAccent,
                        unfocusedBorderColor = theme.borderSubtle,
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_reminder_label_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSaveReminderLabel(draftLabel) },
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.secondaryAccent,
                            contentColor = theme.onSecondaryAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_save_reminder_label_button")
                    ) {
                        Text("Save Label", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val scheduled = KhizrPersonalizationHelper.formatTime24(
                                prefs.reminderHour,
                                prefs.reminderMinute
                            )
                            KhizrSmartActionsHelper.openCalendarReminder(
                                context = context,
                                title = prefs.reminderLabel,
                                description = "KHIZR daily opt-in check-in reminder scheduled for $scheduled."
                            )
                        },
                        shape = theme.buttonShape,
                        border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_add_calendar_reminder_button")
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Calendar", color = theme.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationGranted) {
                    OutlinedButton(
                        onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_request_notifications_button")
                    ) {
                        Text("Allow Notifications (Optional)", color = theme.secondaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionsShortcutCard(
    uiState: KhizrUiState,
    onOpenPermissions: () -> Unit
) {
    val theme = LocalKhizrTheme.current
    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(theme.cardPad),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = theme.primaryAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = "Permission Management",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
            }
            Text(
                text = "Review or revoke Microphone, Contacts, Notification Reader, Location, Screen AI, and Overlay access anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PermissionStatusChip("Mic", uiState.hasMicPermission)
                PermissionStatusChip("Contacts", uiState.hasContactsPermission)
                PermissionStatusChip("Alerts", uiState.isNotificationReaderEnabled)
            }
            OutlinedButton(
                onClick = onOpenPermissions,
                shape = theme.buttonShape,
                border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_open_permissions_button")
            ) {
                Text("Open Privacy & Permissions Center", color = theme.primaryAccent)
            }
        }
    }
}

@Composable
private fun BehaviourToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val theme = LocalKhizrTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = theme.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = theme.textMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = theme.onPrimaryAccent,
                checkedTrackColor = theme.primaryAccent,
                uncheckedThumbColor = theme.textMuted,
                uncheckedTrackColor = theme.surfaceContainer
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun HourStepperBox(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    Column(
        modifier = modifier
            .clip(theme.tileShape)
            .background(theme.surfaceContainer.copy(alpha = 0.65f))
            .border(1.dp, theme.borderSubtle, theme.tileShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("${tagPrefix}_minus")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = theme.primaryAccent)
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("${tagPrefix}_plus")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = theme.primaryAccent)
            }
        }
    }
}

@Composable
private fun PermissionStatusChip(label: String, granted: Boolean) {
    val theme = LocalKhizrTheme.current
    val tint = if (granted) theme.successColor else theme.textMuted
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
    ) {
        Text(
            text = "$label: ${if (granted) "ON" else "OFF"}",
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
