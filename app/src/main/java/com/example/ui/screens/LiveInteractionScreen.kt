package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.live.KhizrIndicatorState
import com.example.live.KhizrPresenceSnapshot
import com.example.live.LiveCursorState
import com.example.live.LiveFrameQuality
import com.example.live.LiveInputMode
import com.example.live.LiveInteractionUiState
import com.example.live.LiveSessionPhase
import com.example.live.LiveTaskTimelineStep
import com.example.live.VisualAnnotation
import com.example.live.VisualAnnotationType
import com.example.ui.components.KhizrAnimatedLogoEmblem
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveInteractionScreen(
    liveState: LiveInteractionUiState,
    previewBitmap: Bitmap?,
    onStartLiveSession: () -> Unit,
    onStopAllNow: () -> Unit,
    onPauseSession: () -> Unit,
    onResumeSession: () -> Unit,
    onTakeManualControl: () -> Unit,
    onToggleOverlayVisible: (Boolean) -> Unit,
    onSelectInputMode: (LiveInputMode) -> Unit,
    onSelectQuality: (LiveFrameQuality) -> Unit,
    onSubmitInstruction: (String) -> Unit,
    onTriggerMicCapture: () -> Unit,
    onResolveConfirmation: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    presenceSnapshot: KhizrPresenceSnapshot = KhizrPresenceSnapshot(),
    onToggleMute: () -> Unit = {},
    onRetryLast: () -> Unit = {}
) {
    val theme = LocalKhizrTheme.current
    var commandText by remember { mutableStateOf("") }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showOverlayDisclosure by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            containerColor = theme.surfacePrimary,
            titleContentColor = theme.primaryAccent,
            textContentColor = theme.textSecondary,
            title = { Text("Enable KHIZR Screen Assistant?") },
            text = {
                Text(
                    "KHIZR uses Android Accessibility ONLY while you run an active Live Interaction session to read visible interface controls and perform user-approved taps, typing, scrolling, or back navigation.\n\n" +
                        "• Password, PIN, OTP, authenticator, banking, and permission screens are automatically blocked.\n" +
                        "• Screen contents are never saved to disk or monitored in the background.\n" +
                        "• You can pause, take manual control, or disable this anytime in Android Settings."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        onOpenAccessibilitySettings()
                    },
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryAccent,
                        contentColor = theme.onPrimaryAccent
                    ),
                    modifier = Modifier.testTag("live_accessibility_disclosure_confirm")
                ) {
                    Text("Continue to Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
            }
        )
    }

    if (showOverlayDisclosure) {
        AlertDialog(
            onDismissRequest = { showOverlayDisclosure = false },
            containerColor = theme.surfacePrimary,
            titleContentColor = theme.secondaryAccent,
            textContentColor = theme.textSecondary,
            title = { Text("Allow Floating KHIZR Presence?") },
            text = {
                Text(
                    "Display Over Other Apps lets KHIZR show its floating crowned K control bubble and non-blocking visual pointers while an authorized session is active.\n\n" +
                        "• Annotation pointers never block or intercept your touches.\n" +
                        "• The floating bubble automatically hides over password, banking, authenticator, and permission screens.\n" +
                        "• Optional: without it, KHIZR continues using the in-app presence emblem."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverlayDisclosure = false
                        onOpenOverlaySettings()
                    },
                    shape = theme.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.secondaryAccent,
                        contentColor = theme.onSecondaryAccent
                    ),
                    modifier = Modifier.testTag("live_overlay_disclosure_confirm")
                ) {
                    Text("Continue to Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayDisclosure = false }) {
                    Text("Cancel", color = theme.textSecondary)
                }
            }
        )
    }

    val phaseBadgeColor = when (liveState.phase) {
        LiveSessionPhase.STREAMING_ACTIVE -> theme.successColor
        LiveSessionPhase.THINKING, LiveSessionPhase.EXECUTING_ACTION -> theme.primaryAccent
        LiveSessionPhase.PAUSED, LiveSessionPhase.MANUAL_CONTROL, LiveSessionPhase.AWAITING_CONFIRMATION -> theme.warningColor
        LiveSessionPhase.ERROR -> theme.errorColor
        LiveSessionPhase.REQUESTING_PERMISSION -> theme.secondaryAccent
        LiveSessionPhase.IDLE -> theme.textMuted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("live_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = theme.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.nav_live_interaction),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Supervised Screen + Voice Agent",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textSecondary
                    )
                }
                Surface(
                    color = phaseBadgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, phaseBadgeColor.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("live_phase_badge")
                ) {
                    Text(
                        text = presenceSnapshot.indicatorState.shortLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = phaseBadgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Live 8-state KHIZR crowned K presence strip
            Surface(
                color = theme.surfacePrimary,
                border = BorderStroke(1.dp, phaseBadgeColor.copy(alpha = 0.5f)),
                shape = theme.cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_presence_status_card")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KhizrAnimatedLogoEmblem(
                        state = presenceSnapshot.indicatorState,
                        rmsLevel = presenceSnapshot.rmsLevel,
                        progressPercent = presenceSnapshot.taskProgressPercent,
                        theme = theme,
                        accent = phaseBadgeColor
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${presenceSnapshot.interactionModeLabel} • ${presenceSnapshot.indicatorState.shortLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = theme.textPrimary
                        )
                        Text(
                            text = presenceSnapshot.indicatorState.accessibleDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        presenceSnapshot.taskProgressPercent?.let { pct ->
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                color = phaseBadgeColor,
                                trackColor = theme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }
                }
            }

            if (!liveState.isFloatingOverlayPermissionGranted) {
                Surface(
                    color = theme.surfaceContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, theme.secondaryAccent.copy(alpha = 0.45f)),
                    shape = theme.tileShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = theme.secondaryAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Floating overlay over other apps is optional. Until enabled, KHIZR shows the in-app presence emblem.",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (liveState.isFloatingOverlayPermissionGranted) onOpenOverlaySettings()
                                else showOverlayDisclosure = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Enable", color = theme.secondaryAccent)
                        }
                    }
                }
            }

            // Permissions & stream status strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusActionChip(
                    label = when {
                        liveState.isScreenStreamPaused -> "Stream: PAUSED"
                        liveState.isScreenStreamActive -> "Stream: LIVE"
                        else -> "Stream: OFF"
                    },
                    icon = Icons.Rounded.Visibility,
                    accent = when {
                        liveState.isScreenStreamPaused -> theme.warningColor
                        liveState.isScreenStreamActive -> theme.successColor
                        else -> theme.textMuted
                    },
                    theme = theme,
                    testTag = "live_status_stream",
                    onClick = {
                        if (liveState.isScreenStreamActive) {
                            if (liveState.isScreenStreamPaused) onResumeSession() else onPauseSession()
                        } else {
                            onStartLiveSession()
                        }
                    }
                )
                StatusActionChip(
                    label = if (liveState.isAccessibilityEnabled) "Accessibility: ON" else "Accessibility: Setup",
                    icon = Icons.Rounded.AccessibilityNew,
                    accent = if (liveState.isAccessibilityEnabled) theme.successColor else theme.warningColor,
                    theme = theme,
                    testTag = "live_status_accessibility",
                    onClick = {
                        if (liveState.isAccessibilityEnabled) onOpenAccessibilitySettings()
                        else showAccessibilityDisclosure = true
                    }
                )
                StatusActionChip(
                    label = if (liveState.isFloatingOverlayPermissionGranted) "Overlay: READY" else "Overlay: Grant",
                    icon = Icons.Rounded.Layers,
                    accent = if (liveState.isFloatingOverlayPermissionGranted) theme.primaryAccent else theme.textMuted,
                    theme = theme,
                    testTag = "live_status_overlay",
                    onClick = {
                        if (liveState.isFloatingOverlayPermissionGranted) onOpenOverlaySettings()
                        else showOverlayDisclosure = true
                    }
                )
            }

            // Quality selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quality:",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.textSecondary
                )
                LiveFrameQuality.entries.forEach { q ->
                    val selected = liveState.quality == q
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectQuality(q) },
                        label = {
                            Text(
                                text = q.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = theme.primaryAccent.copy(alpha = 0.22f),
                            selectedLabelColor = theme.primaryAccent
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("live_quality_${q.name.lowercase()}")
                    )
                }
            }

            // Live Screen Preview + Annotation Overlay Canvas
            Surface(
                color = theme.surfacePrimary.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, theme.borderBright.copy(alpha = 0.55f)),
                shape = theme.cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_screen_preview_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(9f / 10f)
                        .background(
                            Brush.verticalGradient(
                                listOf(theme.voidBackground, theme.surfaceContainer)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null && !previewBitmap.isRecycled) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Live shared screen frame preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(theme.primaryAccent.copy(alpha = 0.16f))
                                    .border(2.dp, theme.primaryAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = "Live screen preview idle",
                                    tint = theme.primaryAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Text(
                                text = if (liveState.isScreenStreamActive) {
                                    "Waiting for next changed frame…"
                                } else {
                                    "Live Screen Sharing Off"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = "Frames stay in memory only and stop immediately when you tap Stop Now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary
                            )
                        }
                    }

                    if (liveState.isOverlayVisible && (liveState.annotations.isNotEmpty() || liveState.cursor.visible)) {
                        LiveAnnotationCanvas(
                            annotations = liveState.annotations,
                            cursor = liveState.cursor,
                            theme = theme,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Active app / annotation badge
                    if (liveState.activeAppName.isNotBlank() || liveState.annotations.isNotEmpty()) {
                        Surface(
                            color = theme.voidBackground.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, theme.borderSubtle),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = buildString {
                                    append(liveState.activeAppName.ifBlank { "Screen" })
                                    if (liveState.annotations.isNotEmpty()) {
                                        append(" • ${liveState.annotations.size} guide marks")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.primaryAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Primary Controls Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (liveState.phase == LiveSessionPhase.IDLE || liveState.phase == LiveSessionPhase.ERROR) {
                    Button(
                        onClick = onStartLiveSession,
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primaryAccent,
                            contentColor = theme.onPrimaryAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Start Live Session")
                    }
                } else {
                    Button(
                        onClick = onStopAllNow,
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.errorColor,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_stop_now_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Stop Now")
                    }
                }

                if (liveState.isScreenStreamActive) {
                    OutlinedButton(
                        onClick = {
                            if (liveState.isScreenStreamPaused) onResumeSession() else onPauseSession()
                        },
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (liveState.isScreenStreamPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (liveState.isScreenStreamPaused) "Resume" else "Pause")
                    }

                    OutlinedButton(
                        onClick = onTakeManualControl,
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_manual_control_button")
                    ) {
                        Icon(Icons.Rounded.PanTool, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Manual Control")
                    }
                }

                OutlinedButton(
                    onClick = onToggleMute,
                    shape = theme.buttonShape,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_mute_button")
                ) {
                    Icon(
                        imageVector = if (liveState.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (liveState.isMuted) "Unmute" else "Mute")
                }

                if (liveState.phase == LiveSessionPhase.ERROR || presenceSnapshot.indicatorState == KhizrIndicatorState.ERROR) {
                    Button(
                        onClick = onRetryLast,
                        shape = theme.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.secondaryAccent,
                            contentColor = theme.onSecondaryAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Retry")
                    }
                }

                OutlinedButton(
                    onClick = { onToggleOverlayVisible(!liveState.isOverlayVisible) },
                    shape = theme.buttonShape,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_toggle_overlay_button")
                ) {
                    Icon(
                        imageVector = if (liveState.isOverlayVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (liveState.isOverlayVisible) "Hide Overlay" else "Show Overlay")
                }
            }

            // Pending Safety Confirmation Card
            liveState.pendingConfirmationAction?.let { pending ->
                Surface(
                    color = theme.warningColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, theme.warningColor),
                    shape = theme.cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_confirmation_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = theme.warningColor)
                            Text(
                                text = "Confirmation Required",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = theme.warningColor
                            )
                        }
                        Text(
                            text = pending.stepDescription.ifBlank { "${pending.type.name}: ${pending.targetLabel}" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = theme.textPrimary
                        )
                        if (pending.safetyReason.isNotBlank()) {
                            Text(
                                text = pending.safetyReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onResolveConfirmation(true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.successColor,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                shape = theme.buttonShape,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("live_confirm_approve_button")
                            ) {
                                Text("Approve")
                            }
                            TextButton(
                                onClick = { onResolveConfirmation(false) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("live_confirm_cancel_button")
                            ) {
                                Text("Cancel", color = theme.errorColor)
                            }
                        }
                    }
                }
            }

            // Understanding / Hint / Error card
            Surface(
                color = theme.surfacePrimary,
                border = BorderStroke(1.dp, theme.borderSubtle),
                shape = theme.cardShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Screen Understanding",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.secondaryAccent
                    )
                    Text(
                        text = liveState.currentScreenSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.textPrimary
                    )
                    if (liveState.currentActionLabel.isNotBlank()) {
                        Text(
                            text = "Action: ${liveState.currentActionLabel}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = theme.primaryAccent
                        )
                    }
                    if (liveState.lastAssistantReply.isNotBlank()) {
                        Text(
                            text = "KHIZR: ${liveState.lastAssistantReply}",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                    }
                    liveState.lastProactiveHint?.let { hint ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = theme.successColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(hint, style = MaterialTheme.typography.labelSmall, color = theme.successColor)
                        }
                    }
                    liveState.lastError?.let { err ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = theme.errorColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(err, style = MaterialTheme.typography.labelSmall, color = theme.errorColor)
                        }
                    }
                }
            }

            // Stream stats & measured latency pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill("Frames", "${liveState.streamStats.framesChanged}/${liveState.streamStats.framesSampled}", theme)
                MetricPill("Skipped", "${liveState.streamStats.framesDroppedSame}", theme)
                liveState.latency.frameCaptureMs?.let { MetricPill("Cap", "${it}ms", theme) }
                liveState.latency.aiInferenceMs?.let { MetricPill("AI", "${it}ms", theme) }
                liveState.latency.actionExecutionMs?.let { MetricPill("Act", "${it}ms", theme) }
                liveState.latency.voiceRecognitionMs?.let { MetricPill("Voice", "${it}ms", theme) }
                liveState.latency.ttsStartMs?.let { MetricPill("TTS", "${it}ms", theme) }
            }

            // Voice <-> Text Input Mode Switcher & Command Bar
            Surface(
                color = theme.surfacePrimary,
                border = BorderStroke(1.dp, theme.borderSubtle),
                shape = theme.cardShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveInputMode.entries.forEach { mode ->
                            val selected = liveState.inputMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectInputMode(mode) },
                                label = { Text("${mode.name.lowercase().replaceFirstChar { it.uppercase() }} Mode") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = theme.secondaryAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = theme.secondaryAccent
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("live_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commandText,
                            onValueChange = { commandText = it },
                            placeholder = {
                                Text(
                                    "Ask about screen or say what to tap…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = theme.primaryAccent,
                                unfocusedBorderColor = theme.borderSubtle,
                                focusedTextColor = theme.textPrimary,
                                unfocusedTextColor = theme.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("live_instruction_input")
                        )
                        IconButton(
                            onClick = onTriggerMicCapture,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(theme.secondaryAccent.copy(alpha = 0.18f))
                                .testTag("live_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Speak live instruction",
                                tint = theme.secondaryAccent
                            )
                        }
                        IconButton(
                            onClick = {
                                val trimmed = commandText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onSubmitInstruction(trimmed)
                                    commandText = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(theme.primaryAccent)
                                .testTag("live_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send live instruction",
                                tint = theme.onPrimaryAccent
                            )
                        }
                    }
                }
            }

            // Task Timeline
            if (liveState.timeline.isNotEmpty()) {
                Surface(
                    color = theme.surfacePrimary,
                    border = BorderStroke(1.dp, theme.borderSubtle),
                    shape = theme.cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_timeline_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Live Task Timeline",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.textPrimary
                        )
                        liveState.timeline.take(8).forEach { step ->
                            TimelineRow(step = step, theme = theme)
                        }
                    }
                }
            }

            // Truthful architecture note
            Surface(
                color = theme.surfaceContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, theme.borderSubtle),
                shape = theme.tileShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = liveState.architectureNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.textMuted,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatusActionChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    theme: KhizrThemeSpec,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary
            )
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, theme: KhizrThemeSpec) {
    Surface(
        color = theme.surfaceContainer,
        border = BorderStroke(1.dp, theme.borderSubtle),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = theme.textMuted)
            Text(
                value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = theme.primaryAccent
            )
        }
    }
}

