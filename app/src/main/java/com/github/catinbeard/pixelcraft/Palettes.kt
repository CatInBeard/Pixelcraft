package com.github.catinbeard.pixelcraft

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ColorPalette(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colors: List<Color>,
    val isCustom: Boolean = false
)

object PalettePresets {
    val bit8 = ColorPalette(
        id = "preset_8bit",
        name = "8-Bit Retro",
        colors = listOf(
            Color.Transparent,
            Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFF7C7C7C), Color(0xFFBCBCBC),
            Color(0xFFF83800), Color(0xFFA40000), Color(0xFFB8F818), Color(0xFF00A800),
            Color(0xFF58F898), Color(0xFF0058F8), Color(0xFF6888FC), Color(0xFFD800CC),
            Color(0xFFE40058), Color(0xFFF878F8), Color(0xFFF8B800), Color(0xFFE45C10)
        )
    )

    val fantasy16 = ColorPalette(
        id = "preset_fantasy16",
        name = "Fantasy 16",
        colors = listOf(
            Color.Transparent,
            Color(0xFF000000), Color(0xFF1D2B53), Color(0xFF7E2553), Color(0xFF008751),
            Color(0xFFAB5236), Color(0xFF5F574F), Color(0xFFC2C3C7), Color(0xFFFFF1E8),
            Color(0xFFFF004D), Color(0xFFFFA300), Color(0xFFFFEC27), Color(0xFF00E436),
            Color(0xFF29ADFF), Color(0xFF83769C), Color(0xFFFF77A8), Color(0xFFFFCCAA)
        )
    )

    val pocketGreen = ColorPalette(
        id = "preset_pocket_green",
        name = "Monochrome Green",
        colors = listOf(
            Color.Transparent,
            Color(0xFF0F380F), Color(0xFF306230), Color(0xFF8BAC0F), Color(0xFF9BBC0F),
            Color(0xFFFFFFFF), Color(0xFF000000)
        )
    )

    val basicRgb = ColorPalette(
        id = "preset_basic16",
        name = "Basic 16",
        colors = listOf(
            Color.Transparent,
            Color.Black, Color.DarkGray, Color.Gray, Color.LightGray, Color.White,
            Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta,
            Color(0xFF800000), Color(0xFF008000), Color(0xFF000080), Color(0xFF808000), Color(0xFFFFA500)
        )
    )

    val cyberpunk = ColorPalette(
        id = "preset_cyberpunk",
        name = "Cyberpunk Neon",
        colors = listOf(
            Color.Transparent,
            Color(0xFF0D0221), Color(0xFF020826), Color(0xFF261447), Color(0xFFFF007F),
            Color(0xFFFF5400), Color(0xFFFFBD00), Color(0xFF00F5D4), Color(0xFF7B2CBF),
            Color(0xFFE0AFA0), Color(0xFFFFFFFF)
        )
    )

    val pastel = ColorPalette(
        id = "preset_pastel",
        name = "Pastel Dream",
        colors = listOf(
            Color.Transparent,
            Color(0xFFFFB5E8), Color(0xFFFF9CEE), Color(0xFFB5EAD7), Color(0xFFC7CEEA),
            Color(0xFFE2F0CB), Color(0xFFFFDAC1), Color(0xFFFFB7B2), Color(0xFFE0FEFE),
            Color(0xFF4A4E69), Color(0xFFFFFFFF)
        )
    )

    val autumn = ColorPalette(
        id = "preset_autumn",
        name = "Forest & Autumn",
        colors = listOf(
            Color.Transparent,
            Color(0xFF2B1E17), Color(0xFF6A381F), Color(0xFFD05A3F), Color(0xFFECA152),
            Color(0xFFF4D185), Color(0xFF3D5A45), Color(0xFF1E352B), Color(0xFF8E9A82),
            Color(0xFFFAF0CA)
        )
    )

    val ocean = ColorPalette(
        id = "preset_ocean",
        name = "Oceanic Deep",
        colors = listOf(
            Color.Transparent,
            Color(0xFF03045E), Color(0xFF023E8A), Color(0xFF0077B6), Color(0xFF0096C7),
            Color(0xFF00B4D8), Color(0xFF48CAE4), Color(0xFF90E0EF), Color(0xFFCADFEE),
            Color(0xFFFFFFFF), Color(0xFF1B1B1B)
        )
    )

    val sunset = ColorPalette(
        id = "preset_sunset",
        name = "Sunset Glow",
        colors = listOf(
            Color.Transparent,
            Color(0xFF2B0938), Color(0xFF5C1349), Color(0xFF8F1D4B), Color(0xFFC43343),
            Color(0xFFF05941), Color(0xFFF99417), Color(0xFFFFC436), Color(0xFFFFF078),
            Color(0xFF150016)
        )
    )

    val blackAndWhite = ColorPalette(
        id = "preset_black_white",
        name = "Black & White",
        colors = listOf(
            Color.Transparent,
            Color(0xFF000000), Color(0xFF333333), Color(0xFF666666), Color(0xFF999999),
            Color(0xFFCCCCCC), Color(0xFFFFFFFF)
        )
    )

    val noir = ColorPalette(
        id = "preset_noir",
        name = "Noir",
        colors = listOf(
            Color.Transparent,
            Color(0xFF090A0C), Color(0xFF1D2026), Color(0xFF363B47), Color(0xFF61687A),
            Color(0xFF9DA5B4), Color(0xFFE6E8ED), Color(0xFF7A0000), Color(0xFFB30000),
            Color(0xFFE63946)
        )
    )

    val presets = listOf(
        bit8,
        fantasy16,
        pocketGreen,
        basicRgb,
        cyberpunk,
        pastel,
        autumn,
        ocean,
        sunset,
        blackAndWhite,
        noir
    )
}

