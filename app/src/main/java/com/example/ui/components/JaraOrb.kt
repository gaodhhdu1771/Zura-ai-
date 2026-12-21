package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Upgraded volumetric luminous AI Orb with:
 * - Double-layer ambient bloom aura
 * - Multi-layer concentric expanding energy waves
 * - Dual counter-rotating orbital plasma arcs + dashed energy ring
 * - Orbiting luminous spark nodes with soft glow halos
 * - Reactive circular audio equalizer bars when listening/speaking/arriving
 * - Iridescent glass sphere core with crescent specular caustic highlight
 */
@Composable
fun JaraOrb(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    isPulsingFast: Boolean = false,
    audioLevel: Float = 0f,
    ringCount: Int = 4
) {
    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 75, easing = FastOutSlowInEasing),
        label = "orb_audio_level"
    )
    val transition = rememberInfiniteTransition(label = "jara_orb_pro")
    val pulseSpeed = if (isPulsingFast) 880 else 2200
    val pulse by transition.animateFloat(
        initialValue = 0.89f,
        targetValue = if (isPulsingFast) 1.15f else 1.05f,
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
            animation = tween(if (isPulsingFast) 3400 else 9500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )
    val counterRotation by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPulsingFast) 5200 else 13000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_counter_rotation"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPulsingFast) 1500 else 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_wave"
    )
    val eqPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPulsingFast) 900 else 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_eq"
    )

    val safeRings = ringCount.coerceIn(2, 6)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (minDim * 0.225f).coerceAtLeast(1f)
            val energyBoost = 1f + smoothAudio * 0.28f
            val coreRadius = (baseRadius * pulse * energyBoost).coerceAtLeast(1f)

            // 1. Wide volumetric outer bloom halo (pumps with voice!)
            val outerBloomRadius = (minDim * 0.56f * pulse * (1f + smoothAudio * 0.22f)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = (if (isPulsingFast) 0.42f else 0.28f) + smoothAudio * 0.22f),
                        secondaryColor.copy(alpha = (if (isPulsingFast) 0.24f else 0.14f) + smoothAudio * 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerBloomRadius
                ),
                radius = outerBloomRadius,
                center = center
            )

            // 2. Concentrated inner neon halo
            val innerBloomRadius = (baseRadius * 2.1f * pulse).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isPulsingFast) 0.34f else 0.20f),
                        primaryColor.copy(alpha = if (isPulsingFast) 0.52f else 0.34f),
                        secondaryColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = innerBloomRadius
                ),
                radius = innerBloomRadius,
                center = center
            )

            // 3. Multi-layer concentric expanding energy waves
            for (i in 0 until safeRings) {
                val progress = (wavePhase + i.toFloat() / safeRings) % 1f
                val waveRadius = (baseRadius * 1.05f + progress * (minDim * 0.27f)).coerceAtLeast(1f)
                val alpha = (1f - progress) * if (isPulsingFast) 0.62f else 0.34f
                val strokeWidth = ((1f - progress) * (if (isPulsingFast) 4.2f else 2.8f)).coerceAtLeast(0.8f)
                drawCircle(
                    color = if (i % 2 == 0) primaryColor.copy(alpha = alpha) else secondaryColor.copy(alpha = alpha),
                    radius = waveRadius,
                    center = center,
                    style = Stroke(width = strokeWidth)
                )
            }

            // 4. Reactive circular audio equalizer rays around the core
            val barCount = 36
            val eqInnerR = (coreRadius * 1.13f).coerceAtLeast(1f)
            val maxBarLen = if (isPulsingFast || smoothAudio > 0.05f) {
                minDim * (0.075f + smoothAudio * 0.11f)
            } else {
                minDim * 0.028f
            }
            for (i in 0 until barCount) {
                val angleRad = (i * (360f / barCount) + rotation * 0.22f) * PI / 180.0
                val harmonic = (sin(eqPhase * 2f + i * 0.65f) + 1f) * 0.5f
                val subHarmonic = (cos(eqPhase - i * 0.35f) + 1f) * 0.5f
                val voiceBump = if (smoothAudio > 0.05f) smoothAudio * (0.55f + 0.45f * harmonic) else 0f
                val amp = if (isPulsingFast) (0.28f + 0.72f * harmonic * (0.6f + 0.4f * subHarmonic) + voiceBump * 0.65f)
                else (0.25f + 0.45f * harmonic + voiceBump)
                val barLen = (maxBarLen * amp).coerceAtLeast(2f)
                val start = Offset(
                    x = center.x + (cos(angleRad) * eqInnerR).toFloat(),
                    y = center.y + (sin(angleRad) * eqInnerR).toFloat()
                )
                val end = Offset(
                    x = center.x + (cos(angleRad) * (eqInnerR + barLen)).toFloat(),
                    y = center.y + (sin(angleRad) * (eqInnerR + barLen)).toFloat()
                )
                drawLine(
                    color = if (i % 3 == 0) {
                        Color.White.copy(alpha = if (isPulsingFast) 0.78f else 0.40f)
                    } else {
                        primaryColor.copy(alpha = if (isPulsingFast) 0.72f else 0.32f)
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (isPulsingFast) 3.4f else 2.2f,
                    cap = StrokeCap.Round
                )
            }

            // 5. Dashed rotating plasma ring
            val dashRingR = (baseRadius * 1.62f).coerceAtLeast(1f)
            rotate(degrees = counterRotation, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            primaryColor.copy(alpha = 0.08f),
                            secondaryColor.copy(alpha = 0.72f),
                            Color.White.copy(alpha = 0.65f),
                            primaryColor.copy(alpha = 0.55f),
                            primaryColor.copy(alpha = 0.08f)
                        ),
                        center = center
                    ),
                    radius = dashRingR,
                    center = center,
                    style = Stroke(
                        width = if (isPulsingFast) 3.2f else 2.0f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                    )
                )
            }

            // 6. Primary luminous orbital plasma arc
            val arc1R = (baseRadius * 1.44f).coerceAtLeast(1f)
            rotate(degrees = rotation, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            primaryColor.copy(alpha = 0.85f),
                            Color.White,
                            secondaryColor.copy(alpha = 0.90f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 215f,
                    useCenter = false,
                    topLeft = Offset(center.x - arc1R, center.y - arc1R),
                    size = Size(arc1R * 2f, arc1R * 2f),
                    style = Stroke(width = if (isPulsingFast) 6.2f else 4.5f, cap = StrokeCap.Round)
                )
            }

            // 7. Secondary counter-rotating thinner arc
            val arc2R = (baseRadius * 1.80f).coerceAtLeast(1f)
            rotate(degrees = counterRotation * 1.15f, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            secondaryColor.copy(alpha = 0.75f),
                            Color.White.copy(alpha = 0.85f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 140f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = Offset(center.x - arc2R, center.y - arc2R),
                    size = Size(arc2R * 2f, arc2R * 2f),
                    style = Stroke(width = 3.0f, cap = StrokeCap.Round)
                )
            }

            // 8. Orbiting glowing spark nodes with soft glow halos
            val sparkConfigs = listOf(
                Triple(baseRadius * 1.44f, rotation * 1.0, primaryColor),
                Triple(baseRadius * 1.80f, counterRotation * 1.15 + 180.0, secondaryColor),
                Triple(baseRadius * 1.62f, rotation * 0.65 + 75.0, Color.White)
            )
            sparkConfigs.forEachIndexed { idx, (orbitR, deg, color) ->
                val rad = deg * PI / 180.0
                val offset = Offset(
                    x = center.x + (cos(rad) * orbitR).toFloat(),
                    y = center.y + (sin(rad) * orbitR).toFloat()
                )
                val haloR = (if (idx == 2) 10f else 14f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.18f), Color.Transparent),
                        center = offset,
                        radius = haloR
                    ),
                    radius = haloR,
                    center = offset
                )
                drawCircle(
                    color = Color.White,
                    radius = if (idx == 2) 3.2f else 4.2f,
                    center = offset
                )
            }

            // 9. Iridescent glass sphere core
            val coreGradRadius = (coreRadius * 1.42f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.98f),
                        primaryColor.copy(alpha = 0.94f),
                        secondaryColor.copy(alpha = 0.86f),
                        secondaryColor.copy(alpha = 0.55f)
                    ),
                    center = Offset(center.x - baseRadius * 0.28f, center.y - baseRadius * 0.30f),
                    radius = coreGradRadius
                ),
                radius = coreRadius,
                center = center
            )

            // 10. Secondary inner caustic glow at lower right
            val causticR = (coreRadius * 0.72f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.58f),
                        Color.Transparent
                    ),
                    center = Offset(center.x + baseRadius * 0.28f, center.y + baseRadius * 0.26f),
                    radius = causticR
                ),
                radius = causticR,
                center = Offset(center.x + baseRadius * 0.28f, center.y + baseRadius * 0.26f)
            )

            // 11. Crescent specular highlight on upper-left of the glass orb
            val specR = (coreRadius * 0.76f).coerceAtLeast(1f)
            drawArc(
                color = Color.White.copy(alpha = 0.78f),
                startAngle = 198f,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = Offset(center.x - specR, center.y - specR),
                size = Size(specR * 2f, specR * 2f),
                style = Stroke(width = (coreRadius * 0.12f).coerceAtLeast(2.2f), cap = StrokeCap.Round)
            )

            // 12. Crisp glowing rim
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.White.copy(alpha = 0.80f),
                        primaryColor.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.42f),
                        secondaryColor.copy(alpha = 0.70f),
                        Color.White.copy(alpha = 0.80f)
                    ),
                    center = center
                ),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 2.6f)
            )
        }
    }
}
