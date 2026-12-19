package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.ui.theme.CoreGeometryStyle
import com.example.ui.theme.KhizrThemeSpec
import com.example.ui.theme.LocalKhizrTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive AI Voice Core rendered with 9 completely distinct theme-specific geometries,
 * animations, and button silhouettes, respecting Reduced Motion preferences.
 */
@Composable
fun KhizrVoiceCore(
    status: AssistantStatus,
    rmsLevel: Float,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier,
    minSize: Dp = 210.dp,
    maxSize: Dp = 268.dp,
    buttonSize: Dp = 90.dp,
    overrideCoreStyle: CoreGeometryStyle? = null
) {
    val theme = LocalKhizrTheme.current
    val activeStyle = overrideCoreStyle ?: theme.coreStyle
    val reducedMotion = theme.reducedMotion

    val infiniteTransition = rememberInfiniteTransition(label = "khizr_core_anim")

    val slowOrbitRaw by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_orbit"
    )
    val counterOrbitRaw by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counter_orbit"
    )
    val fastScanRaw by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_scan"
    )
    val wavePhaseRaw by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val breatheRaw by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val slowOrbit = if (reducedMotion) 18f else slowOrbitRaw
    val counterOrbit = if (reducedMotion) 330f else counterOrbitRaw
    val fastScan = if (reducedMotion) 45f else fastScanRaw
    val wavePhase = if (reducedMotion) 0.8f else wavePhaseRaw
    val breathe = if (reducedMotion) 1.0f else breatheRaw

    val smoothedRms by animateFloatAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING -> rmsLevel.coerceIn(0.18f, 1f)
            AssistantStatus.SPEAKING -> 0.65f
            AssistantStatus.THINKING -> 0.48f
            AssistantStatus.STANDBY -> 0.12f
            AssistantStatus.ERROR -> 0.16f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "smoothed_rms"
    )

    val warmColor by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.ERROR -> theme.errorColor
            AssistantStatus.LISTENING -> theme.secondaryAccent
            else -> theme.coreWarmColor
        },
        label = "warm_core_color"
    )

    val coolColor by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING -> theme.successColor
            AssistantStatus.ERROR -> theme.errorColor.copy(alpha = 0.82f)
            AssistantStatus.THINKING -> theme.tertiaryAccent
            else -> theme.coreCoolColor
        },
        label = "cool_core_color"
    )

    val coreButtonScale by animateFloatAsState(
        targetValue = when {
            reducedMotion -> 1f
            status == AssistantStatus.LISTENING -> 1.05f + (smoothedRms * 0.08f)
            status == AssistantStatus.SPEAKING -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 320f),
        label = "button_scale"
    )

    val buttonShape: Shape = when (activeStyle) {
        CoreGeometryStyle.CYBER_CRYSTAL,
        CoreGeometryStyle.CRIMSON_TURBINE -> CutCornerShape(22.dp)
        CoreGeometryStyle.HOLOGRAPHIC_PRISM,
        CoreGeometryStyle.EMERALD_LOTUS -> RoundedCornerShape(26.dp)
        else -> CircleShape
    }

    Box(
        modifier = modifier
            .widthIn(min = minSize, max = maxSize)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            when (activeStyle) {
                CoreGeometryStyle.ORBITAL_HUD -> drawOrbitalHudCore(
                    center, maxRadius, slowOrbit, counterOrbit, fastScan, wavePhase, breathe, smoothedRms, status, warmColor, coolColor, theme
                )
                CoreGeometryStyle.MONOCHROME_WAVE -> drawMonochromeWaveCore(
                    center, maxRadius, slowOrbit, wavePhase, breathe, smoothedRms, warmColor, coolColor
                )
                CoreGeometryStyle.CYBER_CRYSTAL -> drawCyberCrystalCore(
                    center, maxRadius, slowOrbit, counterOrbit, wavePhase, smoothedRms, warmColor, coolColor
                )
                CoreGeometryStyle.ROYAL_CROWN_ORB -> drawRoyalCrownOrbCore(
                    center, maxRadius, slowOrbit, counterOrbit, breathe, smoothedRms, warmColor, coolColor
                )
                CoreGeometryStyle.HOLOGRAPHIC_PRISM -> drawHolographicPrismCore(
                    center, maxRadius, slowOrbit, counterOrbit, wavePhase, smoothedRms, warmColor, coolColor, theme.tertiaryAccent
                )
                CoreGeometryStyle.CRIMSON_TURBINE -> drawCrimsonTurbineCore(
                    center, maxRadius, slowOrbit, fastScan, smoothedRms, status, warmColor, coolColor
                )
                CoreGeometryStyle.EMERALD_LOTUS -> drawEmeraldLotusCore(
                    center, maxRadius, slowOrbit, counterOrbit, breathe, smoothedRms, warmColor, coolColor
                )
                CoreGeometryStyle.AURORA_RIBBON -> drawAuroraRibbonCore(
                    center, maxRadius, wavePhase, breathe, smoothedRms, warmColor, coolColor, theme.tertiaryAccent
                )
                CoreGeometryStyle.COSMIC_CONSTELLATION -> drawCosmicConstellationCore(
                    center, maxRadius, slowOrbit, counterOrbit, wavePhase, smoothedRms, warmColor, coolColor, theme.tertiaryAccent
                )
            }
        }

        // Central interactive microphone core button
        val interactionSource = remember { MutableInteractionSource() }
        val micContentDesc = when (status) {
            AssistantStatus.LISTENING, AssistantStatus.SPEAKING, AssistantStatus.THINKING ->
                stringResource(R.string.voice_stop_content_desc)
            else -> stringResource(R.string.voice_mic_content_desc)
        }

        Box(
            modifier = Modifier
                .size(buttonSize)
                .scale(coreButtonScale)
                .clip(buttonShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            theme.surfaceElevated.copy(alpha = 0.96f),
                            theme.surfacePrimary,
                            theme.voidBackground
                        )
                    )
                )
                .border(
                    width = if (activeStyle == CoreGeometryStyle.ROYAL_CROWN_ORB) 2.6.dp else 2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(warmColor, coolColor, theme.tertiaryAccent)
                    ),
                    shape = buttonShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = coolColor),
                    onClick = onMicClick
                )
                .testTag("central_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            val centerIcon = when (status) {
                AssistantStatus.LISTENING -> Icons.Rounded.GraphicEq
                AssistantStatus.THINKING -> Icons.Rounded.AutoAwesome
                AssistantStatus.SPEAKING -> Icons.Rounded.Stop
                AssistantStatus.STANDBY, AssistantStatus.ERROR -> Icons.Rounded.Mic
            }

            Icon(
                imageVector = centerIcon,
                contentDescription = micContentDesc,
                tint = if (status == AssistantStatus.ERROR) theme.errorColor else theme.textPrimary,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}