@Composable
private fun TimelineRow(step: LiveTaskTimelineStep, theme: KhizrThemeSpec) {
    val statusColor = when (step.status) {
        "DONE" -> theme.successColor
        "ACTIVE" -> theme.primaryAccent
        "WAITING" -> theme.warningColor
        "BLOCKED", "FAILED", "CANCELLED" -> theme.errorColor
        else -> theme.textMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(statusColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
                Text(
                    text = step.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveAnnotationCanvas(
    annotations: List<VisualAnnotation>,
    cursor: LiveCursorState,
    theme: KhizrThemeSpec,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = 3.dp.toPx()

        for (ann in annotations) {
            val color = when (ann.type) {
                VisualAnnotationType.ERROR_HIGHLIGHT -> theme.errorColor
                VisualAnnotationType.ARROW -> theme.warningColor
                VisualAnnotationType.STEP_BADGE -> theme.successColor
                else -> theme.primaryAccent
            }
            val left = ann.bounds.left * w
            val top = ann.bounds.top * h
            val boxW = (ann.bounds.right - ann.bounds.left).coerceAtLeast(0.03f) * w
            val boxH = (ann.bounds.bottom - ann.bounds.top).coerceAtLeast(0.03f) * h

            when (ann.type) {
                VisualAnnotationType.CIRCLE -> {
                    drawOval(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH),
                        style = Stroke(width = strokeWidth)
                    )
                }
                VisualAnnotationType.POINTER -> {
                    val cx = ann.targetX * w
                    val cy = ann.targetY * h
                    drawCircle(color = color, radius = 14.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = strokeWidth))
                    drawCircle(color = color, radius = 5.dp.toPx(), center = Offset(cx, cy))
                }
                VisualAnnotationType.ARROW -> {
                    val cx = ann.targetX * w
                    val cy = ann.targetY * h
                    drawLine(
                        color = color,
                        start = Offset(cx, (cy - 44.dp.toPx()).coerceAtLeast(10f)),
                        end = Offset(cx, (cy - 8.dp.toPx()).coerceAtLeast(10f)),
                        strokeWidth = strokeWidth
                    )
                    drawCircle(color = color, radius = 6.dp.toPx(), center = Offset(cx, cy))
                }
                VisualAnnotationType.STEP_BADGE -> {
                    val cx = left.coerceIn(16.dp.toPx(), w - 16.dp.toPx())
                    val cy = top.coerceIn(16.dp.toPx(), h - 16.dp.toPx())
                    drawCircle(color = color, radius = 12.dp.toPx(), center = Offset(cx, cy))
                }
                VisualAnnotationType.ERROR_HIGHLIGHT,
                VisualAnnotationType.TEXT_LABEL -> {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        style = Stroke(width = strokeWidth)
                    )
                }
            }
        }

        if (cursor.visible) {
            val cColor = if (cursor.isPendingConfirmation) theme.warningColor else theme.secondaryAccent
            val cx = cursor.normX * w
            val cy = cursor.normY * h
            drawCircle(color = cColor, radius = 16.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = strokeWidth))
            drawCircle(color = cColor, radius = 5.dp.toPx(), center = Offset(cx, cy))
        }
    }
}
