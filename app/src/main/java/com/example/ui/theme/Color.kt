package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val JaraNightVoid = Color(0xFF070A16)
val JaraSurfaceDark = Color(0xFF10162B)
val JaraSuccessGreen = Color(0xFF00E59B)
val JaraWarningAmber = Color(0xFFFFB74D)
val JaraDangerRed = Color(0xFFFF4D67)

/**
 * Picks a high-contrast foreground color (near-white or deep obsidian) for any dynamic background.
 */
fun contrastOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF0C1020) else Color(0xFFF6F8FF)
