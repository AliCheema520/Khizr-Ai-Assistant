package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.model.LanguageMode
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderBright
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.GoldBorderSubtle
import com.example.ui.theme.IceCyan
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed obsidian & midnight navy sci-fi atmosphere with twilight mountain backdrop,
 * warm/cool dual horizon bloom, and subtle HUD grid lines.
 */
@Composable
fun KhizrAtmosphereBackground(
    modifier: Modifier = Modifier,
    showMountainBackdrop: Boolean = true,
    backdropAlpha: Float = 0.48f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        if (showMountainBackdrop) {
            Image(
                painter = painterResource(id = R.drawable.img_hud_mountains),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(backdropAlpha)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.86f),
                            DeepNavy.copy(alpha = 0.56f),
                            ObsidianVoid.copy(alpha = 0.88f)
                        )
                    )
                )
                .drawBehind {
                    // Warm gold/orange + cool cyan subtle dual bloom
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.10f),
                                ArcBlue.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.65f, size.height * 0.32f),
                            radius = size.minDimension * 0.72f
                        ),
                        radius = size.minDimension * 0.72f,
                        center = Offset(size.width * 0.65f, size.height * 0.32f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MetallicGold.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.35f, size.height * 0.32f),
                            radius = size.minDimension * 0.62f
                        ),
                        radius = size.minDimension * 0.62f,
                        center = Offset(size.width * 0.35f, size.height * 0.32f)
                    )

                    // Ultra-faint tactical grid
                    val gridStep = 48.dp.toPx()
                    val gridColor = ElectricCyan.copy(alpha = 0.025f)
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
}

/**
 * Translucent dark glass HUD panel with metallic cyan or gold hairline sheen.
 */
@Composable
fun KhizrGlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentGold: Boolean = false,
    cornerRadius: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = when {
        accentGold && highlighted -> Brush.linearGradient(
            colors = listOf(BrightGold, MetallicGold, ElectricCyan.copy(alpha = 0.6f))
        )
        accentGold -> Brush.linearGradient(
            colors = listOf(GoldBorderBright, GoldBorderSubtle)
        )
        highlighted -> Brush.linearGradient(
            colors = listOf(CyanBorderBright, GoldBorderSubtle, CyanBorderBright)
        )
        else -> Brush.linearGradient(
            colors = listOf(CyanBorderSubtle, Color.White.copy(alpha = 0.08f), CyanBorderSubtle)
        )
    }
    val fillStart = if (highlighted) GlassNavy.copy(alpha = 0.86f) else TacticalNavy.copy(alpha = 0.78f)
    val fillEnd = DeepNavy.copy(alpha = 0.90f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(fillStart, fillEnd)))
            .border(BorderStroke(1.dp, borderBrush), shape),
        content = content
    )
}

/**
 * Consistent top navigation bar for sub-screens featuring back button, centered/left title,
 * and optional compact KHIZR crowned-K emblem.
 */
@Composable
fun KhizrTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    showEmblem: Boolean = true,
    trailingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(TacticalNavy.copy(alpha = 0.78f))
                    .border(1.dp, CyanBorderSubtle, RoundedCornerShape(14.dp))
                    .testTag("top_bar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back_desc),
                    tint = SilverChrome
                )
            }
        }

        if (showEmblem) {
            Image(
                painter = painterResource(id = R.drawable.img_launcher_emblem),
                contentDescription = stringResource(R.string.brand_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, GoldBorderBright, CircleShape)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = SilverChrome,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = BrushedSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingContent != null) {
            trailingContent()
        }
    }
}

/**
 * Compact header brand mark pairing the official crowned K emblem with silver KHIZR wordmark.
 */
@Composable
fun KhizrBrandHeaderBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_launcher_emblem),
            contentDescription = stringResource(R.string.brand_title),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(if (compact) 36.dp else 44.dp)
                .clip(CircleShape)
                .border(1.5.dp, GoldBorderBright, CircleShape)
        )
        Text(
            text = stringResource(R.string.brand_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold
            ),
            color = SilverChrome
        )
        Text(
            text = stringResource(R.string.brand_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = MetallicGold
        )
    }
}

/**
 * Animated dual-tone (gold-orange & electric-cyan) horizontal waveform visualizer used on
 * the Hey KHIZR dock and Listening Screen.
 */
@Composable
fun KhizrHorizontalWaveform(
    active: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 34,
    barHeight: Dp = 28.dp
) {
    val transition = rememberInfiniteTransition(label = "khizr_hwave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hwave_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        val midY = size.height / 2f
        val step = size.width / (barCount + 1)
        val clampedRms = if (active) rmsLevel.coerceIn(0.25f, 1f) else 0.22f

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = 1f - abs(normalizedPos - 0.5f) * 1.55f
            val wave = (sin(phase * 2f + i * 0.55f) * 0.55f + cos(phase * 3f - i * 0.35f) * 0.45f)
                .let { (it + 1f) * 0.5f }
            val energy = (envelope.coerceIn(0.15f, 1f) * (0.28f + wave * 0.72f) * clampedRms)
            val halfBar = (2.dp.toPx() + (size.height * 0.46f) * energy)

            val color = if (normalizedPos < 0.48f) {
                SolarOrange.copy(alpha = 0.55f + energy * 0.45f)
            } else if (normalizedPos > 0.52f) {
                ElectricCyan.copy(alpha = 0.55f + energy * 0.45f)
            } else {
                BrightGold
            }

            val x = step * (i + 1)
            drawLine(
                color = color,
                start = Offset(x, midY - halfBar),
                end = Offset(x, midY + halfBar),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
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
            AssistantStatus.STANDBY -> MetallicGold
            AssistantStatus.LISTENING -> PulseEmerald
            AssistantStatus.THINKING -> IceCyan
            AssistantStatus.SPEAKING -> ElectricCyan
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
        color = statusColor.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = dotAlpha))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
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
                targetValue = if (selected) BrightGold else CyanBorderSubtle,
                label = "lang_border"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) BrightGold else TelemetrySlate,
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
