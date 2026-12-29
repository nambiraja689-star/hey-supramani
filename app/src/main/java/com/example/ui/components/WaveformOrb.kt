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
import androidx.compose.foundation.shape.CircleShape
import com.example.ui.theme.SupramaniIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AssistantPhase
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PulseMint
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SpeakingAura
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WaveformOrb(
    phase: AssistantPhase,
    rmsAmplitude: Float,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "orb_transition")

    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    AssistantPhase.THINKING -> 2600
                    AssistantPhase.LISTENING -> 5200
                    AssistantPhase.SPEAKING -> 4200
                    else -> 14000
                },
                easing = LinearEasing,
            ),
        ),
        label = "orb_rotation",
    )

    val phaseWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    AssistantPhase.LISTENING, AssistantPhase.SPEAKING -> 1150
                    AssistantPhase.THINKING -> 900
                    else -> 2800
                },
                easing = LinearEasing,
            ),
        ),
        label = "orb_wave",
    )

    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_breathe",
    )

    val primaryColor by animateColorAsState(
        targetValue = when (phase) {
            AssistantPhase.IDLE -> RoyalBlue
            AssistantPhase.WAKE_LISTENING -> ElectricCyan
            AssistantPhase.LISTENING -> ElectricCyan
            AssistantPhase.THINKING -> SpeakingAura
            AssistantPhase.SPEAKING -> PulseMint
            AssistantPhase.AWAITING_CONFIRMATION -> CautionAmber
            AssistantPhase.ERROR -> AlertCoral
        },
        animationSpec = tween(260),
        label = "orb_primary_color",
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (phase) {
            AssistantPhase.SPEAKING -> ElectricCyan
            AssistantPhase.AWAITING_CONFIRMATION -> ElectricCyan
            AssistantPhase.ERROR -> CautionAmber
            else -> RoyalBlue
        },
        animationSpec = tween(260),
        label = "orb_secondary_color",
    )

    val smoothRms by animateFloatAsState(
        targetValue = rmsAmplitude.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "orb_rms",
    )

    val buttonScale by animateFloatAsState(
        targetValue = when (phase) {
            AssistantPhase.LISTENING -> 1.05f + smoothRms * 0.08f
            AssistantPhase.SPEAKING -> 1.04f
            AssistantPhase.THINKING -> 0.97f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f),
        label = "mic_scale",
    )

    val activeEnergy = when (phase) {
        AssistantPhase.LISTENING -> 0.42f + smoothRms * 0.58f
        AssistantPhase.SPEAKING -> 0.55f + 0.25f * sin(phaseWave * 2f).let { kotlin.math.abs(it) }
        AssistantPhase.THINKING -> 0.34f
        AssistantPhase.WAKE_LISTENING -> 0.20f + smoothRms * 0.35f
        AssistantPhase.AWAITING_CONFIRMATION -> 0.22f
        AssistantPhase.ERROR -> 0.18f
        AssistantPhase.IDLE -> 0.09f
    }

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Ambient radial energy halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.26f),
                        secondaryColor.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxR * breathe,
                ),
                radius = maxR,
                center = center,
            )

            // Outer telemetry ticks ring
            rotate(degrees = rotation * 0.35f, pivot = center) {
                val tickCount = 48
                val tickOuter = maxR * 0.95f
                for (i in 0 until tickCount) {
                    val angleRad = (i * (360f / tickCount)) * (PI / 180.0)
                    val isMajor = i % 4 == 0
                    val innerR = if (isMajor) tickOuter - 12.dp.toPx() else tickOuter - 6.dp.toPx()
                    val start = Offset(
                        x = center.x + (cos(angleRad) * innerR).toFloat(),
                        y = center.y + (sin(angleRad) * innerR).toFloat(),
                    )
                    val end = Offset(
                        x = center.x + (cos(angleRad) * tickOuter).toFloat(),
                        y = center.y + (sin(angleRad) * tickOuter).toFloat(),
                    )
                    drawLine(
                        color = if (isMajor) primaryColor.copy(alpha = 0.55f) else secondaryColor.copy(alpha = 0.25f),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Orbiting arc segments
            rotate(degrees = -rotation, pivot = center) {
                val arcRadius = maxR * 0.84f
                val arcRectTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                drawArc(
                    color = primaryColor.copy(alpha = 0.72f),
                    startAngle = 15f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = arcRectTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = secondaryColor.copy(alpha = 0.65f),
                    startAngle = 195f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = arcRectTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Dual animated harmonic circular waveform rings
            listOf(
                Triple(0.71f, 6f, primaryColor.copy(alpha = 0.90f)),
                Triple(0.63f, 8f, secondaryColor.copy(alpha = 0.68f)),
            ).forEachIndexed { layerIdx, (baseFraction, harmonics, waveColor) ->
                val path = Path()
                val steps = 120
                val baseRadius = maxR * baseFraction
                val ampPx = maxR * 0.085f * activeEnergy
                val dir = if (layerIdx == 0) 1f else -1f
                for (i in 0..steps) {
                    val theta = (i.toFloat() / steps) * (2f * PI).toFloat()
                    val wave = sin(theta * harmonics + phaseWave * dir * 2f) * 0.62f +
                        cos(theta * (harmonics - 2f) - phaseWave * dir) * 0.38f
                    val r = baseRadius + wave * ampPx
                    val px = center.x + cos(theta) * r
                    val py = center.y + sin(theta) * r
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(
                    path = path,
                    color = waveColor,
                    style = Stroke(
                        width = if (layerIdx == 0) 3.dp.toPx() else 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    ),
                )
            }

            // Static inner precision ring
            drawCircle(
                color = primaryColor.copy(alpha = 0.32f),
                radius = maxR * 0.49f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }

        // Central clickable microphone button (>= 48dp touch target)
        val interaction = remember { MutableInteractionSource() }
        val isStopAction = phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING
        Box(
            modifier = Modifier
                .scale(buttonScale)
                .size(104.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.32f),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                )
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(primaryColor, secondaryColor)),
                    shape = CircleShape,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = true, color = primaryColor),
                    onClick = onMicClick,
                )
                .testTag("central_mic_button"),
            contentAlignment = Alignment.Center,
        ) {
            val icon = when (phase) {
                AssistantPhase.LISTENING -> SupramaniIcons.Stop
                AssistantPhase.SPEAKING -> SupramaniIcons.VolumeUp
                AssistantPhase.THINKING -> SupramaniIcons.GraphicEq
                else -> SupramaniIcons.Mic
            }
            val desc = if (isStopAction) {
                stringResource(R.string.cd_stop_voice)
            } else {
                stringResource(R.string.cd_mic_orb)
            }
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = primaryColor,
                modifier = Modifier.size(42.dp),
            )
        }
    }
}
