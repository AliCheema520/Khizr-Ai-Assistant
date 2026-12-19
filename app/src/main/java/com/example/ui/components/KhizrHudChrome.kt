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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.theme.BackgroundArtworkStyle
import com.example.ui.theme.LocalKhizrTheme
import com.example.ui.theme.VisualizerStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed theme-aware atmosphere background rendering distinct artwork/shaders per theme
 * (Space Horizon, Silver Flowing Waves, Cyber City Skyline, Palace Lattice, Prismatic Glass,
 * Tactical Hex, Digital Forest, Northern Lights, Deep Galaxy Starfield, or Clean Minimal).
 */
@Composable
fun KhizrAtmosphereBackground(
    modifier: Modifier = Modifier,
    showMountainBackdrop: Boolean = true,
    backdropAlpha: Float = 0.44f,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalKhizrTheme.current
    val bgStyle = theme.backgroundStyle

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.voidBackground)
    ) {
        if (showMountainBackdrop && (bgStyle == BackgroundArtworkStyle.SPACE_HORIZON || bgStyle == BackgroundArtworkStyle.NORTHERN_LIGHTS)) {
            Image(
                painter = painterResource(id = R.drawable.img_hud_mountains),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (theme.isLight) 0.14f else backdropAlpha)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            theme.voidBackground.copy(alpha = if (theme.isLight) 0.88f else 0.84f),
                            theme.surfacePrimary.copy(alpha = if (theme.isLight) 0.72f else 0.56f),
                            theme.voidBackground.copy(alpha = if (theme.isLight) 0.92f else 0.88f)
                        )
                    )
                )
                .drawBehind {
                    drawThemeBackdropArtwork(bgStyle, theme)
                },
            content = content
        )
    }
}

