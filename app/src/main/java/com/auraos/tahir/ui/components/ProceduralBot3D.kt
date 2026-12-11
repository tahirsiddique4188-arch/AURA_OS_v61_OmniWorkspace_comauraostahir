package com.auraos.tahir.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class BotVisualPalette(
    val accent: Color,
    val accentGlow: Color,
    val shellTint: Color
)

fun botPaletteFor(agentId: String): BotVisualPalette = when (agentId) {
    "ui_navigator" -> BotVisualPalette(Color(0xFF06B6D4), Color(0xFF67E8F9), Color(0xFFE0F7FA))
    "comms_agent" -> BotVisualPalette(Color(0xFF10B981), Color(0xFF6EE7B7), Color(0xFFE6FAF3))
    "pc_commander" -> BotVisualPalette(Color(0xFF6366F1), Color(0xFFA5B4FC), Color(0xFFECEEFF))
    "vision_sense" -> BotVisualPalette(Color(0xFF3B82F6), Color(0xFF93C5FD), Color(0xFFE8F2FF))
    "web_research" -> BotVisualPalette(Color(0xFFF59E0B), Color(0xFFFCD34D), Color(0xFFFFF8E6))
    "file_media" -> BotVisualPalette(Color(0xFFEC4899), Color(0xFFF9A8D4), Color(0xFFFDECF5))
    "scheduler" -> BotVisualPalette(Color(0xFF8B5CF6), Color(0xFFC4B5FD), Color(0xFFF3EEFF))
    "system_guard" -> BotVisualPalette(Color(0xFF14B8A6), Color(0xFF5EEAD4), Color(0xFFE6FBF8))
    else -> BotVisualPalette(Color(0xFF6366F1), Color(0xFF67E8F9), Color(0xFFEEF2FF))
}

/**
 * 100% Pure Kotlin + Jetpack Compose Full-Body Cute 3D Robot (v5.1).
 * Features:
 * - Articulated walking 3D legs & glossy boots
 * - Plump 3D shaded pearl torso with glowing chest power core
 * - Swinging / waving 3D arms with shoulder joints & cute hands
 * - Distinct neck collar + cute rounded 3D head with headphone ear-pods & antenna
 * - Curved obsidian glass face visor with blinking neon eyes & happy smile
 * - Zero PNGs; 100% proportional scaling so it looks crisp on every Android DPI.
 */
