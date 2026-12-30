package com.blez.caloriestracker.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class HudStyle { RING, RADAR, RANK, PIXEL }

/**
 * Every theme is a ThemeSpec. Screens read tokens from [LocalThemeSpec] and never hard-code colours,
 * so new themes (built-in, downloaded or user-made) re-skin the whole app.
 */
@Immutable
data class ThemeSpec(
    val id: String,
    val name: String,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val accent: Color,
    val onAccent: Color,
    val warning: Color,
    val danger: Color,
    val water: Color,
    val text: Color,
    val textMuted: Color,
    val navBar: Color,
    val bodyFont: FontFamily,
    val displayFont: FontFamily,
    val cornerRadius: Dp,
    val hud: HudStyle,
)

object Themes {
    val Buddy = ThemeSpec(
        id = "buddy",
        name = "Buddy",
        background = Color(0xFF121412),
        surface = Color(0xFF1C1F1C),
        surfaceHigh = Color(0xFF262A26),
        outline = Color(0xFF4A524A),
        accent = Color(0xFFC6F432),
        onAccent = Color(0xFF121412),
        warning = Color(0xFFFF8A3D),
        danger = Color(0xFFFF5A4E),
        water = Color(0xFF7CC4FF),
        text = Color(0xFFF2F4EF),
        textMuted = Color(0xFF9AA39A),
        navBar = Color(0xFF0E100E),
        bodyFont = GbFonts.Inter,
        displayFont = GbFonts.SpaceGrotesk,
        cornerRadius = 18.dp,
        hud = HudStyle.RING,
    )

    val all: List<ThemeSpec> = listOf(Buddy)
    fun byId(id: String?): ThemeSpec = all.firstOrNull { it.id == id } ?: Buddy
}
