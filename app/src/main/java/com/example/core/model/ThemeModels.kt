package com.example.core.model

import androidx.compose.ui.graphics.Color

enum class AppThemeId(
    val title: String,
    val subtitleBn: String,
    val isDarkDefault: Boolean,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long,
    val darkBgHex: Long,
    val darkSurfaceHex: Long,
    val lightBgHex: Long,
    val lightSurfaceHex: Long,
    val wallpaperResName: String? = null
) {
    CRYSTAL_GLASS(
        title = "Crystal Glass",
        subtitleBn = "প্রিমিয়াম গ্লাস ও স্যাফায়ার গ্লো",
        isDarkDefault = true,
        primaryHex = 0xFF7CE8FF,
        secondaryHex = 0xFFB088FF,
        tertiaryHex = 0xFFFF9BD2,
        darkBgHex = 0xFF070A16,
        darkSurfaceHex = 0xFF10162B,
        lightBgHex = 0xFFF2F6FF,
        lightSurfaceHex = 0xFFFFFFFF,
        wallpaperResName = "img_theme_crystal_glass"
    ),
    CYBERPUNK_DHAKA(
        title = "Cyberpunk Dhaka",
        subtitleBn = "নিয়ন রেইন ও ফিউচারিস্টিক মেট্রো",
        isDarkDefault = true,
        primaryHex = 0xFF00F0FF,
        secondaryHex = 0xFFFF2BD6,
        tertiaryHex = 0xFFFFC83D,
        darkBgHex = 0xFF080716,
        darkSurfaceHex = 0xFF14112E,
        lightBgHex = 0xFFF5F1FF,
        lightSurfaceHex = 0xFFFFFFFF,
        wallpaperResName = "img_theme_cyberpunk_dhaka"
    ),
    FLUFFY_COTTON(
        title = "Fluffy Cotton",
        subtitleBn = "নরম প্যাস্টেল মেঘ ও উষ্ণতা",
        isDarkDefault = false,
        primaryHex = 0xFFE85D9A,
        secondaryHex = 0xFF7C6CF6,
        tertiaryHex = 0xFF47B8E0,
        darkBgHex = 0xFF181223,
        darkSurfaceHex = 0xFF251B35,
        lightBgHex = 0xFFFFF7FB,
        lightSurfaceHex = 0xFFFFFFFF
    ),
    PIXAR_3D(
        title = "Pixar 3D",
        subtitleBn = "উজ্জ্বল রঙিন থ্রিডি অ্যানিমেশন",
        isDarkDefault = false,
        primaryHex = 0xFF2B6DFF,
        secondaryHex = 0xFFFF7A30,
        tertiaryHex = 0xFF12B886,
        darkBgHex = 0xFF0C1426,
        darkSurfaceHex = 0xFF16233E,
        lightBgHex = 0xFFF4F8FF,
        lightSurfaceHex = 0xFFFFFFFF
    ),
    PAPER_CUT(
        title = "Paper Cut",
        subtitleBn = "হ্যান্ডক্রাফটেড আর্ট লেয়ার টেক্সচার",
        isDarkDefault = false,
        primaryHex = 0xFFD9534F,
        secondaryHex = 0xFF2E6F65,
        tertiaryHex = 0xFFE3A13B,
        darkBgHex = 0xFF1C1917,
        darkSurfaceHex = 0xFF292522,
        lightBgHex = 0xFFFAF6F0,
        lightSurfaceHex = 0xFFFFFFFF
    ),
    STUDIO_GHIBLI(
        title = "Studio Ghibli",
        subtitleBn = "স্বপ্নিল বাংলার নদী ও সোনালি আকাশ",
        isDarkDefault = false,
        primaryHex = 0xFF2E7D5B,
        secondaryHex = 0xFFE07A5F,
        tertiaryHex = 0xFFD9A441,
        darkBgHex = 0xFF101B16,
        darkSurfaceHex = 0xFF1A2B23,
        lightBgHex = 0xFFF4F9F3,
        lightSurfaceHex = 0xFFFFFFFF,
        wallpaperResName = "img_theme_studio_ghibli"
    );

    val primary: Color get() = Color(primaryHex)
    val secondary: Color get() = Color(secondaryHex)
    val tertiary: Color get() = Color(tertiaryHex)
    val darkBg: Color get() = Color(darkBgHex)
    val darkSurface: Color get() = Color(darkSurfaceHex)
    val lightBg: Color get() = Color(lightBgHex)
    val lightSurface: Color get() = Color(lightSurfaceHex)
}

data class CustomPaletteOverride(
    val name: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val tertiaryHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val isDark: Boolean
)
