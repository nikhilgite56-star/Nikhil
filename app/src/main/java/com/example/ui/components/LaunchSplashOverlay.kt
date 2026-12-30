package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanCore
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianVoid

@Composable
fun LaunchSplashOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "splashTransition")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "splashSpin",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splashPulse",
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(320)),
        exit = fadeOut(tween(420)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.22f),
                            ObsidianVoid,
                        ),
                        radius = 1200f,
                    )
                )
                .testTag("launch_splash_overlay")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(124.dp)) {
                    Canvas(modifier = Modifier.size(124.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    CyanCore.copy(alpha = 0.35f * pulse),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                        val arcR = r * 0.78f
                        drawArc(
                            color = CyanCore,
                            startAngle = spin,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcR, center.y - arcR),
                            size = Size(arcR * 2f, arcR * 2f),
                            style = Stroke(width = 5f, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = ElectricBlue,
                            startAngle = spin + 180f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcR, center.y - arcR),
                            size = Size(arcR * 2f, arcR * 2f),
                            style = Stroke(width = 5f, cap = StrokeCap.Round),
                        )
                        drawCircle(
                            color = CyanCore.copy(alpha = 0.85f),
                            radius = r * 0.34f * pulse,
                            center = center,
                            style = Stroke(width = 3f),
                        )
                    }
                    Text(
                        text = "J",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = CyanCore,
                    )
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    text = "JARVIS OFFLINE",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CyanCore.copy(alpha = 0.48f)),
                ) {
                    Text(
                        text = stringResource(R.string.creator_credit),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CyanCore,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Tap anywhere to continue",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
