package com.auraos.tahir.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AuraColors {
    val CanvasPearl = Color(0xFFF7F9FC)
    val CanvasMist = Color(0xFFEEF3FB)
    val CardWhite = Color(0xFFFFFFFF)
    val SoftInputBg = Color(0xFFF1F5F9)
    val BorderHairline = Color(0xFFE2E8F0)

    val LavenderCore = Color(0xFF8B8CF8)
    val LavenderSoft = Color(0xFFEDEFFE)
    val LavenderDeep = Color(0xFF5B5CE6)
    val SkyMist = Color(0xFF7DD3FC)
    val SkySoft = Color(0xFFE0F2FE)

    val MintText = Color(0xFF0F766E)
    val MintPill = Color(0xFFD1FAE5)
    val MintDot = Color(0xFF10B981)

    val AmberText = Color(0xFFB45309)
    val AmberPill = Color(0xFFFEF3C7)

    val RoseText = Color(0xFFBE123C)
    val RosePill = Color(0xFFFFE4E6)

    val InkPrimary = Color(0xFF0F172A)
    val InkSecondary = Color(0xFF64748B)
    val InkMuted = Color(0xFF94A3B8)
}

private val AuraSoftScheme = lightColorScheme(
    primary = AuraColors.LavenderDeep,
    onPrimary = Color.White,
    secondary = AuraColors.SkyMist,
    onSecondary = AuraColors.InkPrimary,
    background = AuraColors.CanvasPearl,
    onBackground = AuraColors.InkPrimary,
    surface = AuraColors.CardWhite,
    onSurface = AuraColors.InkPrimary,
    surfaceVariant = AuraColors.SoftInputBg,
    onSurfaceVariant = AuraColors.InkSecondary,
    error = AuraColors.RoseText
)

@Composable
fun AuraOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuraSoftScheme,
        content = content
    )
}
