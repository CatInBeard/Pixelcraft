package com.github.catinbeard.pixelcraft

import androidx.compose.ui.graphics.Color

data class ColorPalette(
    val name: String,
    val colors: List<Color>
)

object PalettePresets {
    val bit8 = ColorPalette(
        name = "8-bit (NES)",
        colors = listOf(
            Color.Transparent,
            Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFF7C7C7C), Color(0xFFBCBCBC),
            Color(0xFFF83800), Color(0xFFA40000), Color(0xFFB8F818), Color(0xFF00A800),
            Color(0xFF58F898), Color(0xFF0058F8), Color(0xFF6888FC), Color(0xFFD800CC),
            Color(0xFFE40058), Color(0xFFF878F8), Color(0xFFF8B800), Color(0xFFE45C10)
        )
    )

    val pico8 = ColorPalette(
        name = "PICO-8",
        colors = listOf(
            Color.Transparent,
            Color(0xFF000000), Color(0xFF1D2B53), Color(0xFF7E2553), Color(0xFF008751),
            Color(0xFFAB5236), Color(0xFF5F574F), Color(0xFFC2C3C7), Color(0xFFFFF1E8),
            Color(0xFFFF004D), Color(0xFFFFA300), Color(0xFFFFEC27), Color(0xFF00E436),
            Color(0xFF29ADFF), Color(0xFF83769C), Color(0xFFFF77A8), Color(0xFFFFCCAA)
        )
    )

    val gameBoy = ColorPalette(
        name = "Game Boy (Green)",
        colors = listOf(
            Color.Transparent,
            Color(0xFF0F380F), Color(0xFF306230), Color(0xFF8BAC0F), Color(0xFF9BBC0F),
            Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF708090), Color(0xFFB0C4DE)
        )
    )

    val basicRgb = ColorPalette(
        name = "Basic 16",
        colors = listOf(
            Color.Transparent,
            Color.Black, Color.DarkGray, Color.Gray, Color.LightGray, Color.White,
            Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta,
            Color(0xFF800000), Color(0xFF008000), Color(0xFF000080), Color(0xFF808000), Color(0xFFFFA500)
        )
    )

    val presets = listOf(bit8, pico8, gameBoy, basicRgb)
}