private fun DrawScope.drawThemeBackdropArtwork(
    bgStyle: BackgroundArtworkStyle,
    theme: com.example.ui.theme.KhizrThemeSpec
) {
    val primary = theme.primaryAccent
    val secondary = theme.secondaryAccent
    val tertiary = theme.tertiaryAccent
    val bloomAlpha = if (theme.isLight) 0.08f else 0.12f

    when (bgStyle) {
        BackgroundArtworkStyle.SPACE_HORIZON -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = bloomAlpha), Color.Transparent),
                    center = Offset(size.width * 0.68f, size.height * 0.30f),
                    radius = size.minDimension * 0.75f
                ),
                radius = size.minDimension * 0.75f,
                center = Offset(size.width * 0.68f, size.height * 0.30f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = bloomAlpha * 0.8f), Color.Transparent),
                    center = Offset(size.width * 0.32f, size.height * 0.32f),
                    radius = size.minDimension * 0.60f
                ),
                radius = size.minDimension * 0.60f,
                center = Offset(size.width * 0.32f, size.height * 0.32f)
            )
            val step = 48.dp.toPx()
            val gridColor = primary.copy(alpha = 0.03f)
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        BackgroundArtworkStyle.FLOWING_WAVES -> {
            for (layer in 0 until 5) {
                val baseY = size.height * (0.18f + layer * 0.16f)
                val path = Path()
                val steps = 28
                for (i in 0..steps) {
                    val px = size.width * (i.toFloat() / steps)
                    val py = baseY + sin(i * 0.45f + layer * 1.1f) * 28.dp.toPx()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path = path,
                    color = primary.copy(alpha = if (theme.isLight) 0.09f else 0.07f),
                    style = Stroke(width = (1.8f + layer * 0.3f).dp.toPx())
                )
            }
        }

        BackgroundArtworkStyle.CYBER_GRID -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.25f),
                    radius = size.minDimension * 0.8f
                ),
                radius = size.minDimension * 0.8f,
                center = Offset(size.width * 0.5f, size.height * 0.25f)
            )
            // Perspective cyber horizon lines at bottom
            val horizonY = size.height * 0.58f
            val vpX = size.width * 0.5f
            for (i in -6..6) {
                drawLine(
                    color = primary.copy(alpha = 0.08f),
                    start = Offset(vpX + i * 24.dp.toPx(), horizonY),
                    end = Offset(vpX + i * 95.dp.toPx(), size.height),
                    strokeWidth = 1.2f
                )
            }
            for (row in 0..8) {
                val frac = (row.toFloat() / 8f)
                val yPos = horizonY + (size.height - horizonY) * (frac * frac)
                drawLine(
                    color = secondary.copy(alpha = 0.06f),
                    start = Offset(0f, yPos),
                    end = Offset(size.width, yPos),
                    strokeWidth = 1f
                )
            }
        }

        BackgroundArtworkStyle.PALACE_LATTICE -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = bloomAlpha * 1.2f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.26f),
                    radius = size.minDimension * 0.78f
                ),
                radius = size.minDimension * 0.78f,
                center = Offset(size.width * 0.5f, size.height * 0.26f)
            )
            val latticeStep = 56.dp.toPx()
            val latticeColor = primary.copy(alpha = 0.045f)
            var d = -size.height
            while (d < size.width + size.height) {
                drawLine(latticeColor, Offset(d, 0f), Offset(d + size.height, size.height), strokeWidth = 1f)
                drawLine(latticeColor, Offset(d + size.height, 0f), Offset(d, size.height), strokeWidth = 1f)
                d += latticeStep
            }
        }

        BackgroundArtworkStyle.PRISMATIC_GLASS -> {
            listOf(
                Triple(0.22f, 0.20f, primary),
                Triple(0.78f, 0.34f, secondary),
                Triple(0.45f, 0.72f, tertiary)
            ).forEach { (fx, fy, c) ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * fx, size.height * fy),
                        radius = size.minDimension * 0.65f
                    ),
                    radius = size.minDimension * 0.65f,
                    center = Offset(size.width * fx, size.height * fy)
                )
            }
            for (k in 0..4) {
                drawLine(
                    color = Color.White.copy(alpha = 0.04f),
                    start = Offset(0f, size.height * (0.15f * k)),
                    end = Offset(size.width, size.height * (0.15f * k + 0.35f)),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        BackgroundArtworkStyle.TACTICAL_HEX -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.30f),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.5f, size.height * 0.30f)
            )
            val step = 42.dp.toPx()
            val c = primary.copy(alpha = 0.045f)
            var y = 0f
            while (y < size.height) {
                drawLine(c, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
            var x = 0f
            while (x < size.width) {
                drawLine(c, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
        }

        BackgroundArtworkStyle.DIGITAL_FOREST -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = bloomAlpha), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.28f),
                    radius = size.minDimension * 0.76f
                ),
                radius = size.minDimension * 0.76f,
                center = Offset(size.width * 0.5f, size.height * 0.28f)
            )
            for (col in 1 until 11) {
                val xPos = size.width * (col / 11f)
                val topY = (col * 37 % 100).toFloat()
                val bottomY = size.height * (0.45f + (col % 4) * 0.12f)
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, primary.copy(alpha = 0.09f), Color.Transparent)
                    ),
                    start = Offset(xPos, topY),
                    end = Offset(xPos, bottomY),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }

        BackgroundArtworkStyle.NORTHERN_LIGHTS -> {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = bloomAlpha * 1.1f),
                        secondary.copy(alpha = bloomAlpha),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height * 0.6f)
                )
            )
        }

        BackgroundArtworkStyle.DEEP_GALAXY -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(size.width * 0.35f, size.height * 0.25f),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.35f, size.height * 0.25f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.75f, size.height * 0.65f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.75f, size.height * 0.65f)
            )
            // Deterministic subtle starfield
            for (s in 0 until 42) {
                val sx = ((s * 97 + 19) % 100) / 100f * size.width
                val sy = ((s * 53 + 41) % 100) / 100f * size.height
                val sr = if (s % 5 == 0) 2.2.dp.toPx() else 1.2.dp.toPx()
                drawCircle(
                    color = (if (s % 3 == 0) secondary else Color.White).copy(alpha = 0.32f),
                    radius = sr,
                    center = Offset(sx, sy)
                )
            }
        }

        BackgroundArtworkStyle.PLAIN_CLEAN -> Unit
    }
}

