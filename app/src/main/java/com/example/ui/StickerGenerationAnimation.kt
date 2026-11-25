package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.Ink100
import com.example.ui.theme.NeonMint
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmCoral
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class DiffusionBit(
    val nx: Float,
    val ny: Float,
    val distNorm: Float,
    val phaseOffset: Float,
    val scatterAngle: Float,
    val scatterDist: Float,
    val color: Color
)

private data class SparkleParticle(
    val baseAngle: Float,
    val orbitRadiusFactor: Float,
    val orbitSpeedSign: Float,
    val phaseOffset: Float,
    val maxSizeFactor: Float,
    val color: Color
)

/**
 * Animated visual representation of diffusion image synthesis:
 * scattered warm pixel bits coalesce into a rounded sticker silhouette while a dashed
 * die-cut contour traces the border and sparkle particles twinkle around the canvas.
 */
@Composable
fun StickerGenerationAnimation(modifier: Modifier = Modifier) {
    val bitSeeds = remember {
        buildList {
            val grid = 11
            val half = (grid - 1) / 2f
            for (row in 0 until grid) {
                for (col in 0 until grid) {
                    val nx = (col - half) / half
                    val ny = (row - half) / half
                    // Superellipse (squircle) silhouette radius
                    val squircleDist = (abs(nx).pow(2.4f) + abs(ny).pow(2.4f)).pow(1f / 2.4f)
                    if (squircleDist <= 0.94f) {
                        val hash = (row * 31 + col * 17)
                        val color = when {
                            squircleDist > 0.74f -> if (hash % 3 == 0) Ink100 else SoftPeach
                            hash % 13 == 0 -> NeonMint
                            hash % 2 == 0 -> WarmCoral
                            else -> WarmAmber
                        }
                        add(
                            DiffusionBit(
                                nx = nx,
                                ny = ny,
                                distNorm = squircleDist,
                                phaseOffset = ((row * 7 + col * 11) % 19) / 19f * (2f * PI.toFloat()),
                                scatterAngle = ((row * 13 + col * 29) % 360) * (PI.toFloat() / 180f),
                                scatterDist = 0.08f + ((hash % 9) / 9f) * 0.20f,
                                color = color
                            )
                        )
                    }
                }
            }
        }
    }

    val sparkleSeeds = remember {
        List(10) { idx ->
            val color = when (idx % 4) {
                0 -> WarmAmber
                1 -> WarmCoral
                2 -> Ink100
                else -> NeonMint
            }
            SparkleParticle(
                baseAngle = idx * (2f * PI.toFloat() / 10f),
                orbitRadiusFactor = 0.34f + (idx % 3) * 0.055f,
                orbitSpeedSign = if (idx % 2 == 0) 1f else -1f,
                phaseOffset = idx * 0.63f,
                maxSizeFactor = 0.018f + (idx % 3) * 0.006f,
                color = color
            )
        }
    }

    val sparklePath = remember { Path() }

    val infiniteTransition = rememberInfiniteTransition(label = "sticker_generation")
    val masterPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "master_phase"
    )
    val coalesceWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coalesce_wave"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("generation_animation")
    ) {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val twoPi = 2f * PI.toFloat()
        val masterRad = masterPhase * twoPi

        // 1. Orbiting ambient warm glows behind the forming sticker
        val glowOrbitRadius = minDim * 0.14f
        val coralCenter = Offset(
            x = cx + cos(masterRad) * glowOrbitRadius,
            y = cy + sin(masterRad) * glowOrbitRadius
        )
        val amberCenter = Offset(
            x = cx + cos(-masterRad + 1.8f) * glowOrbitRadius,
            y = cy + sin(-masterRad + 1.8f) * glowOrbitRadius
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WarmCoral.copy(alpha = 0.24f), Color.Transparent),
                center = coralCenter,
                radius = minDim * 0.42f
            ),
            radius = minDim * 0.42f,
            center = coralCenter
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WarmAmber.copy(alpha = 0.18f), Color.Transparent),
                center = amberCenter,
                radius = minDim * 0.36f
            ),
            radius = minDim * 0.36f,
            center = amberCenter
        )

        // 2. Coalescing diffusion pixel bits forming a sticker cluster
        val clusterHalf = minDim * 0.22f
        val baseBitSize = minDim * 0.029f

        for (bit in bitSeeds) {
            val localPulse = 0.5f + 0.5f * sin(masterRad * 2f + bit.phaseOffset)
            // Smoothly pull scattered bits inward toward crisp grid formation and gently ripple
            val scatterAmount = (1f - coalesceWave) * bit.scatterDist * minDim +
                localPulse * minDim * 0.012f

            val x = cx + bit.nx * clusterHalf + cos(bit.scatterAngle + masterRad * 0.5f) * scatterAmount
            val y = cy + bit.ny * clusterHalf + sin(bit.scatterAngle + masterRad * 0.5f) * scatterAmount

            val sizeScale = 0.62f + 0.38f * coalesceWave + 0.14f * localPulse
            val bitSide = baseBitSize * sizeScale
            val alpha = (0.38f + 0.52f * coalesceWave + 0.10f * localPulse).coerceIn(0.15f, 0.96f)
            val corner = bitSide * 0.28f

            drawRoundRect(
                color = bit.color.copy(alpha = alpha),
                topLeft = Offset(x - bitSide / 2f, y - bitSide / 2f),
                size = Size(bitSide, bitSide),
                cornerRadius = CornerRadius(corner, corner)
            )
        }

        // 3. Soft diagonal light sweep across the forming cluster
        val sweepOffset = (-0.5f + masterPhase * 2f) * minDim * 0.6f
        val contourSize = minDim * 0.56f
        val contourLeft = cx - contourSize / 2f
        val contourTop = cy - contourSize / 2f
        val contourCorner = contourSize * 0.26f

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Ink100.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                start = Offset(contourLeft + sweepOffset - contourSize * 0.25f, contourTop),
                end = Offset(contourLeft + sweepOffset + contourSize * 0.25f, contourTop + contourSize)
            ),
            topLeft = Offset(contourLeft, contourTop),
            size = Size(contourSize, contourSize),
            cornerRadius = CornerRadius(contourCorner, contourCorner)
        )

        // 4. Animated dashed die-cut contour ring being traced around the silhouette
        val dashCycle = 32f
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    WarmCoral.copy(alpha = 0.85f),
                    WarmAmber.copy(alpha = 0.85f),
                    SoftPeach.copy(alpha = 0.75f)
                ),
                start = Offset(contourLeft, contourTop),
                end = Offset(contourLeft + contourSize, contourTop + contourSize)
            ),
            topLeft = Offset(contourLeft, contourTop),
            size = Size(contourSize, contourSize),
            cornerRadius = CornerRadius(contourCorner, contourCorner),
            style = Stroke(
                width = 3.2f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    intervals = floatArrayOf(18f, 14f),
                    phase = -masterPhase * dashCycle * 4f
                )
            )
        )

        // 5. Twinkling 4-point sparkle bits orbiting the forming die-cut outline
        for (sparkle in sparkleSeeds) {
            val angle = sparkle.baseAngle + masterRad * 0.35f * sparkle.orbitSpeedSign
            val r = minDim * sparkle.orbitRadiusFactor
            val sx = cx + cos(angle) * r
            val sy = cy + sin(angle) * r

            val twinkle = 0.5f + 0.5f * sin(masterRad * 2f + sparkle.phaseOffset)
            val arm = minDim * sparkle.maxSizeFactor * (0.45f + 0.75f * twinkle)
            val inner = arm * 0.28f

            sparklePath.reset()
            sparklePath.moveTo(sx, sy - arm)
            sparklePath.lineTo(sx + inner, sy - inner)
            sparklePath.lineTo(sx + arm, sy)
            sparklePath.lineTo(sx + inner, sy + inner)
            sparklePath.lineTo(sx, sy + arm)
            sparklePath.lineTo(sx - inner, sy + inner)
            sparklePath.lineTo(sx - arm, sy)
            sparklePath.lineTo(sx - inner, sy - inner)
            sparklePath.close()

            drawPath(
                path = sparklePath,
                color = sparkle.color.copy(alpha = 0.30f + 0.65f * twinkle)
            )
        }
    }
}
