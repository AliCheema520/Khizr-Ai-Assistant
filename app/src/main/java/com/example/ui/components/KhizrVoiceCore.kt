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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssistantStatus
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Futuristic JARVIS-inspired circular glowing cyan voice core with multi-ring orbital HUD,
 * live RMS audio-reactive radial equalizer bars, and a large central microphone button.
 */
@Composable
fun KhizrVoiceCore(
    status: AssistantStatus,
    rmsLevel: Float,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "khizr_core_anim")

    val slowOrbit by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_orbit"
    )

    val counterOrbit by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counter_orbit"
    )

    val fastScan by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_scan"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING -> rmsLevel.coerceIn(0.15f, 1f)
            AssistantStatus.SPEAKING -> 0.62f
            AssistantStatus.THINKING -> 0.45f
            AssistantStatus.STANDBY -> 0.08f
            AssistantStatus.ERROR -> 0.12f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "smoothed_rms"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.STANDBY -> ElectricCyan
            AssistantStatus.LISTENING -> PulseEmerald
            AssistantStatus.THINKING -> IceCyan
            AssistantStatus.SPEAKING -> ElectricCyan
            AssistantStatus.ERROR -> AlertCoral
        },
        label = "primary_glow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING -> ElectricCyan
            AssistantStatus.SPEAKING -> ArcBlue
            AssistantStatus.ERROR -> AlertCoral.copy(alpha = 0.7f)
            else -> ArcBlue
        },
        label = "secondary_glow"
    )

    val coreButtonScale by animateFloatAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING -> 1.06f + (smoothedRms * 0.08f)
            AssistantStatus.SPEAKING -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 320f),
        label = "button_scale"
    )

    Box(
        modifier = modifier
            .widthIn(min = 240.dp, max = 310.dp)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // 1. Ambient outer glow bloom
            val haloRadius = maxRadius * (0.94f + smoothedRms * 0.06f) * breathe.coerceAtMost(1.03f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.24f + smoothedRms * 0.14f),
                        secondaryGlow.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = center
            )

            // 2. Outer calibrated telemetry tick ring
            val outerRingRadius = maxRadius * 0.89f
            val tickCount = 60
            for (i in 0 until tickCount) {
                val angleRad = (i * (360f / tickCount) + slowOrbit * 0.25f) * (PI / 180.0)
                val isMajor = i % 5 == 0
                val innerR = outerRingRadius - if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                val start = Offset(
                    x = center.x + (innerR * cos(angleRad)).toFloat(),
                    y = center.y + (innerR * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (outerRingRadius * cos(angleRad)).toFloat(),
                    y = center.y + (outerRingRadius * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = primaryGlow.copy(alpha = if (isMajor) 0.55f else 0.20f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 3. Outer segmented holographic arcs (clockwise)
            val arcOuterRadius = maxRadius * 0.78f
            val arcOuterTopLeft = Offset(center.x - arcOuterRadius, center.y - arcOuterRadius)
            val arcOuterSize = Size(arcOuterRadius * 2f, arcOuterRadius * 2f)
            rotate(degrees = slowOrbit, pivot = center) {
                listOf(0f to 62f, 115f to 48f, 200f to 75f, 305f to 36f).forEach { (startDeg, sweepDeg) ->
                    drawArc(
                        color = primaryGlow.copy(alpha = 0.72f),
                        startAngle = startDeg,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = arcOuterTopLeft,
                        size = arcOuterSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // 4. Counter-rotating inner orbital bracket ring
            val arcMidRadius = maxRadius * 0.67f
            val arcMidTopLeft = Offset(center.x - arcMidRadius, center.y - arcMidRadius)
            val arcMidSize = Size(arcMidRadius * 2f, arcMidRadius * 2f)
            val midSpeedRotation = if (status == AssistantStatus.THINKING) fastScan else counterOrbit
            rotate(degrees = midSpeedRotation, pivot = center) {
                listOf(20f to 85f, 145f to 70f, 260f to 65f).forEach { (startDeg, sweepDeg) ->
                    drawArc(
                        color = secondaryGlow.copy(alpha = 0.62f),
                        startAngle = startDeg,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = arcMidTopLeft,
                        size = arcMidSize,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // 5. Audio-reactive circular voice spectrum bars
            val barCount = 40
            val barBaseRadius = maxRadius * 0.49f
            val maxBarLength = maxRadius * 0.16f
            for (i in 0 until barCount) {
                val angle = (i * (360f / barCount)) * (PI / 180.0)
                val harmonic = (
                    sin(wavePhase * 2f + i * 0.65f) * 0.55f +
                        cos(wavePhase * 3f - i * 0.35f) * 0.45f
                    ).let { (it + 1f) * 0.5f }

                val energy = when (status) {
                    AssistantStatus.LISTENING -> (0.25f + harmonic * 0.75f) * smoothedRms
                    AssistantStatus.SPEAKING -> (0.22f + harmonic * 0.78f) * 0.78f
                    AssistantStatus.THINKING -> (0.18f + harmonic * 0.55f) * 0.65f
                    AssistantStatus.STANDBY -> (0.08f + harmonic * 0.22f) * breathe
                    AssistantStatus.ERROR -> 0.16f
                }

                val barLen = (3.dp.toPx() + maxBarLength * energy)
                val start = Offset(
                    x = center.x + (barBaseRadius * cos(angle)).toFloat(),
                    y = center.y + (barBaseRadius * sin(angle)).toFloat()
                )
                val end = Offset(
                    x = center.x + ((barBaseRadius + barLen) * cos(angle)).toFloat(),
                    y = center.y + ((barBaseRadius + barLen) * sin(angle)).toFloat()
                )
                drawLine(
                    color = primaryGlow.copy(alpha = (0.35f + energy * 0.65f).coerceIn(0.25f, 1f)),
                    start = start,
                    end = end,
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 6. Crisp inner containment ring framing the microphone core
            drawCircle(
                color = primaryGlow.copy(alpha = 0.55f),
                radius = maxRadius * 0.45f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Large central interactive microphone button (92dp — effortless touch target)
        val interactionSource = remember { MutableInteractionSource() }
        val micContentDesc = when (status) {
            AssistantStatus.LISTENING, AssistantStatus.SPEAKING, AssistantStatus.THINKING ->
                stringResource(R.string.voice_stop_content_desc)
            else -> stringResource(R.string.voice_mic_content_desc)
        }

        Box(
            modifier = Modifier
                .size(96.dp)
                .scale(coreButtonScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.28f),
                            GlassNavy,
                            DeepNavy
                        )
                    )
                )
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(IceCyan, primaryGlow, secondaryGlow)
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = IceCyan),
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
                tint = if (status == AssistantStatus.ERROR) AlertCoral else IceCyan,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}
