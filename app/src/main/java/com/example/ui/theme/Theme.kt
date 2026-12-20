package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.core.model.AppThemeId
import com.example.core.model.CustomPaletteOverride
import java.util.Calendar

data class JaraThemeTokens(
    val themeName: String,
    val isDark: Boolean,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val cardBorder: Color,
    val glassSurface: Color
)

val LocalJaraTokens = staticCompositionLocalOf {
    JaraThemeTokens(
        themeName = AppThemeId.CRYSTAL_GLASS.title,
        isDark = true,
        glowPrimary = AppThemeId.CRYSTAL_GLASS.primary,
        glowSecondary = AppThemeId.CRYSTAL_GLASS.secondary,
        cardBorder = Color(0x337CE8FF),
        glassSurface = Color(0xCC10162B)
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JaraAiTheme(
    selectedTheme: AppThemeId = AppThemeId.CRYSTAL_GLASS,
    darkModeOverride: String = "AUTO",
    autoTimeMoodTheme: Boolean = false,
    customPalette: CustomPaletteOverride? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        autoTimeMoodTheme -> {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            hour < 6 || hour >= 19
        }
        darkModeOverride == "DARK" -> true
        darkModeOverride == "LIGHT" -> false
        customPalette != null -> customPalette.isDark
        else -> if (selectedTheme.isDarkDefault) true else systemDark
    }

    val primary = if (customPalette != null) Color(customPalette.primaryHex) else selectedTheme.primary
    val secondary = if (customPalette != null) Color(customPalette.secondaryHex) else selectedTheme.secondary
    val tertiary = if (customPalette != null) Color(customPalette.tertiaryHex) else selectedTheme.tertiary

    val bg = when {
        customPalette != null && customPalette.isDark == useDark -> Color(customPalette.backgroundHex)
        useDark -> selectedTheme.darkBg
        else -> selectedTheme.lightBg
    }
    val surface = when {
        customPalette != null && customPalette.isDark == useDark -> Color(customPalette.surfaceHex)
        useDark -> selectedTheme.darkSurface
        else -> selectedTheme.lightSurface
    }

    val colorScheme: ColorScheme = if (useDark) {
        val surfaceHigh = lerp(surface, Color.White, 0.08f)
        val surfaceLowest = lerp(bg, Color.Black, 0.25f)
        val onBg = Color(0xFFF3F6FF)
        val onVar = Color(0xFFB6C0DB)
        darkColorScheme(
            primary = primary,
            onPrimary = contrastOn(primary),
            primaryContainer = lerp(surface, primary, 0.28f),
            onPrimaryContainer = onBg,
            secondary = secondary,
            onSecondary = contrastOn(secondary),
            secondaryContainer = lerp(surface, secondary, 0.25f),
            onSecondaryContainer = onBg,
            tertiary = tertiary,
            onTertiary = contrastOn(tertiary),
            background = bg,
            onBackground = onBg,
            surface = surface,
            onSurface = onBg,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = onVar,
            surfaceContainerLowest = surfaceLowest,
            surfaceContainerLow = lerp(bg, surface, 0.55f),
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = lerp(surface, Color.White, 0.14f),
            outline = Color(0x3DFFFFFF),
            outlineVariant = Color(0x1FFFFFFF),
            error = JaraDangerRed,
            onError = Color.White
        )
    } else {
        val surfaceLow = lerp(bg, surface, 0.5f)
        val surfaceHigh = lerp(surface, primary, 0.07f)
        val onBg = Color(0xFF101528)
        val onVar = Color(0xFF47506B)
        lightColorScheme(
            primary = primary,
            onPrimary = contrastOn(primary),
            primaryContainer = lerp(Color.White, primary, 0.18f),
            onPrimaryContainer = onBg,
            secondary = secondary,
            onSecondary = contrastOn(secondary),
            secondaryContainer = lerp(Color.White, secondary, 0.16f),
            onSecondaryContainer = onBg,
            tertiary = tertiary,
            onTertiary = contrastOn(tertiary),
            background = bg,
            onBackground = onBg,
            surface = surface,
            onSurface = onBg,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = onVar,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = lerp(surface, primary, 0.13f),
            outline = Color(0x2E101528),
            outlineVariant = Color(0x18101528),
            error = Color(0xFFD32F2F),
            onError = Color.White
        )
    }

    val tokens = JaraThemeTokens(
        themeName = customPalette?.name ?: selectedTheme.title,
        isDark = useDark,
        glowPrimary = primary,
        glowSecondary = secondary,
        cardBorder = if (useDark) primary.copy(alpha = 0.24f) else primary.copy(alpha = 0.20f),
        glassSurface = if (useDark) surface.copy(alpha = 0.84f) else surface.copy(alpha = 0.94f)
    )

    CompositionLocalProvider(LocalJaraTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
