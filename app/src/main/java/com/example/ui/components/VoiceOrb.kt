package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.OrbState
import com.example.ui.theme.CyanCore
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VoiceOrb(
    state: OrbState,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 188.dp,
) {
    val primaryColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> CyanCore
            OrbState.VERIFYING -> Color(0xFFF59E0B)
            OrbState.LISTENING -> CyanCore
            OrbState.THINKING -> ElectricBlue
            OrbState.SPEAKING -> StatusEmerald
            OrbState.ERROR -> StatusCoral
        },
        animationSpec = tween(320),
        label = "orbPrimaryColor",
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> ElectricBlue
            OrbState.VERIFYING -> CyanCore
            OrbState.LISTENING -> Color(0xFF38F9D7)
            OrbState.THINKING -> CyanCore
            OrbState.SPEAKING -> CyanCore
            OrbState.ERROR -> Color(0xFFF97316)
        },
        animationSpec = tween(320),
        label = "orbSecondaryColor",
    )

    val infinite = rememberInfiniteTransition(label = "orbInfinite")
    val outerAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == OrbState.THINKING) 2600 else 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "outerAngle",
    )
    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == OrbState.THINKING) 1900 else 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "innerAngle",
    )
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == OrbState.LISTENING) 750 else 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )

    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "smoothAmp",
    )

    val pulseBoost = when (state) {
        OrbState.VERIFYING -> 0.07f * breathe + 0.14f * smoothAmp
        OrbState.LISTENING -> 0.08f * breathe + 0.14f * smoothAmp
        OrbState.THINKING -> 0.06f * breathe
        OrbState.SPEAKING -> 0.09f * breathe
        OrbState.IDLE -> 0.035f * breathe
        OrbState.ERROR -> 0.03f * breathe
    }

    val stateDesc = when (state) {
        OrbState.IDLE -> "Jarvis orb standby. Tap to start listening"
        OrbState.VERIFYING -> "Verifying speaker voice. Tap to cancel"
        OrbState.LISTENING -> "Jarvis is listening. Tap to stop"
        OrbState.THINKING -> "Jarvis is processing command"
        OrbState.SPEAKING -> "Jarvis is speaking. Tap to interrupt"
        OrbState.ERROR -> "Jarvis attention needed. Tap to retry listening"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize)
            .testTag("voice_orb_button")
            .semantics { contentDescription = stateDesc }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Canvas(modifier = Modifier.size(orbSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Ambient radial glow bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f + pulseBoost * 0.6f),
                        secondaryColor.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxR * (0.98f + pulseBoost * 0.3f).coerceAtMost(1f),
                ),
                radius = maxR,
                center = center,
            )

            // Outer telemetry tick ring
            val tickRadius = maxR * 0.88f
            val tickCount = 36
            for (i in 0 until tickCount) {
                val rad = ((i * (360f / tickCount)) + outerAngle * 0.25f) * PI / 180.0
                val isMajor = i % 3 == 0
                val innerR = tickRadius - if (isMajor) maxR * 0.055f else maxR * 0.025f
                drawLine(
                    color = primaryColor.copy(alpha = if (isMajor) 0.55f else 0.2f),
                    start = Offset(
                        x = center.x + (cos(rad) * innerR).toFloat(),
                        y = center.y + (sin(rad) * innerR).toFloat(),
                    ),
                    end = Offset(
                        x = center.x + (cos(rad) * tickRadius).toFloat(),
                        y = center.y + (sin(rad) * tickRadius).toFloat(),
                    ),
                    strokeWidth = if (isMajor) 3f else 1.5f,
                    cap = StrokeCap.Round,
                )
            }

            // Outer rotating orbital arcs
            val outerArcR = maxR * 0.76f
            val outerTopLeft = Offset(center.x - outerArcR, center.y - outerArcR)
            val outerArcSize = Size(outerArcR * 2f, outerArcR * 2f)
            val arcSweeps = listOf(0f to 68f, 120f to 58f, 240f to 72f)
            arcSweeps.forEachIndexed { idx, (start, sweep) ->
                drawArc(
                    color = if (idx == 0) primaryColor.copy(alpha = 0.9f) else secondaryColor.copy(alpha = 0.65f),
                    startAngle = outerAngle + start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = outerTopLeft,
                    size = outerArcSize,
                    style = Stroke(width = 5f, cap = StrokeCap.Round),
                )
            }

            // Counter-rotating inner technical ring
            val midArcR = maxR * 0.60f + maxR * pulseBoost * 0.25f
            val midTopLeft = Offset(center.x - midArcR, center.y - midArcR)
            val midArcSize = Size(midArcR * 2f, midArcR * 2f)
            drawCircle(
                color = primaryColor.copy(alpha = 0.16f),
                radius = midArcR,
                center = center,
                style = Stroke(width = 1.5f),
            )
            listOf(15f to 90f, 195f to 90f).forEach { (start, sweep) ->
                drawArc(
                    color = primaryColor.copy(alpha = 0.78f),
                    startAngle = innerAngle + start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = midTopLeft,
                    size = midArcSize,
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
            }

            // Central energy sphere
            val coreR = maxR * (0.43f + pulseBoost * 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.42f),
                        secondaryColor.copy(alpha = 0.22f),
                        Color(0xFF0A1424).copy(alpha = 0.92f),
                    ),
                    center = Offset(center.x - coreR * 0.2f, center.y - coreR * 0.2f),
                    radius = coreR * 1.15f,
                ),
                radius = coreR,
                center = center,
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.85f),
                radius = coreR,
                center = center,
                style = Stroke(width = 3f),
            )
        }

        val icon = when (state) {
            OrbState.IDLE -> Icons.Rounded.Mic
            OrbState.VERIFYING -> Icons.Rounded.Shield
            OrbState.LISTENING -> Icons.Rounded.GraphicEq
            OrbState.THINKING -> Icons.Rounded.Psychology
            OrbState.SPEAKING -> Icons.Rounded.VolumeUp
            OrbState.ERROR -> Icons.Rounded.WarningAmber
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(34.dp),
        )
    }
}
