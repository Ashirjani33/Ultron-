package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.HudState
import com.example.data.model.TaskMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun UltronCoreVisualizer(
    hudState: HudState,
    taskMode: TaskMode,
    avatarModeFace: Boolean,
    onToggleAvatarMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ultron_hud_core")
    val spinFast by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (hudState) {
                    HudState.THINKING -> 2200
                    HudState.SPEAKING -> 3200
                    HudState.LISTENING -> 4200
                    else -> 9000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_fast"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (hudState == HudState.THINKING || hudState == HudState.SPEAKING) 550 else 1600
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val stateColor = when (hudState) {
        HudState.LISTENING -> Color(0xFF00FF88)
        HudState.THINKING -> Color(0xFFFFAA22)
        HudState.SPEAKING -> accent
        HudState.MUTED -> Color(0xFF67728C)
        else -> accent
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(192.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.avatar_toggle),
                    onClick = onToggleAvatarMode
                )
                .testTag("ultron_core_toggle"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(stateColor.copy(alpha = 0.28f * pulse), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = radius
                    )
                )

                // Outer orbital ticks
                for (i in 0 until 24) {
                    val deg = (i * 15f + spinFast * 0.25f) * (PI / 180.0)
                    val inner = radius - if (i % 3 == 0) 11.dp.toPx() else 6.dp.toPx()
                    val outer = radius - 2.dp.toPx()
                    drawLine(
                        color = stateColor.copy(alpha = if (i % 3 == 0) 0.7f else 0.25f),
                        start = Offset(cx + (inner * cos(deg)).toFloat(), cy + (inner * sin(deg)).toFloat()),
                        end = Offset(cx + (outer * cos(deg)).toFloat(), cy + (outer * sin(deg)).toFloat()),
                        strokeWidth = if (i % 3 == 0) 2.dp.toPx() else 1.dp.toPx()
                    )
                }

                // Rotating reactor arc 1
                drawArc(
                    color = stateColor,
                    startAngle = spinFast,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
                    size = Size(size.width - 28.dp.toPx(), size.height - 28.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx())
                )

                // Counter-rotating arc 2
                drawArc(
                    color = secondary.copy(alpha = 0.75f),
                    startAngle = -spinFast * 1.3f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(24.dp.toPx(), 24.dp.toPx()),
                    size = Size(size.width - 48.dp.toPx(), size.height - 48.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )

                if (!avatarModeFace) {
                    // Pure Reactor Core geometric rings
                    drawCircle(
                        color = stateColor.copy(alpha = 0.45f * pulse),
                        radius = radius * 0.48f,
                        style = Stroke(width = 4.dp.toPx())
                    )
                    drawCircle(
                        color = stateColor.copy(alpha = 0.85f * pulse),
                        radius = radius * 0.22f
                    )
                }
            }

            if (avatarModeFace) {
                Image(
                    painter = painterResource(id = R.drawable.ultron_avatar),
                    contentDescription = stringResource(R.string.ultron_avatar_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(126.dp)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = stateColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, stateColor.copy(alpha = 0.55f))
            ) {
                Text(
                    text = hudState.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = stateColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = taskMode.badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun NeuralWaveformBar(
    hudState: HudState,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val activeColor = when (hudState) {
        HudState.LISTENING -> Color(0xFF00FF88)
        HudState.THINKING -> Color(0xFFFFAA22)
        HudState.SPEAKING -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val barCount = 36
        val slotW = size.width / barCount
        val barW = (slotW * 0.55f).coerceAtLeast(2.dp.toPx())
        val isEnergetic = hudState == HudState.LISTENING || hudState == HudState.SPEAKING || hudState == HudState.THINKING

        for (i in 0 until barCount) {
            val norm = i.toFloat() / barCount.toFloat()
            val envelope = sin(norm * PI).toFloat().coerceAtLeast(0.15f)
            val amp = if (isEnergetic) {
                val wave = 0.5f + 0.5f * sin(phase * 2f + i * 0.55f)
                (0.22f + 0.78f * wave * envelope)
            } else {
                0.14f + 0.12f * sin(phase + i * 0.4f) * envelope
            }
            val barH = (size.height * amp).coerceAtLeast(4.dp.toPx())
            val x = i * slotW + (slotW - barW) / 2f
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
