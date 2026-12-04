package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.LanguageMode
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.CyanBorderBright
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate

/**
 * Full-bleed obsidian & deep navy sci-fi atmosphere with subtle radial cyan energy bloom
 * and delicate HUD telemetry grid lines.
 */
@Composable
fun KhizrAtmosphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ObsidianVoid,
                        DeepNavy,
                        ObsidianVoid
                    )
                )
            )
            .drawBehind {
                // Radial cyan energy haze behind the top/center dashboard
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.11f),
                            ArcBlue.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.34f),
                        radius = size.minDimension * 0.78f
                    ),
                    radius = size.minDimension * 0.78f,
                    center = Offset(size.width * 0.5f, size.height * 0.34f)
                )

                // Crisp ultra-faint tactical grid
                val gridStep = 44.dp.toPx()
                val gridColor = ElectricCyan.copy(alpha = 0.032f)
                var x = gridStep
                while (x < size.width) {
                    drawLine(
                        color = gridColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += gridStep
                }
                var y = gridStep
                while (y < size.height) {
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += gridStep
                }
            },
        content = content
    )
}

/**
 * Translucent dark navy HUD panel with luminous hairline cyan edge.
 */
@Composable
fun KhizrGlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (highlighted) CyanBorderBright else CyanBorderSubtle
    val fillStart = if (highlighted) GlassNavy.copy(alpha = 0.86f) else TacticalNavy.copy(alpha = 0.76f)
    val fillEnd = DeepNavy.copy(alpha = 0.88f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(fillStart, fillEnd)))
            .border(BorderStroke(1.dp, borderColor), shape),
        content = content
    )
}

/**
 * Compact Orbitron status badge with animated live indicator dot.
 */
@Composable
fun StatusTelemetryPill(
    status: AssistantStatus,
    modifier: Modifier = Modifier
) {
    val statusColor by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.STANDBY -> ElectricCyan
            AssistantStatus.LISTENING -> PulseEmerald
            AssistantStatus.THINKING -> IceCyan
            AssistantStatus.SPEAKING -> ArcBlue
            AssistantStatus.ERROR -> AlertCoral
        },
        label = "status_color"
    )

    val label = when (status) {
        AssistantStatus.STANDBY -> stringResource(R.string.status_standby)
        AssistantStatus.LISTENING -> stringResource(R.string.status_listening)
        AssistantStatus.THINKING -> stringResource(R.string.status_thinking)
        AssistantStatus.SPEAKING -> stringResource(R.string.status_speaking)
        AssistantStatus.ERROR -> stringResource(R.string.status_error)
    }

    val pulseTransition = rememberInfiniteTransition(label = "dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    Surface(
        modifier = modifier.testTag("assistant_status_pill"),
        shape = RoundedCornerShape(50),
        color = statusColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = dotAlpha))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = statusColor
            )
        }
    }
}

/**
 * Horizontal pill selector for AUTO / English / Roman Urdu / Urdu script modes.
 */
@Composable
fun LanguageModeSelectorRow(
    selectedMode: LanguageMode,
    onSelectMode: (LanguageMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LanguageMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val bgColor by animateColorAsState(
                targetValue = if (selected) ElectricCyan.copy(alpha = 0.18f) else TacticalNavy.copy(alpha = 0.72f),
                label = "lang_bg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) ElectricCyan else CyanBorderSubtle,
                label = "lang_border"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) IceCyan else TelemetrySlate,
                label = "lang_text"
            )

            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .border(1.dp, borderColor, RoundedCornerShape(50))
                    .clickable { onSelectMode(mode) }
                    .testTag("lang_chip_${mode.code.lowercase()}")
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.shortCode,
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor
                )
            }
        }
    }
}
