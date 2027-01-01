package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smart.AutomationExecutionState
import com.example.smart.AutomationStepStatus
import com.example.smart.AutomationTaskRecord
import com.example.smart.PendingContactDisambiguation
import com.example.smart.ResolvedContact
import com.example.ui.KhizrUiState
import com.example.ui.theme.LocalKhizrTheme
import com.example.vision.ScreenUnderstandingUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PendingContactDisambiguationCard(
    pending: PendingContactDisambiguation,
    onSelect: (ResolvedContact) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    KhizrGlassCard(
        highlighted = true,
        accentGold = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("contact_disambiguation_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Contacts,
                        contentDescription = null,
                        tint = theme.secondaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Multiple contacts match \"${pending.query}\"",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                        Text(
                            text = "Tap the contact below or say their full name / number (e.g. \"first\", \"second\")",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_disambiguation_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel contact selection",
                        tint = theme.textMuted
                    )
                }
            }

            pending.candidates.forEachIndexed { idx, candidate ->
                Surface(
                    shape = theme.tileShape,
                    color = theme.surfaceContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, theme.borderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(theme.tileShape)
                        .clickable { onSelect(candidate) }
                        .testTag("contact_candidate_$idx")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${idx + 1}. ${candidate.displayName}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = candidate.phoneNumber,
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.primaryAccent
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = theme.secondaryAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = candidate.phoneTypeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.secondaryAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenSharingHudBanner(
    screenState: ScreenUnderstandingUiState,
    onAnalyzeNow: () -> Unit,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!screenState.isSessionActive && !screenState.isCapturingFrame) return
    val theme = LocalKhizrTheme.current

    KhizrGlassCard(
        highlighted = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("screen_sharing_hud_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    if (screenState.isCapturingFrame) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = theme.primaryAccent,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ScreenShare,
                            contentDescription = "Screen sharing active",
                            tint = theme.successColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (screenState.isCapturingFrame) "Capturing current screen…" else "Live Screen Understanding Active",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.successColor
                        )
                        Text(
                            text = screenState.statusNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAnalyzeNow,
                    enabled = !screenState.isCapturingFrame,
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryAccent,
                        contentColor = theme.onPrimaryAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("screen_analyze_now_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect Screen")
                }
                OutlinedButton(
                    onClick = onStopSharing,
                    shape = theme.buttonShape,
                    border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("screen_stop_sharing_button")
                ) {
                    Icon(Icons.Rounded.StopScreenShare, contentDescription = null, tint = theme.errorColor, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop Sharing", color = theme.errorColor)
                }
            }
        }
    }
}

@Composable
fun ContinuousVoiceHudCard(
    uiState: KhizrUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val isActive = uiState.continuousVoiceMode
    val isPaused = uiState.isAlwaysActivePaused

    KhizrGlassCard(
        highlighted = isActive,
        accentGold = isActive && !isPaused,
        modifier = modifier
            .fillMaxWidth()
            .testTag("continuous_voice_hud_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (isActive && !isPaused) theme.successColor else theme.primaryAccent
                    )
                    Column {
                        Text(
                            text = when {
                                isActive && isPaused -> "Continuous Voice • Paused"
                                isActive -> "Continuous Voice • Hands-Free Active"
                                else -> "Hands-Free Voice Mode"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                        Text(
                            text = if (isActive) {
                                "Automatically resumes listening after KHIZR finishes speaking."
                            } else {
                                "Tap Start to speak multi-turn commands without re-tapping the mic."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isActive) {
                    Button(
                        onClick = onStart,
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primaryAccent,
                            contentColor = theme.onPrimaryAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("continuous_voice_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Continuous")
                    }
                } else {
                    if (isPaused) {
                        Button(
                            onClick = onResume,
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.successColor,
                                contentColor = theme.onPrimaryAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("continuous_voice_resume_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Resume")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onPause,
                            shape = theme.buttonShape,
                            border = BorderStroke(1.dp, theme.secondaryAccent),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("continuous_voice_pause_button")
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pause", color = theme.secondaryAccent)
                        }
                    }
                    Button(
                        onClick = onStop,
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.errorColor,
                            contentColor = theme.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("continuous_voice_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                }
            }

            if (uiState.lastUserUtterance.isNotBlank() || uiState.activeControlTask != null) {
                Surface(
                    shape = theme.tileShape,
                    color = theme.surfaceContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (uiState.lastUserUtterance.isNotBlank()) {
                            Text(
                                text = "Current Command: ${uiState.lastUserUtterance}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!uiState.activeControlTask.isNullOrBlank()) {
                            Text(
                                text = "Live Action: ${uiState.activeControlTask}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.primaryAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (uiState.voiceActionHistory.isNotEmpty()) {
                HorizontalDivider(color = theme.borderSubtle)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = theme.textMuted, modifier = Modifier.size(16.dp))
                    Text(
                        text = "RECENT VOICE ACTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textMuted
                    )
                }
                uiState.voiceActionHistory.take(4).forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.commandText,
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.actionSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = entry.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.status.contains("FAIL", ignoreCase = true) || entry.status.contains("ERROR", ignoreCase = true)) {
                                theme.errorColor
                            } else {
                                theme.successColor
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TaskManagerSection(
    automationState: AutomationExecutionState,
    taskHistory: List<AutomationTaskRecord>,
    onStopTask: () -> Unit,
    onConfirmStep: (Boolean) -> Unit,
    onPauseTask: () -> Unit = {},
    onResumeTask: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hasActive = automationState.isRunning || automationState.steps.isNotEmpty() || automationState.pendingConfirmationStep != null
    if (!hasActive && taskHistory.isEmpty()) return
    val theme = LocalKhizrTheme.current

    KhizrGlassCard(
        highlighted = automationState.isRunning || automationState.pendingConfirmationStep != null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_manager_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Checklist, contentDescription = null, tint = theme.primaryAccent)
                    Text(
                        text = "Task Manager",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.textPrimary
                    )
                }
                if (automationState.isRunning || automationState.pendingConfirmationStep != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (automationState.isRunning && automationState.pendingConfirmationStep == null) {
                            OutlinedButton(
                                onClick = if (automationState.isPaused) onResumeTask else onPauseTask,
                                shape = theme.buttonShape,
                                border = BorderStroke(1.dp, if (automationState.isPaused) theme.successColor else theme.secondaryAccent),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(if (automationState.isPaused) "task_manager_resume_button" else "task_manager_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (automationState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (automationState.isPaused) "Resume Task" else "Pause Task",
                                    tint = if (automationState.isPaused) theme.successColor else theme.secondaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (automationState.isPaused) "Resume" else "Pause",
                                    color = if (automationState.isPaused) theme.successColor else theme.secondaryAccent
                                )
                            }
                        }
                        Button(
                            onClick = onStopTask,
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.errorColor,
                                contentColor = theme.textPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("task_manager_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                }
            }

            if (hasActive) {
                if (automationState.steps.isNotEmpty()) {
                    val doneCount = automationState.steps.count { it.status == AutomationStepStatus.COMPLETED }
                    val progress = (doneCount.toFloat() / automationState.steps.size.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (automationState.isPaused) theme.warningColor else theme.primaryAccent,
                        trackColor = theme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .testTag("task_manager_progress_bar")
                    )
                }
                if (automationState.statusNote.isNotBlank()) {
                    Text(
                        text = automationState.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (automationState.isPaused) theme.warningColor else theme.secondaryAccent
                    )
                }
                automationState.steps.forEach { step ->
                    val statusColor = when (step.status) {
                        AutomationStepStatus.COMPLETED -> theme.successColor
                        AutomationStepStatus.RUNNING -> theme.primaryAccent
                        AutomationStepStatus.PAUSED -> theme.warningColor
                        AutomationStepStatus.WAITING_CONFIRMATION -> theme.secondaryAccent
                        AutomationStepStatus.FAILED, AutomationStepStatus.CANCELLED -> theme.errorColor
                        AutomationStepStatus.SKIPPED, AutomationStepStatus.PENDING -> theme.textMuted
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${step.id}. ${step.description}",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = step.status.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }

                automationState.pendingConfirmationStep?.let { pending ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onConfirmStep(true) },
                            shape = theme.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.successColor,
                                contentColor = theme.onPrimaryAccent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Approve: ${pending.type.name.replace('_', ' ')}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onConfirmStep(false) },
                            shape = theme.buttonShape,
                            border = BorderStroke(1.dp, theme.errorColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", color = theme.errorColor)
                        }
                    }
                }
            }

            if (taskHistory.isNotEmpty()) {
                if (hasActive) {
                    HorizontalDivider(color = theme.borderSubtle)
                }
                Text(
                    text = "RECENT TASK HISTORY (${taskHistory.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.textMuted
                )
                taskHistory.take(5).forEach { record ->
                    val statusUpper = record.statusLabel.uppercase(Locale.ROOT)
                    val statusColor = when {
                        statusUpper.startsWith("COMPLETED WITH ERRORS") -> theme.warningColor
                        statusUpper.startsWith("COMPLETED") -> theme.successColor
                        statusUpper.startsWith("CANCELLED") -> theme.warningColor
                        statusUpper.startsWith("FAILED") -> theme.errorColor
                        else -> theme.primaryAccent
                    }
                    val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(record.timestampMillis))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(theme.tileShape)
                            .background(theme.surfaceContainer.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = record.goal,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${record.statusLabel} • $timeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                            Text(
                                text = "${record.completedSteps}/${record.totalSteps} steps completed" +
                                    (record.errorReason?.let { " • $it" }.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (record.errorReason != null) theme.errorColor else theme.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