private fun DrawScope.drawOrbitalHudCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    fastScan: Float,
    wavePhase: Float,
    breathe: Float,
    smoothedRms: Float,
    status: AssistantStatus,
    warmColor: Color,
    coolColor: Color,
    theme: KhizrThemeSpec
) {
    val haloRadius = maxRadius * (0.94f + smoothedRms * 0.06f) * breathe.coerceAtMost(1.03f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(warmColor.copy(alpha = 0.24f + smoothedRms * 0.12f), Color.Transparent),
            center = Offset(center.x - maxRadius * 0.26f, center.y),
            radius = haloRadius * 0.85f
        ),
        radius = haloRadius * 0.85f,
        center = Offset(center.x - maxRadius * 0.22f, center.y)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(coolColor.copy(alpha = 0.24f + smoothedRms * 0.12f), Color.Transparent),
            center = Offset(center.x + maxRadius * 0.26f, center.y),
            radius = haloRadius * 0.85f
        ),
        radius = haloRadius * 0.85f,
        center = Offset(center.x + maxRadius * 0.22f, center.y)
    )

    val outerRingRadius = maxRadius * 0.90f
    val tickCount = 60
    for (i in 0 until tickCount) {
        val deg = (i * (360f / tickCount) + slowOrbit * 0.25f) % 360f
        val angleRad = deg * (PI / 180.0)
        val isMajor = i % 5 == 0
        val innerR = outerRingRadius - if (isMajor) 9.dp.toPx() else 4.5.dp.toPx()
        val start = Offset(center.x + (innerR * cos(angleRad)).toFloat(), center.y + (innerR * sin(angleRad)).toFloat())
        val end = Offset(center.x + (outerRingRadius * cos(angleRad)).toFloat(), center.y + (outerRingRadius * sin(angleRad)).toFloat())
        val tickTint = if (cos(angleRad) < 0) warmColor else coolColor
        drawLine(
            color = tickTint.copy(alpha = if (isMajor) 0.68f else 0.26f),
            start = start,
            end = end,
            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    val arcOuterRadius = maxRadius * 0.79f
    val arcOuterTopLeft = Offset(center.x - arcOuterRadius, center.y - arcOuterRadius)
    val arcOuterSize = Size(arcOuterRadius * 2f, arcOuterRadius * 2f)
    rotate(degrees = slowOrbit, pivot = center) {
        drawArc(
            brush = Brush.sweepGradient(colors = listOf(warmColor, theme.secondaryAccent, warmColor)),
            startAngle = 105f,
            sweepAngle = 145f,
            useCenter = false,
            topLeft = arcOuterTopLeft,
            size = arcOuterSize,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.sweepGradient(colors = listOf(coolColor, theme.tertiaryAccent, coolColor)),
            startAngle = 285f,
            sweepAngle = 145f,
            useCenter = false,
            topLeft = arcOuterTopLeft,
            size = arcOuterSize,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    val arcMidRadius = maxRadius * 0.68f
    val arcMidTopLeft = Offset(center.x - arcMidRadius, center.y - arcMidRadius)
    val arcMidSize = Size(arcMidRadius * 2f, arcMidRadius * 2f)
    val midSpeedRotation = if (status == AssistantStatus.THINKING) fastScan else counterOrbit
    rotate(degrees = midSpeedRotation, pivot = center) {
        listOf(25f to 75f, 205f to 75f).forEachIndexed { idx, (startDeg, sweepDeg) ->
            drawArc(
                color = (if (idx == 0) coolColor else warmColor).copy(alpha = 0.72f),
                startAngle = startDeg,
                sweepAngle = sweepDeg,
                useCenter = false,
                topLeft = arcMidTopLeft,
                size = arcMidSize,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    val barCount = 40
    val barBaseRadius = maxRadius * 0.50f
    val maxBarLength = maxRadius * 0.15f
    for (i in 0 until barCount) {
        val angle = (i * (360f / barCount)) * (PI / 180.0)
        val harmonic = (sin(wavePhase * 2f + i * 0.65f) * 0.55f + cos(wavePhase * 3f - i * 0.35f) * 0.45f)
            .let { (it + 1f) * 0.5f }
        val energy = when (status) {
            AssistantStatus.LISTENING -> (0.25f + harmonic * 0.75f) * smoothedRms
            AssistantStatus.SPEAKING -> (0.22f + harmonic * 0.78f) * 0.78f
            AssistantStatus.THINKING -> (0.18f + harmonic * 0.55f) * 0.65f
            AssistantStatus.STANDBY -> (0.08f + harmonic * 0.22f) * breathe
            AssistantStatus.ERROR -> 0.16f
        }
        val barLen = 3.dp.toPx() + maxBarLength * energy
        val start = Offset(center.x + (barBaseRadius * cos(angle)).toFloat(), center.y + (barBaseRadius * sin(angle)).toFloat())
        val end = Offset(center.x + ((barBaseRadius + barLen) * cos(angle)).toFloat(), center.y + ((barBaseRadius + barLen) * sin(angle)).toFloat())
        val barColor = if (cos(angle) < 0) warmColor else coolColor
        drawLine(
            color = barColor.copy(alpha = (0.38f + energy * 0.62f).coerceIn(0.28f, 1f)),
            start = start,
            end = end,
            strokeWidth = 2.3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    drawCircle(
        brush = Brush.horizontalGradient(colors = listOf(warmColor.copy(alpha = 0.75f), coolColor.copy(alpha = 0.75f))),
        radius = maxRadius * 0.46f,
        center = center,
        style = Stroke(width = 1.8.dp.toPx())
    )
}

private fun DrawScope.drawMonochromeWaveCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    wavePhase: Float,
    breathe: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(coolColor.copy(alpha = 0.16f + smoothedRms * 0.10f), Color.Transparent)),
        radius = maxRadius * 0.92f,
        center = center
    )
    listOf(0.56f, 0.70f, 0.84f).forEachIndexed { idx, factor ->
        val waveDelta = sin(wavePhase + idx * 1.4f) * (0.025f * smoothedRms)
        val r = maxRadius * (factor + waveDelta) * breathe.coerceIn(0.96f, 1.03f)
        drawCircle(
            color = (if (idx % 2 == 0) coolColor else warmColor).copy(alpha = 0.55f - idx * 0.12f),
            radius = r,
            center = center,
            style = Stroke(width = (2.2f - idx * 0.4f).dp.toPx())
        )
    }
    // Single minimal silver orbital satellite
    val satAngle = slowOrbit * (PI / 180.0)
    val satR = maxRadius * 0.84f
    val satPos = Offset(center.x + (satR * cos(satAngle)).toFloat(), center.y + (satR * sin(satAngle)).toFloat())
    drawCircle(color = coolColor, radius = 4.dp.toPx(), center = satPos)
    drawCircle(color = coolColor.copy(alpha = 0.28f), radius = 9.dp.toPx(), center = satPos)
}

private fun DrawScope.drawCyberCrystalCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    wavePhase: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(warmColor.copy(alpha = 0.26f + smoothedRms * 0.15f), Color.Transparent)),
        radius = maxRadius * 0.92f,
        center = center
    )
    // Outer rotating octagon
    rotate(slowOrbit, pivot = center) {
        drawPolygon(center, maxRadius * 0.88f, sides = 8, color = warmColor.copy(alpha = 0.75f), strokePx = 2.4.dp.toPx())
    }
    // Counter-rotating diamond crystal lattice
    rotate(counterOrbit, pivot = center) {
        drawPolygon(center, maxRadius * (0.74f + smoothedRms * 0.05f), sides = 4, color = coolColor.copy(alpha = 0.88f), strokePx = 2.6.dp.toPx())
        drawPolygon(center, maxRadius * 0.62f, sides = 4, rotationOffsetDeg = 45f, color = warmColor.copy(alpha = 0.65f), strokePx = 1.8.dp.toPx())
    }
    // Vertex crystal nodes
    val nodeCount = 8
    val nodeR = maxRadius * 0.74f
    for (i in 0 until nodeCount) {
        val a = ((i * 360f / nodeCount) + slowOrbit) * (PI / 180.0)
        val p = Offset(center.x + (nodeR * cos(a)).toFloat(), center.y + (nodeR * sin(a)).toFloat())
        val pulse = 3.dp.toPx() + (2.dp.toPx() * ((sin(wavePhase + i) + 1f) * 0.5f) * smoothedRms)
        drawCircle(color = if (i % 2 == 0) coolColor else warmColor, radius = pulse, center = p)
    }
}

private fun DrawScope.drawRoyalCrownOrbCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    breathe: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(warmColor.copy(alpha = 0.28f + smoothedRms * 0.14f), Color.Transparent)),
        radius = maxRadius * 0.94f,
        center = center
    )
    // 12 imperial sunburst crown rays
    val rayCount = 12
    rotate(slowOrbit * 0.5f, pivot = center) {
        for (i in 0 until rayCount) {
            val angle = (i * (360f / rayCount)) * (PI / 180.0)
            val inner = maxRadius * 0.54f
            val outer = maxRadius * (0.86f + if (i % 2 == 0) 0.05f else -0.02f) * breathe.coerceAtMost(1.03f)
            drawLine(
                color = if (i % 2 == 0) warmColor else coolColor.copy(alpha = 0.78f),
                start = Offset(center.x + (inner * cos(angle)).toFloat(), center.y + (inner * sin(angle)).toFloat()),
                end = Offset(center.x + (outer * cos(angle)).toFloat(), center.y + (outer * sin(angle)).toFloat()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
    // Ornate scalloped filigree squares
    rotate(slowOrbit * 0.25f, pivot = center) {
        drawPolygon(center, maxRadius * 0.76f, sides = 12, color = warmColor.copy(alpha = 0.7f), strokePx = 1.8.dp.toPx())
    }
    rotate(counterOrbit * 0.35f, pivot = center) {
        drawPolygon(center, maxRadius * 0.64f, sides = 6, color = warmColor.copy(alpha = 0.9f), strokePx = 2.4.dp.toPx())
    }
    drawCircle(color = warmColor, radius = maxRadius * 0.50f, center = center, style = Stroke(width = 1.6.dp.toPx()))
}

private fun DrawScope.drawHolographicPrismCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    wavePhase: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color,
    tertiary: Color
) {
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                coolColor.copy(alpha = 0.22f),
                warmColor.copy(alpha = 0.22f),
                tertiary.copy(alpha = 0.22f),
                coolColor.copy(alpha = 0.22f)
            )
        ),
        radius = maxRadius * (0.86f + smoothedRms * 0.08f),
        center = center,
        style = Stroke(width = 14.dp.toPx())
    )
    rotate(slowOrbit, pivot = center) {
        drawPolygon(center, maxRadius * 0.84f, sides = 6, color = coolColor.copy(alpha = 0.85f), strokePx = 2.2.dp.toPx())
        drawPolygon(center, maxRadius * 0.72f, sides = 3, color = warmColor.copy(alpha = 0.80f), strokePx = 2.0.dp.toPx())
    }
    rotate(counterOrbit, pivot = center) {
        drawPolygon(center, maxRadius * (0.72f + sin(wavePhase) * 0.03f), sides = 3, rotationOffsetDeg = 180f, color = tertiary.copy(alpha = 0.85f), strokePx = 2.0.dp.toPx())
    }
}