@Composable
fun ProceduralBot3D(
    agentId: String,
    isActive: Boolean,
    animPhase: Float,
    modifier: Modifier = Modifier,
    phaseOffset: Float = 0f,
    showWalkingLegs: Boolean = true
) {
    val palette = botPaletteFor(agentId)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val u = min(w, h)
        if (u <= 1f) return@Canvas

        val t = animPhase + phaseOffset
        val bob = sin(t * 2f) * (u * 0.022f)
        val stride = sin(t * 2.4f)
        val armSwingDeg = stride * (if (isActive) 22f else 13f)
        val lookX = cos(t * 0.9f) * (u * 0.016f)

        val blinkWave = sin(t * 0.55f)
        val eyeHeightFactor = if (blinkWave > 0.94f) 0.16f else 1f

        val cx = w * 0.5f

        // 1. Soft 3D Ground Contact Shadow
        val shadowW = u * 0.52f
        val shadowH = u * 0.11f
        val shadowCy = h * 0.93f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x421E293B), Color(0x141E293B), Color.Transparent),
                center = Offset(cx, shadowCy),
                radius = shadowW * 0.6f
            ),
            topLeft = Offset(cx - shadowW * 0.5f, shadowCy - shadowH * 0.5f),
            size = Size(shadowW, shadowH)
        )

        // 2. Active Energy Halo behind Full Body
        if (isActive) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accentGlow.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(cx, h * 0.54f + bob),
                    radius = u * 0.48f
                ),
                radius = u * 0.48f,
                center = Offset(cx, h * 0.54f + bob)
            )
        }

        // 3. Articulated 3D Walking Legs & Cute Rounded Boots
        if (showWalkingLegs) {
            val legW = u * 0.125f
            val legH = u * 0.165f
            val bootW = u * 0.165f
            val bootH = u * 0.095f
            val hipY = h * 0.72f + bob
            val leftLegX = cx - u * 0.115f
            val rightLegX = cx + u * 0.115f
            val leftLift = (-stride).coerceAtLeast(0f) * (u * 0.045f)
            val rightLift = (stride).coerceAtLeast(0f) * (u * 0.045f)

            listOf(Triple(leftLegX, leftLift, -1f), Triple(rightLegX, rightLift, 1f)).forEach { (lx, lift, side) ->
                val topY = hipY - lift * 0.4f
                val bootY = topY + legH - bootH * 0.35f

                // Upper metallic leg shaft
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFF64748B)),
                        startX = lx - legW * 0.5f,
                        endX = lx + legW * 0.5f
                    ),
                    topLeft = Offset(lx - legW * 0.5f, topY),
                    size = Size(legW, legH),
                    cornerRadius = CornerRadius(legW * 0.45f, legW * 0.45f)
                )

                // Glossy 3D Rounded Boot
                val bootLeft = lx - bootW * 0.5f + side * (u * 0.012f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White, palette.shellTint, Color(0xFF94A3B8)),
                        startY = bootY,
                        endY = bootY + bootH
                    ),
                    topLeft = Offset(bootLeft, bootY),
                    size = Size(bootW, bootH),
                    cornerRadius = CornerRadius(bootH * 0.5f, bootH * 0.5f)
                )
                // Colored Boot Sole Accent
                drawRoundRect(
                    color = palette.accent,
                    topLeft = Offset(bootLeft + u * 0.01f, bootY + bootH * 0.68f),
                    size = Size(bootW - u * 0.02f, bootH * 0.30f),
                    cornerRadius = CornerRadius(bootH * 0.25f, bootH * 0.25f)
                )
            }
        }

        // 4. Articulated 3D Swinging Arms & Cute Rounded Hands
        val torsoW = u * 0.40f
        val torsoH = u * 0.28f
        val torsoTop = h * 0.49f + bob
        val torsoLeft = cx - torsoW * 0.5f

        val armW = u * 0.115f
        val armH = u * 0.23f
        val shoulderY = torsoTop + u * 0.065f
        val leftShoulder = Offset(torsoLeft - u * 0.025f, shoulderY)
        val rightShoulder = Offset(torsoLeft + torsoW + u * 0.025f, shoulderY)

        // Left Arm
        rotate(degrees = 14f + armSwingDeg, pivot = leftShoulder) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accentGlow, palette.accent),
                    center = leftShoulder,
                    radius = armW * 0.6f
                ),
                radius = armW * 0.48f,
                center = leftShoulder
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.White, palette.shellTint, Color(0xFF94A3B8)),
                    startX = leftShoulder.x - armW * 0.5f,
                    endX = leftShoulder.x + armW * 0.5f
                ),
                topLeft = Offset(leftShoulder.x - armW * 0.5f, leftShoulder.y),
                size = Size(armW, armH),
                cornerRadius = CornerRadius(armW * 0.5f, armW * 0.5f)
            )
            // Cute Glowing Hand Tip
            drawCircle(
                color = palette.accent,
                radius = armW * 0.36f,
                center = Offset(leftShoulder.x, leftShoulder.y + armH - armW * 0.32f)
            )
        }

        // Right Arm (waves happily when active!)
        val rightAngle = if (isActive) -34f - armSwingDeg * 1.1f else -14f - armSwingDeg
        rotate(degrees = rightAngle, pivot = rightShoulder) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accentGlow, palette.accent),
                    center = rightShoulder,
                    radius = armW * 0.6f
                ),
                radius = armW * 0.48f,
                center = rightShoulder
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.White, palette.shellTint, Color(0xFF94A3B8)),
                    startX = rightShoulder.x - armW * 0.5f,
                    endX = rightShoulder.x + armW * 0.5f
                ),
                topLeft = Offset(rightShoulder.x - armW * 0.5f, rightShoulder.y),
                size = Size(armW, armH),
                cornerRadius = CornerRadius(armW * 0.5f, armW * 0.5f)
            )
            drawCircle(
                color = palette.accent,
                radius = armW * 0.36f,
                center = Offset(rightShoulder.x, rightShoulder.y + armH - armW * 0.32f)
            )
        }

        // 5. Cute Plump 3D Shaded Pearl Torso / Chest
        val torsoCorner = torsoW * 0.42f
        drawRoundRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White,
                    0.45f to palette.shellTint,
                    0.82f to Color(0xFFC5D4EA),
                    1.0f to Color(0xFF7B8CA8)
                ),
                center = Offset(cx - torsoW * 0.22f, torsoTop + torsoH * 0.28f),
                radius = torsoW * 0.95f
            ),
            topLeft = Offset(torsoLeft, torsoTop),
            size = Size(torsoW, torsoH),
            cornerRadius = CornerRadius(torsoCorner, torsoCorner)
        )
        drawRoundRect(
            color = palette.accent.copy(alpha = if (isActive) 0.58f else 0.28f),
            topLeft = Offset(torsoLeft, torsoTop),
            size = Size(torsoW, torsoH),
            cornerRadius = CornerRadius(torsoCorner, torsoCorner),
            style = Stroke(width = (u * 0.016f).coerceAtLeast(1f))
        )

        // Glowing Chest Power Core Badge
        val coreCy = torsoTop + torsoH * 0.48f
        val coreR = u * 0.068f
        drawCircle(
            color = Color(0xFF1E293B),
            radius = coreR * 1.18f,
            center = Offset(cx, coreCy)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White, palette.accentGlow, palette.accent),
                center = Offset(cx, coreCy),
                radius = coreR * 1.1f
            ),
            radius = coreR * (if (isActive) 0.96f else 0.84f),
            center = Offset(cx, coreCy)
        )

        // 6. Metallic Neck Collar connecting Head & Torso
        val neckW = u * 0.16f
        val neckH = u * 0.06f
        val neckTop = torsoTop - neckH * 0.65f
        drawRoundRect(
            color = Color(0xFF334155),
            topLeft = Offset(cx - neckW * 0.5f, neckTop),
            size = Size(neckW, neckH),
            cornerRadius = CornerRadius(neckH * 0.4f, neckH * 0.4f)
        )
        drawLine(
            color = palette.accentGlow.copy(alpha = 0.75f),
            start = Offset(cx - neckW * 0.35f, neckTop + neckH * 0.5f),
            end = Offset(cx + neckW * 0.35f, neckTop + neckH * 0.5f),
            strokeWidth = (u * 0.016f).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )

        // 7. Cute Full-3D Rounded Head + Headphone Ear-Pods + Antenna
        val headW = u * 0.54f
        val headH = u * 0.35f
        val headLeft = cx - headW * 0.5f
        val headTop = neckTop - headH + u * 0.025f
        val headCorner = headH * 0.46f

        // Top Antenna + Pulsing Beacon Tip
        val antBase = Offset(cx, headTop + u * 0.01f)
        val antTip = Offset(cx + lookX * 0.6f, headTop - u * 0.085f)
        drawLine(
            color = Color(0xFF94A3B8),
            start = antBase,
            end = antTip,
            strokeWidth = (u * 0.024f).coerceAtLeast(1.3f),
            cap = StrokeCap.Round
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White, palette.accentGlow, palette.accent),
                center = Offset(antTip.x - u * 0.01f, antTip.y - u * 0.01f),
                radius = u * 0.065f
            ),
            radius = u * (if (isActive) 0.048f else 0.040f),
            center = antTip
        )

        // Side Headphone Ear-Pods
        val earW = u * 0.07f
        val earH = headH * 0.46f
        val earY = headTop + (headH - earH) * 0.52f
        listOf(headLeft - earW * 0.65f, headLeft + headW - earW * 0.35f).forEach { ex ->
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(palette.accentGlow, palette.accent, Color(0xFF1E293B)),
                    startY = earY,
                    endY = earY + earH
                ),
                topLeft = Offset(ex, earY),
                size = Size(earW, earH),
                cornerRadius = CornerRadius(earW * 0.5f, earW * 0.5f)
            )
        }

        // Main Glossy 3D Head Shell
        drawRoundRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White,
                    0.42f to palette.shellTint,
                    0.80f to Color(0xFFC8D6EA),
                    1.0f to Color(0xFF7B8CA8)
                ),
                center = Offset(cx - headW * 0.22f, headTop + headH * 0.24f),
                radius = headW * 0.92f
            ),
            topLeft = Offset(headLeft, headTop),
            size = Size(headW, headH),
            cornerRadius = CornerRadius(headCorner, headCorner)
        )
        drawRoundRect(
            color = palette.accent.copy(alpha = if (isActive) 0.65f else 0.34f),
            topLeft = Offset(headLeft, headTop),
            size = Size(headW, headH),
            cornerRadius = CornerRadius(headCorner, headCorner),
            style = Stroke(width = (u * 0.018f).coerceAtLeast(1.1f))
        )

        // Crisp Top-Left Specular Glass Highlight on Head
        drawOval(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.05f)),
                startY = headTop + headH * 0.06f,
                endY = headTop + headH * 0.28f
            ),
            topLeft = Offset(headLeft + headW * 0.14f, headTop + headH * 0.07f),
            size = Size(headW * 0.44f, headH * 0.18f)
        )

        // 8. Curved Obsidian Glass Face Visor + Cute Blinking Neon Eyes + Happy Smile
        val visorW = headW * 0.78f
        val visorH = headH * 0.62f
        val visorLeft = cx - visorW * 0.5f + lookX * 0.45f
        val visorTop = headTop + headH * 0.23f
        val visorCorner = visorH * 0.46f

        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF0B1120), Color(0xFF172554), Color(0xFF0F172A)),
                startY = visorTop,
                endY = visorTop + visorH
            ),
            topLeft = Offset(visorLeft, visorTop),
            size = Size(visorW, visorH),
            cornerRadius = CornerRadius(visorCorner, visorCorner)
        )
        drawRoundRect(
            color = palette.accentGlow.copy(alpha = 0.50f),
            topLeft = Offset(visorLeft, visorTop),
            size = Size(visorW, visorH),
            cornerRadius = CornerRadius(visorCorner, visorCorner),
            style = Stroke(width = (u * 0.014f).coerceAtLeast(0.9f))
        )

        // Cute Glowing Blinking Eyes
        val eyeW = visorW * 0.20f
        val eyeH = (visorH * 0.40f * eyeHeightFactor).coerceAtLeast(u * 0.018f)
        val eyeCy = visorTop + visorH * 0.44f
        val leftEyeCx = visorLeft + visorW * 0.31f + lookX * 0.45f
        val rightEyeCx = visorLeft + visorW * 0.69f + lookX * 0.45f

        listOf(leftEyeCx, rightEyeCx).forEach { ecx ->
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(palette.accentGlow.copy(alpha = 0.70f), Color.Transparent),
                    center = Offset(ecx, eyeCy),
                    radius = eyeW * 1.1f
                ),
                radius = eyeW * 1.1f,
                center = Offset(ecx, eyeCy)
            )
            drawRoundRect(
                color = palette.accentGlow,
                topLeft = Offset(ecx - eyeW * 0.5f, eyeCy - eyeH * 0.5f),
                size = Size(eyeW, eyeH),
                cornerRadius = CornerRadius(eyeW * 0.5f, eyeW * 0.5f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(ecx - eyeW * 0.26f, eyeCy - eyeH * 0.28f),
                size = Size(eyeW * 0.52f, eyeH * 0.52f),
                cornerRadius = CornerRadius(eyeW * 0.3f, eyeW * 0.3f)
            )
        }

        // Cute Glowing Happy Smile Line
        val smileW = visorW * 0.22f
        val smileY = visorTop + visorH * 0.74f
        drawArc(
            color = palette.accentGlow.copy(alpha = 0.9f),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(cx - smileW * 0.5f + lookX * 0.45f, smileY - smileW * 0.25f),
            size = Size(smileW, smileW * 0.45f),
            style = Stroke(width = (u * 0.016f).coerceAtLeast(1f), cap = StrokeCap.Round)
        )
    }
}