/**
 * Theme-aware translucent card / panel adhering to corner grammar (cut vs rounded vs pill)
 * and surface contrast rules.
 */
@Composable
fun KhizrGlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentGold: Boolean = false,
    cornerRadius: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalKhizrTheme.current
    val effectiveRadius = cornerRadius ?: theme.cardCornerRadius
    val shape = if (theme.useCutCorners) {
        androidx.compose.foundation.shape.CutCornerShape(effectiveRadius)
    } else {
        RoundedCornerShape(effectiveRadius)
    }

    val borderBrush = when {
        accentGold && highlighted -> Brush.linearGradient(
            colors = listOf(theme.secondaryAccent, theme.primaryAccent, theme.tertiaryAccent)
        )
        accentGold -> Brush.linearGradient(
            colors = listOf(theme.borderBright, theme.secondaryAccent.copy(alpha = 0.45f))
        )
        highlighted -> Brush.linearGradient(
            colors = listOf(theme.primaryAccent.copy(alpha = 0.8f), theme.borderBright, theme.primaryAccent.copy(alpha = 0.8f))
        )
        else -> Brush.linearGradient(
            colors = listOf(theme.borderSubtle, theme.textPrimary.copy(alpha = 0.08f), theme.borderSubtle)
        )
    }
    val fillStart = if (highlighted) {
        theme.surfaceElevated.copy(alpha = if (theme.isLight) 0.94f else 0.86f)
    } else {
        theme.surfaceContainer.copy(alpha = if (theme.isLight) 0.92f else 0.80f)
    }
    val fillEnd = theme.surfacePrimary.copy(alpha = if (theme.isLight) 0.98f else 0.92f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(fillStart, fillEnd)))
            .border(BorderStroke(1.dp, borderBrush), shape),
        content = content
    )
}

@Composable
fun KhizrTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    showEmblem: Boolean = true,
    trailingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val navButtonShape = theme.tileShape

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
                    .clip(navButtonShape)
                    .background(theme.surfaceContainer.copy(alpha = 0.85f))
                    .border(1.dp, theme.borderSubtle, navButtonShape)
                    .testTag("top_bar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back_desc),
                    tint = theme.textPrimary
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
                    .border(1.dp, theme.borderBright, CircleShape)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.textSecondary,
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

@Composable
fun KhizrBrandHeaderBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val theme = LocalKhizrTheme.current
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
                .border(1.5.dp, theme.borderBright, CircleShape)
        )
        Text(
            text = stringResource(R.string.brand_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary
        )
        Text(
            text = stringResource(R.string.brand_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = theme.secondaryAccent
        )
    }
}

/**
 * Multi-style horizontal audio waveform supporting 4 visualizers:
 * DUAL_WAVE, SPECTRUM_BARS, ORBITAL_RIBBON, and MINIMAL_SILK.
 */