private fun DrawScope.drawCrimsonTurbineCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    fastScan: Float,
    smoothedRms: Float,
    status: AssistantStatus,
    warmColor: Color,
    coolColor: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(coolColor.copy(alpha = 0.28f + smoothedRms * 0.16f), Color.Transparent)),
        radius = maxRadius * 0.92f,
        center = center
    )
    // Heavy tactical reticle ring
    val arcR = maxRadius * 0.86f
    val arcTL = Offset(center.x - arcR, center.y - arcR)
    val arcSz = Size(arcR * 2f, arcR * 2f)
    rotate(if (status == AssistantStatus.LISTENING || status == AssistantStatus.THINKING) fastScan else slowOrbit, pivot = center) {
        for (k in 0 until 4) {
            drawArc(
                color = if (k % 2 == 0) coolColor else warmColor,
                startAngle = k * 90f + 12f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = arcTL,
                size = arcSz,
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Butt)
            )
        }
    }
    // 6 angular turbine blades
    val bladeCount = 6
    rotate(-slowOrbit * 1.4f, pivot = center) {
        for (i in 0 until bladeCount) {
            val a1 = (i * 60f) * (PI / 180.0)
            val a2 = (i * 60f + 24f) * (PI / 180.0)
            val rIn = maxRadius * 0.50f
            val rOut = maxRadius * (0.76f + smoothedRms * 0.06f)
            drawLine(
                color = coolColor.copy(alpha = 0.85f),
                start = Offset(center.x + (rIn * cos(a1)).toFloat(), center.y + (rIn * sin(a1)).toFloat()),
                end = Offset(center.x + (rOut * cos(a2)).toFloat(), center.y + (rOut * sin(a2)).toFloat()),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Square
            )
        }
    }
}