class PaletteStorage(context: Context) {
    private val prefs = context.getSharedPreferences("pixelcraft_palettes", Context.MODE_PRIVATE)

    fun loadCustomPalettes(): List<ColorPalette> {
        val jsonString = prefs.getString("custom_palettes", null) ?: return emptyList()
        return try {
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<ColorPalette>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.optString("id", UUID.randomUUID().toString())
                val name = obj.getString("name")
                val colorsArray = obj.getJSONArray("colors")
                val colors = mutableListOf<Color>()
                for (j in 0 until colorsArray.length()) {
                    val argb = colorsArray.getInt(j)
                    colors.add(Color(argb.toLong() and 0xFFFFFFFFL))
                }
                list.add(ColorPalette(id = id, name = name, colors = colors, isCustom = true))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomPalettes(palettes: List<ColorPalette>) {
        val jsonArray = JSONArray()
        palettes.forEach { palette ->
            val obj = JSONObject()
            obj.put("id", palette.id)
            obj.put("name", palette.name)
            val colorsArray = JSONArray()
            palette.colors.forEach { color ->
                colorsArray.put(color.toArgb())
            }
            obj.put("colors", colorsArray)
            jsonArray.put(obj)
        }
        prefs.edit().putString("custom_palettes", jsonArray.toString()).apply()
    }
}

class SettingsStorage(context: Context) {
    private val prefs = context.getSharedPreferences("pixelcraft_settings", Context.MODE_PRIVATE)

    fun loadOnionSkinEnabled(defaultValue: Boolean): Boolean {
        return prefs.getBoolean("onion_skin_enabled", defaultValue)
    }

    fun saveOnionSkinEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("onion_skin_enabled", enabled).apply()
    }

    fun loadOnionSkinOpacity(defaultValue: Float): Float {
        return prefs.getFloat("onion_skin_opacity", defaultValue)
    }

    fun saveOnionSkinOpacity(opacity: Float) {
        prefs.edit().putFloat("onion_skin_opacity", opacity).apply()
    }

    fun loadFingerDrawingLock(defaultValue: Boolean): Boolean {
        return prefs.getBoolean("finger_drawing_lock", defaultValue)
    }

    fun saveFingerDrawingLock(locked: Boolean) {
        prefs.edit().putBoolean("finger_drawing_lock", locked).apply()
    }

    fun loadProjectName(defaultValue: String): String {
        return prefs.getString("project_name", defaultValue) ?: defaultValue
    }

    fun saveProjectName(name: String) {
        prefs.edit().putString("project_name", name).apply()
    }

    fun loadAnimationFps(defaultValue: Int): Int {
        return prefs.getInt("animation_fps", defaultValue)
    }

    fun saveAnimationFps(fps: Int) {
        prefs.edit().putInt("animation_fps", fps).apply()
    }
}