@Composable
fun KhizrHorizontalWaveform(
    active: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 34,
    barHeight: Dp = 28.dp,
    overrideVisualizerStyle: VisualizerStyle? = null
) {
    val theme = LocalKhizrTheme.current
    val style = overrideVisualizerStyle ?: theme.visualizerStyle
    val transition = rememberInfiniteTransition(label = "khizr_hwave")
    val phaseRaw by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hwave_phase"
    )
    val phase = if (theme.reducedMotion) 0.9f else phaseRaw

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        val midY = size.height / 2f
        val step = size.width / (barCount + 1)
        val clampedRms = if (active) rmsLevel.coerceIn(0.25f, 1f) else 0.22f
        val warm = theme.coreWarmColor
        val cool = theme.coreCoolColor

        when (style) {
            VisualizerStyle.DUAL_WAVE -> {
                for (i in 0 until barCount) {
                    val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
                    val envelope = 1f - abs(normalizedPos - 0.5f) * 1.55f
                    val wave = (sin(phase * 2f + i * 0.55f) * 0.55f + cos(phase * 3f - i * 0.35f) * 0.45f)
                        .let { (it + 1f) * 0.5f }
                    val energy = envelope.coerceIn(0.15f, 1f) * (0.28f + wave * 0.72f) * clampedRms
                    val halfBar = 2.dp.toPx() + (size.height * 0.46f) * energy
                    val color = if (normalizedPos < 0.48f) {
                        warm.copy(alpha = 0.55f + energy * 0.45f)
                    } else if (normalizedPos > 0.52f) {
                        cool.copy(alpha = 0.55f + energy * 0.45f)
                    } else {
                        theme.secondaryAccent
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

            VisualizerStyle.SPECTRUM_BARS -> {
                val cols = 22
                val barWidth = (size.width / (cols * 1.7f)).coerceAtLeast(2.dp.toPx())
                val colStep = size.width / cols
                for (i in 0 until cols) {
                    val wave = (sin(phase * 2.5f + i * 0.7f) + 1f) * 0.5f
                    val barH = (4.dp.toPx() + (size.height * 0.78f) * wave * clampedRms)
                    val x = colStep * i + (colStep - barWidth) / 2f
                    val color = if (i % 2 == 0) cool else warm
                    drawRect(
                        color = color.copy(alpha = 0.72f + wave * 0.25f),
                        topLeft = Offset(x, size.height - barH),
                        size = Size(barWidth, barH)
                    )
                }
            }

            VisualizerStyle.ORBITAL_RIBBON -> {
                listOf(cool to 1.0f, warm to 0.68f).forEachIndexed { idx, (color, ampScale) ->
                    val path = Path()
                    val points = 40
                    for (p in 0..points) {
                        val t = p.toFloat() / points
                        val x = t * size.width
                        val envelope = sin(t * PI).toFloat()
                        val y = midY + sin(t * 10f + phase * (1.8f + idx * 0.5f) + idx) *
                            (size.height * 0.42f * envelope * clampedRms * ampScale)
                        if (p == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = color.copy(alpha = 0.85f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            VisualizerStyle.MINIMAL_SILK -> {
                val path = Path()
                val points = 48
                for (p in 0..points) {
                    val t = p.toFloat() / points
                    val x = t * size.width
                    val envelope = sin(t * PI).toFloat()
                    val y = midY + sin(t * 14f + phase * 2f) * (size.height * 0.34f * envelope * clampedRms)
                    if (p == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = cool.copy(alpha = 0.88f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
fun StatusTelemetryPill(
    status: AssistantStatus,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val statusColor by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.STANDBY -> theme.secondaryAccent
            AssistantStatus.LISTENING -> theme.successColor
            AssistantStatus.THINKING -> theme.tertiaryAccent
            AssistantStatus.SPEAKING -> theme.primaryAccent
            AssistantStatus.ERROR -> theme.errorColor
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
    val dotAlphaRaw by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    val dotAlpha = if (theme.reducedMotion) 1f else dotAlphaRaw

    Surface(
        modifier = modifier.testTag("assistant_status_pill"),
        shape = RoundedCornerShape(50),
        color = statusColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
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

@Composable
fun LanguageModeSelectorRow(
    selectedMode: LanguageMode,
    onSelectMode: (LanguageMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val chipShape = theme.buttonShape

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LanguageMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val bgColor by animateColorAsState(
                targetValue = if (selected) theme.primaryAccent.copy(alpha = 0.18f) else theme.surfaceContainer.copy(alpha = 0.78f),
                label = "lang_bg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) theme.secondaryAccent else theme.borderSubtle,
                label = "lang_border"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) theme.secondaryAccent else theme.textSecondary,
                label = "lang_text"
            )

            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(chipShape)
                    .background(bgColor)
                    .border(1.dp, borderColor, chipShape)
                    .clickable { onSelectMode(mode) }
                    .testTag("lang_chip_${mode.code.lowercase()}")
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