private fun DrawScope.drawEmeraldLotusCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    breathe: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(coolColor.copy(alpha = 0.22f + smoothedRms * 0.14f), Color.Transparent)),
        radius = maxRadius * 0.92f,
        center = center
    )
    // Biometric outer hexagon & organic petals
    rotate(slowOrbit * 0.4f, pivot = center) {
        drawPolygon(center, maxRadius * 0.86f, sides = 6, color = coolColor.copy(alpha = 0.65f), strokePx = 2.dp.toPx())
    }
    rotate(counterOrbit * 0.5f, pivot = center) {
        val petalCount = 8
        for (i in 0 until petalCount) {
            val a = (i * (360f / petalCount)) * (PI / 180.0)
            val r = maxRadius * 0.68f * breathe.coerceAtMost(1.04f)
            val pCenter = Offset(center.x + (r * 0.28f * cos(a)).toFloat(), center.y + (r * 0.28f * sin(a)).toFloat())
            drawCircle(
                color = (if (i % 2 == 0) coolColor else warmColor).copy(alpha = 0.45f),
                radius = maxRadius * 0.44f,
                center = pCenter,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawAuroraRibbonCore(
    center: Offset,
    maxRadius: Float,
    wavePhase: Float,
    breathe: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color,
    tertiary: Color
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                coolColor.copy(alpha = 0.24f + smoothedRms * 0.12f),
                warmColor.copy(alpha = 0.14f),
                Color.Transparent
            )
        ),
        radius = maxRadius * 0.95f * breathe.coerceAtMost(1.03f),
        center = center
    )
    // 3 organic flowing aurora wave loops
    listOf(
        Triple(0.84f, coolColor, 0f),
        Triple(0.74f, warmColor, 1.8f),
        Triple(0.64f, tertiary, 3.6f)
    ).forEach { (baseFactor, color, phaseOffset) ->
        val path = Path()
        val steps = 64
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * (2f * PI).toFloat()
            val wobble = sin(theta * 3f + wavePhase + phaseOffset) * (0.045f + smoothedRms * 0.045f)
            val r = maxRadius * (baseFactor + wobble)
            val x = center.x + r * cos(theta)
            val y = center.y + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(
            path = path,
            color = color.copy(alpha = 0.72f),
            style = Stroke(width = 2.4.dp.toPx())
        )
    }
}

