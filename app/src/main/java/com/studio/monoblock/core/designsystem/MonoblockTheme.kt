package com.studio.monoblock.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val id: String, val label: String) {
    PAPER("paper", "Hueso"),
    OBSIDIAN("obsidian", "Oscuro")
}

enum class ColorblindMode(val id: String, val label: String) {
    OFF("off", "Solo color"),
    PATTERNS("patterns", "Color + patrones"),
    HIGH_CONTRAST("high_contrast", "Alto contraste")
}

data class MonoblockPalette(
    val themeMode: ThemeMode,
    val bgCanvas: Color,
    val boardSurface: Color,
    val cellEmpty: Color,
    val cellBorder: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val surfaceCard: Color,
    val surfaceStroke: Color,
    val accentSuccess: Color,
    val accentWarning: Color,
    val clearHighlight: Color,
    val ghostValid: Color,
    val ghostInvalid: Color,
    val blockColors: List<Color>,
    val blockMonoColors: List<Color>
) {
    fun blockColor(styleIndex: Int, colorblindMode: ColorblindMode): Color {
        val idx = ((styleIndex % blockColors.size) + blockColors.size) % blockColors.size
        return if (colorblindMode == ColorblindMode.HIGH_CONTRAST) {
            blockMonoColors[idx]
        } else {
            blockColors[idx]
        }
    }

    val isDark: Boolean get() = themeMode == ThemeMode.OBSIDIAN
}

object MonoblockPalettes {
    // Paleta Paper (Hueso #F8F6F1 + Tinta #111111) con tonos Okabe-Ito
    val Paper = MonoblockPalette(
        themeMode = ThemeMode.PAPER,
        bgCanvas = Color(0xFFF8F6F1),
        boardSurface = Color(0xFFECE8DF),
        cellEmpty = Color(0xFFE0DBD0),
        cellBorder = Color(0x1F111111),
        inkPrimary = Color(0xFF111111),
        inkMuted = Color(0xFF635F57),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceStroke = Color(0x22111111),
        accentSuccess = Color(0xFF007B5E),
        accentWarning = Color(0xFFB35300),
        clearHighlight = Color(0xFF111111),
        ghostValid = Color(0x2E111111),
        ghostInvalid = Color(0x38D55E00),
        blockColors = listOf(
            Color(0xFFD55E00), // Vermillion
            Color(0xFF0072B2), // Blue
            Color(0xFF009E73), // Bluish green
            Color(0xFFE69F00), // Amber
            Color(0xFFCC79A7), // Reddish purple
            Color(0xFF56B4E9), // Sky blue
            Color(0xFF2B2B2E)  // Charcoal
        ),
        blockMonoColors = listOf(
            Color(0xFF111111),
            Color(0xFF2D2D2D),
            Color(0xFF474747),
            Color(0xFF5E5E5E),
            Color(0xFF1F2A33),
            Color(0xFF332722),
            Color(0xFF262D24)
        )
    )

    // Paleta Obsidian (Oscuro de alto contraste)
    val Obsidian = MonoblockPalette(
        themeMode = ThemeMode.OBSIDIAN,
        bgCanvas = Color(0xFF0C0C0E),
        boardSurface = Color(0xFF16161A),
        cellEmpty = Color(0xFF232329),
        cellBorder = Color(0x24F5F4F0),
        inkPrimary = Color(0xFFF5F4F0),
        inkMuted = Color(0xFF9C9991),
        surfaceCard = Color(0xFF1C1C22),
        surfaceStroke = Color(0x26F5F4F0),
        accentSuccess = Color(0xFF2AD1A3),
        accentWarning = Color(0xFFFFA73B),
        clearHighlight = Color(0xFFFFFFFF),
        ghostValid = Color(0x38F5F4F0),
        ghostInvalid = Color(0x4DFF6B4A),
        blockColors = listOf(
            Color(0xFFF07B2E), // Vermillion bright
            Color(0xFF3B9FE0), // Blue bright
            Color(0xFF26C296), // Green bright
            Color(0xFFF4B936), // Amber bright
            Color(0xFFE097BF), // Purple bright
            Color(0xFF72C9F8), // Sky bright
            Color(0xFFE8E6DF)  // Bone white
        ),
        blockMonoColors = listOf(
            Color(0xFFF5F4F0),
            Color(0xFFD6D4CE),
            Color(0xFFB7B4AC),
            Color(0xFF96938B),
            Color(0xFFC5D0D9),
            Color(0xFFD9C7BD),
            Color(0xFFC5D6C1)
        )
    )

    fun of(mode: ThemeMode): MonoblockPalette = when (mode) {
        ThemeMode.PAPER -> Paper
        ThemeMode.OBSIDIAN -> Obsidian
    }
}

@Composable
fun MonoblockTheme(
    palette: MonoblockPalette,
    content: @Composable () -> Unit
) {
    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.inkPrimary,
            onPrimary = palette.bgCanvas,
            background = palette.bgCanvas,
            onBackground = palette.inkPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.boardSurface,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.surfaceStroke
        )
    } else {
        lightColorScheme(
            primary = palette.inkPrimary,
            onPrimary = palette.bgCanvas,
            background = palette.bgCanvas,
            onBackground = palette.inkPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.boardSurface,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.surfaceStroke
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
