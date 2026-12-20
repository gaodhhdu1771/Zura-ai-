package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature luminous AI Orb with concentric pulsing energy rings, rotating orbital arcs,
 * and state-driven intensity for idle, listening, speaking, or character arrival.
 */
@Composable
fun JaraOrb(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    isPulsingFast: Boolean = false,
    ringCount: Int = 3
) {
    val transition = rememberInfiniteTransition(label = "jara_orb")
    val pulseSpeed = if (isPulsingFast) 1100 else 2400
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = if (isPulsingFast) 1.14f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseSpeed, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPulsingFast) 4200 else 10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPulsingFast) 1800 else 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_wave"
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.minDimension * 0.24f).coerceAtLeast(1f)
            val auraRadius = (size.minDimension * 0.52f * pulse).coerceAtLeast(1f)
            val coreRadius = (baseRadius * pulse).coerceAtLeast(1f)
            val coreGradRadius = (baseRadius * 1.55f * pulse).coerceAtLeast(1f)

            // Ambient outer aura glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.42f),
                        secondaryColor.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = center
            )

            // Concentric expanding energy rings
            for (i in 0 until ringCount) {
                val progress = (wavePhase + i.toFloat() / ringCount) % 1f
                val r = (baseRadius + progress * (size.minDimension * 0.24f)).coerceAtLeast(1f)
                val alpha = (1f - progress) * if (isPulsingFast) 0.55f else 0.30f
                drawCircle(
                    color = if (i % 2 == 0) primaryColor.copy(alpha = alpha) else secondaryColor.copy(alpha = alpha),
                    radius = r,
                    center = center,
                    style = Stroke(width = 2.2f)
                )
            }

            // Rotating orbital light arcs
            rotate(degrees = rotation, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, primaryColor, Color.White, secondaryColor, Color.Transparent),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 220f,
                    useCenter = false,
                    topLeft = Offset(center.x - baseRadius * 1.48f, center.y - baseRadius * 1.48f),
                    size = androidx.compose.ui.geometry.Size(baseRadius * 2.96f, baseRadius * 2.96f),
                    style = Stroke(width = 4.5f)
                )
            }

            rotate(degrees = -rotation * 1.3f, pivot = center) {
                val orbitR = baseRadius * 1.72f
                val dotAngle = (rotation * 0.8f) * PI / 180.0
                val dotOffset = Offset(
                    x = center.x + (cos(dotAngle) * orbitR).toFloat(),
                    y = center.y + (sin(dotAngle) * orbitR).toFloat()
                )
                drawCircle(
                    color = primaryColor.copy(alpha = 0.85f),
                    radius = 5.5f,
                    center = dotOffset
                )
            }

            // Luminous inner sphere core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f),
                        primaryColor.copy(alpha = 0.92f),
                        secondaryColor.copy(alpha = 0.82f)
                    ),
                    center = Offset(center.x - baseRadius * 0.28f, center.y - baseRadius * 0.28f),
                    radius = coreGradRadius
                ),
                radius = coreRadius,
                center = center
            )

            // Crisp specular rim
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 2.0f)
            )
        }
    }
}