private fun DrawScope.drawCosmicConstellationCore(
    center: Offset,
    maxRadius: Float,
    slowOrbit: Float,
    counterOrbit: Float,
    wavePhase: Float,
    smoothedRms: Float,
    warmColor: Color,
    coolColor: Color,
    tertiary: Color
) {
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(tertiary.copy(alpha = 0.24f + smoothedRms * 0.12f), Color.Transparent)),
        radius = maxRadius * 0.94f,
        center = center
    )
    // Tilted planetary orbital ellipses
    listOf(28f to coolColor, -32f to warmColor, 88f to tertiary).forEachIndexed { idx, (tilt, color) ->
        rotate(tilt + if (idx % 2 == 0) slowOrbit * 0.3f else counterOrbit * 0.25f, pivot = center) {
            val rx = maxRadius * 0.88f
            val ry = maxRadius * 0.42f
            drawOval(
                color = color.copy(alpha = 0.52f),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
    // Star constellation points connected along outer orbit
    val stars = (0 until 7).map { i ->
        val angle = ((i * (360f / 7f)) + slowOrbit) * (PI / 180.0)
        val r = maxRadius * (0.66f + (i % 2) * 0.16f)
        Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
    }
    stars.forEachIndexed { i, pos ->
        val next = stars[(i + 1) % stars.size]
        drawLine(
            color = coolColor.copy(alpha = 0.32f),
            start = pos,
            end = next,
            strokeWidth = 1.dp.toPx()
        )
        val starR = (2.8f + ((sin(wavePhase + i) + 1f) * 1.1f)).dp.toPx()
        drawCircle(color = if (i % 2 == 0) warmColor else coolColor, radius = starR, center = pos)
    }
}

private fun DrawScope.drawPolygon(
    center: Offset,
    radius: Float,
    sides: Int,
    rotationOffsetDeg: Float = 0f,
    color: Color,
    strokePx: Float
) {
    val path = Path()
    for (i in 0 until sides) {
        val deg = (i * (360f / sides)) + rotationOffsetDeg
        val rad = deg * (PI / 180.0)
        val x = center.x + (radius * cos(rad)).toFloat()
        val y = center.y + (radius * sin(rad)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color, style = Stroke(width = strokePx))
}
