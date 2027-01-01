package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.live.KhizrIndicatorState
import com.example.live.KhizrPresenceSnapshot
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * In-app KHIZR AI Presence logo & expandable compact Live Control Panel.
 * Serves as the always-available fallback when SYSTEM_ALERT_WINDOW overlay permission is not granted
 * and remains seamlessly themed across all 9 KHIZR themes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KhizrInAppPresenceOverlay(
    snapshot: KhizrPresenceSnapshot,
    onTogglePanel: () -> Unit,
    onPauseOrResume: () -> Unit,
    onToggleMute: () -> Unit,
    onManualControl: () -> Unit,
    onStopSession: () -> Unit,
    onRetry: () -> Unit,
    onOpenLiveScreen: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleExpandSize: () -> Unit = {},
    onMinimizeToOrb: () -> Unit = onTogglePanel,
    onVoiceTalk: () -> Unit = {},
    onInterruptVoice: () -> Unit = {}
) {
    val theme = LocalKhizrTheme.current
    if (!snapshot.isSessionActive && snapshot.indicatorState != KhizrIndicatorState.ERROR) return

    var orbOffsetX by remember { mutableFloatStateOf(0f) }
    var orbOffsetY by remember { mutableFloatStateOf(0f) }
    var panelOffsetX by remember { mutableFloatStateOf(0f) }
    var panelOffsetY by remember { mutableFloatStateOf(0f) }

    val stateAccent = when (snapshot.indicatorState) {
        KhizrIndicatorState.IDLE_READY -> theme.primaryAccent
        KhizrIndicatorState.LISTENING -> theme.successColor
        KhizrIndicatorState.THINKING -> theme.secondaryAccent
        KhizrIndicatorState.ANALYZING_SCREEN -> theme.primaryAccent
        KhizrIndicatorState.PERFORMING_ACTION -> theme.secondaryAccent
        KhizrIndicatorState.SPEAKING -> theme.primaryAccent
        KhizrIndicatorState.PAUSED -> theme.textMuted
        KhizrIndicatorState.ERROR -> theme.errorColor
    }

    val panelMaxWidth = if (snapshot.isPanelExpandedLarge) 360.dp else 310.dp

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxDragLeftPx = with(density) { (maxWidth - 96.dp).toPx().coerceAtLeast(120f) }
        val maxDragUpPx = with(density) { (maxHeight - 160.dp).toPx().coerceAtLeast(240f) }
        val maxPanelDragLeftPx = with(density) { (maxWidth - 220.dp).toPx().coerceAtLeast(80f) }
        val maxPanelDragUpPx = with(density) { (maxHeight - 260.dp).toPx().coerceAtLeast(120f) }

        // Expandable, independently movable compact/expanded assistant panel
        AnimatedVisibility(
            visible = snapshot.isPanelExpanded,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset(panelOffsetX.roundToInt(), panelOffsetY.roundToInt()) }
                .padding(end = 16.dp, bottom = 154.dp, start = 16.dp)
        ) {
            Surface(
                color = theme.surfacePrimary.copy(alpha = 0.96f),
                border = BorderStroke(1.2.dp, stateAccent),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(max = panelMaxWidth)
                    .fillMaxWidth()
                    .testTag("in_app_live_control_panel")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Draggable handle pill so user can move the assistant panel anywhere
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(maxPanelDragLeftPx, maxPanelDragUpPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    panelOffsetX = (panelOffsetX + dragAmount.x).coerceIn(-maxPanelDragLeftPx, 0f)
                                    panelOffsetY = (panelOffsetY + dragAmount.y).coerceIn(-maxPanelDragUpPx, 64f)
                                }
                            }
                            .testTag("presence_panel_drag_handle"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(theme.textSecondary.copy(alpha = 0.45f))
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_khizr_official_logo),
                            contentDescription = "KHIZR official crowned K logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KHIZR LIVE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary
                            )
                            Text(
                                text = "${snapshot.interactionModeLabel} • ${theme.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = stateAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, stateAccent),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("presence_panel_state_badge")
                        ) {
                            Text(
                                text = snapshot.indicatorState.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = stateAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleExpandSize,
                            modifier = Modifier.testTag("presence_panel_expand_toggle")
                        ) {
                            Icon(
                                imageVector = if (snapshot.isPanelExpandedLarge) {
                                    Icons.Rounded.CloseFullscreen
                                } else {
                                    Icons.Rounded.OpenInFull
                                },
                                contentDescription = if (snapshot.isPanelExpandedLarge) "Compact panel" else "Expand panel",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onMinimizeToOrb,
                            modifier = Modifier.testTag("presence_panel_close")
                        ) {
                            Icon(
                                Icons.Rounded.Remove,
                                contentDescription = "Minimize panel to floating icon",
                                tint = theme.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        }
                    }

                    Text(
                        text = buildString {
                            append(
                                when {
                                    snapshot.isMuted -> "Mic: Muted"
                                    snapshot.isMicActive -> "Mic: Listening"
                                    snapshot.isVoiceSpeaking -> "Voice: Speaking"
                                    else -> "Mic: Standby"
                                }
                            )
                            append("  •  ")
                            append(if (snapshot.isScreenSharingActive) "Screen: Live" else "Screen: Off")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textSecondary
                    )

                    if (snapshot.isMicActive && !snapshot.isMuted) {
                        LinearProgressIndicator(
                            progress = { snapshot.rmsLevel.coerceIn(0.06f, 1f) },
                            color = theme.successColor,
                            trackColor = theme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .testTag("presence_rms_meter")
                        )
                    }

                    if (snapshot.lastUtterancePreview.isNotBlank() || snapshot.replyPreview.isNotBlank()) {
                        Surface(
                            color = theme.surfaceContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (snapshot.lastUtterancePreview.isNotBlank()) {
                                    Text(
                                        text = "You: ${snapshot.lastUtterancePreview}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = theme.textSecondary,
                                        maxLines = if (snapshot.isPanelExpandedLarge) 3 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (snapshot.replyPreview.isNotBlank()) {
                                    Text(
                                        text = "KHIZR: ${snapshot.replyPreview}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textPrimary,
                                        maxLines = if (snapshot.isPanelExpandedLarge) 5 else 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (snapshot.currentTaskTitle.isNotBlank()) {
                        Text(
                            text = "Task: ${snapshot.currentTaskTitle}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.secondaryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = snapshot.currentActionLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (snapshot.indicatorState == KhizrIndicatorState.ERROR) theme.errorColor else theme.textPrimary,
                        maxLines = if (snapshot.isPanelExpandedLarge) 4 else 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    snapshot.taskProgressPercent?.let { pct ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            snapshot.stepProgressLabel?.let { stepLabel ->
                                Text(
                                    text = stepLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = stateAccent,
                                    modifier = Modifier.testTag("presence_step_progress_label")
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                color = stateAccent,
                                trackColor = theme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }

                    val canInterrupt = snapshot.isVoiceSpeaking ||
                        snapshot.indicatorState == KhizrIndicatorState.THINKING
                    Button(
                        onClick = { if (canInterrupt) onInterruptVoice() else onVoiceTalk() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (snapshot.isMicActive) theme.successColor else theme.primaryAccent,
                            contentColor = theme.onPrimaryAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("presence_voice_button")
                    ) {
                        Icon(
                            imageVector = if (snapshot.isMicActive || canInterrupt) {
                                Icons.Rounded.GraphicEq
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                canInterrupt -> "Interrupt & Talk"
                                snapshot.isMicActive -> "Listening…"
                                else -> "Talk to KHIZR"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!snapshot.hasOverlayPermission) {
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("presence_enable_overlay_button")
                        ) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Enable Floating Overlay Over Apps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPauseOrResume,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("presence_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (snapshot.isPaused || snapshot.isManualControl) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (snapshot.isPaused || snapshot.isManualControl) "Resume" else "Pause")
                        }
                        OutlinedButton(
                            onClick = onToggleMute,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("presence_mute_button")
                        ) {
                            Icon(
                                imageVector = if (snapshot.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (snapshot.isMuted) "Unmute" else "Mute")
                        }
                        OutlinedButton(
                            onClick = onManualControl,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("presence_manual_button")
                        ) {
                            Icon(Icons.Rounded.PanTool, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Manual")
                        }
                        if (snapshot.indicatorState == KhizrIndicatorState.ERROR) {
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.primaryAccent,
                                    contentColor = theme.onPrimaryAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("presence_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                        }
                        Button(
                            onClick = onStopSession,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.errorColor,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("presence_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                        OutlinedButton(
                            onClick = onOpenLiveScreen,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Live View")
                        }
                    }
                }
            }
        }

        // Movable, edge-snapping official KHIZR crowned K floating emblem
        KhizrAnimatedLogoEmblem(
            state = snapshot.indicatorState,
            rmsLevel = snapshot.rmsLevel,
            progressPercent = snapshot.taskProgressPercent,
            theme = theme,
            accent = stateAccent,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset(orbOffsetX.roundToInt(), orbOffsetY.roundToInt()) }
                .padding(end = 16.dp, bottom = 84.dp)
                .pointerInput(maxDragLeftPx, maxDragUpPx) {
                    detectDragGestures(
                        onDragEnd = {
                            orbOffsetX = if (orbOffsetX < -maxDragLeftPx / 2f) -maxDragLeftPx else 0f
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        orbOffsetX = (orbOffsetX + dragAmount.x).coerceIn(-maxDragLeftPx, 0f)
                        orbOffsetY = (orbOffsetY + dragAmount.y).coerceIn(-maxDragUpPx, 0f)
                    }
                }
                .clickable(onClick = onTogglePanel)
                .testTag("in_app_presence_logo")
        )
    }
}

@Composable
fun KhizrAnimatedLogoEmblem(
    state: KhizrIndicatorState,
    rmsLevel: Float,
    progressPercent: Int?,
    theme: KhizrThemeSpec,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val shouldAnimate = state != KhizrIndicatorState.PAUSED
    val infinite = rememberInfiniteTransition(label = "khizr_presence_anim")
    val animAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == KhizrIndicatorState.IDLE_READY) 3600 else 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "khizr_presence_angle"
    )
    val pulse = if (shouldAnimate) ((sin(Math.toRadians(animAngle.toDouble())).toFloat() + 1f) * 0.5f) else 0f

    Box(
        modifier = modifier.size(62.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val stroke = 3.dp.toPx()
            drawCircle(color = accent.copy(alpha = if (state == KhizrIndicatorState.PAUSED) 0.12f else 0.24f), radius = r * (0.90f + pulse * 0.08f))
            when (state) {
                KhizrIndicatorState.THINKING, KhizrIndicatorState.ANALYZING_SCREEN -> {
                    drawArc(
                        color = accent,
                        startAngle = animAngle,
                        sweepAngle = if (state == KhizrIndicatorState.ANALYZING_SCREEN) 75f else 110f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                KhizrIndicatorState.PERFORMING_ACTION -> {
                    drawCircle(color = accent.copy(alpha = 0.28f), radius = r - stroke, style = Stroke(width = stroke))
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = ((progressPercent ?: 40) / 100f * 360f).coerceAtLeast(36f),
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                KhizrIndicatorState.LISTENING -> {
                    drawCircle(
                        color = accent,
                        radius = (r * 0.78f) + (rmsLevel.coerceIn(0.1f, 1f) * 6.dp.toPx()),
                        style = Stroke(width = stroke)
                    )
                }
                KhizrIndicatorState.SPEAKING -> {
                    drawCircle(
                        color = accent,
                        radius = (r * 0.80f) + pulse * 5.dp.toPx(),
                        style = Stroke(width = stroke)
                    )
                }
                else -> {
                    drawCircle(color = accent.copy(alpha = 0.78f), radius = r - stroke, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
        Image(
            painter = painterResource(id = R.drawable.img_khizr_official_logo),
            contentDescription = state.accessibleDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .alpha(if (state == KhizrIndicatorState.PAUSED) 0.55f else 1f)
        )
    }
}
