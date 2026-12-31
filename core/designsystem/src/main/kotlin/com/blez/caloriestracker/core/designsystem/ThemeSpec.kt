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
    /** Per-theme haptic feel: multiplies the user's intensity (soft 0.7 … punchy 1.25). */
    val hapticScale: Float = 1f,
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

    /** Stealth-military: olive and radar green (inspired by Metal Gear). */
    val TacticalOps = ThemeSpec(
        id = "tactical", name = "Tactical Ops",
        background = Color(0xFF0E120D), surface = Color(0xFF172016), surfaceHigh = Color(0xFF1F2A1D), outline = Color(0xFF3E5238),
        accent = Color(0xFF7FD46A), onAccent = Color(0xFF0B1209), warning = Color(0xFFE8C547), danger = Color(0xFFE5533D), water = Color(0xFF6FC7B8),
        text = Color(0xFFD8E6CF), textMuted = Color(0xFF8A9B82), navBar = Color(0xFF0A0D09),
        bodyFont = GbFonts.Inter, displayFont = FontFamily.Monospace, cornerRadius = 6.dp, hud = HudStyle.RADAR, hapticScale = 0.75f,
    )

    /** Gothic crimson and black (inspired by Devil May Cry 5). */
    val DemonHunter = ThemeSpec(
        id = "demon", name = "Demon Hunter",
        background = Color(0xFF0D0A0B), surface = Color(0xFF1A1214), surfaceHigh = Color(0xFF261A1D), outline = Color(0xFF4D3035),
        accent = Color(0xFFE0213B), onAccent = Color(0xFFFFFFFF), warning = Color(0xFFFF9F43), danger = Color(0xFFFF3B3B), water = Color(0xFF8EA8FF),
        text = Color(0xFFF3E9EA), textMuted = Color(0xFFA8959A), navBar = Color(0xFF080607),
        bodyFont = GbFonts.Inter, displayFont = FontFamily.Serif, cornerRadius = 4.dp, hud = HudStyle.RANK, hapticScale = 1.25f,
    )

    /** 8-bit: square corners, monospace, arcade yellow. */
    val RetroArcade = ThemeSpec(
        id = "arcade", name = "Retro Arcade",
        background = Color(0xFF0B0B1A), surface = Color(0xFF15153A), surfaceHigh = Color(0xFF1F1F4D), outline = Color(0xFF4040A0),
        accent = Color(0xFFFFE14D), onAccent = Color(0xFF0B0B1A), warning = Color(0xFFFF6B9D), danger = Color(0xFFFF4D4D), water = Color(0xFF4DD2FF),
        text = Color(0xFFF0F0FF), textMuted = Color(0xFF9A9AC8), navBar = Color(0xFF07070F),
        bodyFont = FontFamily.Monospace, displayFont = FontFamily.Monospace, cornerRadius = 0.dp, hud = HudStyle.PIXEL, hapticScale = 1.1f,
    )

    /** Cyberpunk magenta and cyan. */
    val NeonRunner = ThemeSpec(
        id = "neon", name = "Neon Runner",
        background = Color(0xFF0A0812), surface = Color(0xFF15102A), surfaceHigh = Color(0xFF211838), outline = Color(0xFF4A3A75),
        accent = Color(0xFFFF2BD6), onAccent = Color(0xFF0A0812), warning = Color(0xFFFFB020), danger = Color(0xFFFF4D6D), water = Color(0xFF00E5FF),
        text = Color(0xFFF5EEFF), textMuted = Color(0xFFA497C2), navBar = Color(0xFF06050C),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 12.dp, hud = HudStyle.RING, hapticScale = 1.15f,
    )

    /** Parchment and gold. */
    val QuestRPG = ThemeSpec(
        id = "rpg", name = "Quest RPG",
        background = Color(0xFF1E170F), surface = Color(0xFF2B2116), surfaceHigh = Color(0xFF382B1C), outline = Color(0xFF6B5434),
        accent = Color(0xFFE8B64A), onAccent = Color(0xFF1E170F), warning = Color(0xFFE07A3F), danger = Color(0xFFD9443A), water = Color(0xFF6DB3D9),
        text = Color(0xFFF3E6CC), textMuted = Color(0xFFB39F7E), navBar = Color(0xFF15100A),
        bodyFont = FontFamily.Serif, displayFont = FontFamily.Serif, cornerRadius = 10.dp, hud = HudStyle.RING, hapticScale = 0.9f,
    )

    /** Sci-fi console blue. */
    val Starship = ThemeSpec(
        id = "starship", name = "Starship",
        background = Color(0xFF07101C), surface = Color(0xFF0F1C2E), surfaceHigh = Color(0xFF16283F), outline = Color(0xFF2E4A6E),
        accent = Color(0xFF4DB8FF), onAccent = Color(0xFF07101C), warning = Color(0xFFFFB547), danger = Color(0xFFFF5A5A), water = Color(0xFF5EE6C8),
        text = Color(0xFFE6F1FF), textMuted = Color(0xFF8CA3C0), navBar = Color(0xFF050B14),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 14.dp, hud = HudStyle.RING, hapticScale = 0.85f,
    )

    /** Prestige exclusive: Buddy in gold. */
    val BuddyGold = ThemeSpec(
        id = "buddy_gold", name = "Buddy Gold",
        background = Color(0xFF121212), surface = Color(0xFF1E1C17), surfaceHigh = Color(0xFF2A271F), outline = Color(0xFF55503F),
        accent = Color(0xFFFFC94D), onAccent = Color(0xFF121212), warning = Color(0xFFFF8A3D), danger = Color(0xFFFF5A4E), water = Color(0xFF7CC4FF),
        text = Color(0xFFF5F1E6), textMuted = Color(0xFFA69F8C), navBar = Color(0xFF0C0C0C),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 18.dp, hud = HudStyle.RING,
    )

    /** Deep-sea teal. */
    val OceanDeep = ThemeSpec(
        id = "ocean", name = "Ocean Deep",
        background = Color(0xFF0E1A1F), surface = Color(0xFF142A31), surfaceHigh = Color(0xFF1B3740), outline = Color(0xFF2F5A66),
        accent = Color(0xFF3FD8C8), onAccent = Color(0xFF06201D), warning = Color(0xFFFFB45E), danger = Color(0xFFFF6262), water = Color(0xFF5FB8FF),
        text = Color(0xFFE3F6F4), textMuted = Color(0xFF8BB0AE), navBar = Color(0xFF081317),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 16.dp, hud = HudStyle.RING, hapticScale = 0.9f,
    )

    /** Cherry-blossom pink on plum. */
    val Sakura = ThemeSpec(
        id = "sakura", name = "Sakura",
        background = Color(0xFF1A1216), surface = Color(0xFF261A20), surfaceHigh = Color(0xFF32222A), outline = Color(0xFF5A3D4B),
        accent = Color(0xFFFF9EC7), onAccent = Color(0xFF2A0F1C), warning = Color(0xFFFFB86B), danger = Color(0xFFFF5C7A), water = Color(0xFF9EC9FF),
        text = Color(0xFFFBEAF1), textMuted = Color(0xFFB898A8), navBar = Color(0xFF120C0F),
        bodyFont = GbFonts.Inter, displayFont = FontFamily.Serif, cornerRadius = 22.dp, hud = HudStyle.RING, hapticScale = 0.8f,
    )

    /** Moss and amber, like a campfire in the woods. */
    val ForestRanger = ThemeSpec(
        id = "forest", name = "Forest Ranger",
        background = Color(0xFF10150F), surface = Color(0xFF192118), surfaceHigh = Color(0xFF222C20), outline = Color(0xFF445440),
        accent = Color(0xFFD9A441), onAccent = Color(0xFF161008), warning = Color(0xFFE5793C), danger = Color(0xFFE0503E), water = Color(0xFF6FB7A8),
        text = Color(0xFFECEBDD), textMuted = Color(0xFF9DA593), navBar = Color(0xFF0B0F0A),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 12.dp, hud = HudStyle.RADAR, hapticScale = 0.9f,
    )

    /** Orange into violet dusk. */
    val Sunset = ThemeSpec(
        id = "sunset", name = "Sunset Boulevard",
        background = Color(0xFF171020), surface = Color(0xFF231830), surfaceHigh = Color(0xFF2E2040), outline = Color(0xFF553A6E),
        accent = Color(0xFFFF8A4C), onAccent = Color(0xFF1E0F08), warning = Color(0xFFFFD15C), danger = Color(0xFFFF4F6E), water = Color(0xFF7FB2FF),
        text = Color(0xFFFBEFE8), textMuted = Color(0xFFB59FC4), navBar = Color(0xFF100B17),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 20.dp, hud = HudStyle.RING, hapticScale = 1f,
    )

    /** Ice blue and snow white. */
    val Arctic = ThemeSpec(
        id = "arctic", name = "Arctic",
        background = Color(0xFF0C1419), surface = Color(0xFF141F27), surfaceHigh = Color(0xFF1C2A34), outline = Color(0xFF3A4F5E),
        accent = Color(0xFFBFEFFF), onAccent = Color(0xFF0C1A22), warning = Color(0xFFFFC46B), danger = Color(0xFFFF6B6B), water = Color(0xFF7FD8FF),
        text = Color(0xFFF4FBFF), textMuted = Color(0xFF9DB3C2), navBar = Color(0xFF081015),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 14.dp, hud = HudStyle.RADAR, hapticScale = 0.8f,
    )

    /** Lava orange on basalt. */
    val Volcano = ThemeSpec(
        id = "volcano", name = "Volcano",
        background = Color(0xFF120C0A), surface = Color(0xFF1E1411), surfaceHigh = Color(0xFF2A1C17), outline = Color(0xFF553329),
        accent = Color(0xFFFF5A1F), onAccent = Color(0xFFFFFFFF), warning = Color(0xFFFFC23D), danger = Color(0xFFFF2E2E), water = Color(0xFF6FA8FF),
        text = Color(0xFFFBEDE6), textMuted = Color(0xFFB09487), navBar = Color(0xFF0B0706),
        bodyFont = GbFonts.Inter, displayFont = FontFamily.Serif, cornerRadius = 6.dp, hud = HudStyle.RANK, hapticScale = 1.25f,
    )

    /** Royal purple and gold. */
    val MidnightRoyal = ThemeSpec(
        id = "royal", name = "Midnight Royal",
        background = Color(0xFF110E1C), surface = Color(0xFF1B1630), surfaceHigh = Color(0xFF241D3F), outline = Color(0xFF473A75),
        accent = Color(0xFFF2C14E), onAccent = Color(0xFF1A1206), warning = Color(0xFFFF9E4F), danger = Color(0xFFFF5470), water = Color(0xFF8FB4FF),
        text = Color(0xFFF2EEFF), textMuted = Color(0xFFA99FCC), navBar = Color(0xFF0B0914),
        bodyFont = FontFamily.Serif, displayFont = FontFamily.Serif, cornerRadius = 16.dp, hud = HudStyle.RANK, hapticScale = 1f,
    )

    /** Sand and terracotta. */
    val DesertStorm = ThemeSpec(
        id = "desert", name = "Desert Storm",
        background = Color(0xFF1A150F), surface = Color(0xFF272017), surfaceHigh = Color(0xFF332A1F), outline = Color(0xFF5E4D38),
        accent = Color(0xFFE9A15C), onAccent = Color(0xFF1F1309), warning = Color(0xFFF2D16B), danger = Color(0xFFD9533B), water = Color(0xFF6EB6C9),
        text = Color(0xFFF5ECDC), textMuted = Color(0xFFB5A38A), navBar = Color(0xFF120E0A),
        bodyFont = GbFonts.Inter, displayFont = FontFamily.Monospace, cornerRadius = 8.dp, hud = HudStyle.RADAR, hapticScale = 0.95f,
    )

    /** Northern lights green and violet. */
    val Aurora = ThemeSpec(
        id = "aurora", name = "Aurora",
        background = Color(0xFF0A1014), surface = Color(0xFF121B22), surfaceHigh = Color(0xFF19252E), outline = Color(0xFF34495A),
        accent = Color(0xFF6BFFB0), onAccent = Color(0xFF062014), warning = Color(0xFFC99BFF), danger = Color(0xFFFF6B8B), water = Color(0xFF7FD1FF),
        text = Color(0xFFEAFBF3), textMuted = Color(0xFF92ABB5), navBar = Color(0xFF060B0E),
        bodyFont = GbFonts.Inter, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 24.dp, hud = HudStyle.RING, hapticScale = 0.9f,
    )

    /** Level 50: black chrome and silver. */
    val ObsidianTitan = ThemeSpec(
        id = "titan", name = "Obsidian Titan",
        background = Color(0xFF0A0A0B), surface = Color(0xFF151517), surfaceHigh = Color(0xFF1F1F22), outline = Color(0xFF45454B),
        accent = Color(0xFFE6E8EE), onAccent = Color(0xFF0A0A0B), warning = Color(0xFFFFB347), danger = Color(0xFFFF4B4B), water = Color(0xFF9CC8FF),
        text = Color(0xFFFFFFFF), textMuted = Color(0xFF9C9CA6), navBar = Color(0xFF050506),
        bodyFont = GbFonts.SpaceGrotesk, displayFont = GbFonts.SpaceGrotesk, cornerRadius = 2.dp, hud = HudStyle.RANK, hapticScale = 1.2f,
    )

    val all: List<ThemeSpec> = listOf(
        Buddy, TacticalOps, Starship, RetroArcade, DemonHunter, NeonRunner, QuestRPG, BuddyGold,
        OceanDeep, Sakura, ForestRanger, Sunset, Arctic, Volcano, MidnightRoyal, DesertStorm, Aurora, ObsidianTitan,
    )
    fun byId(id: String?): ThemeSpec = all.firstOrNull { it.id == id } ?: Buddy

    /** Font keys used in theme JSON. */
    val fonts: Map<String, FontFamily> = linkedMapOf(
        "inter" to GbFonts.Inter, "grotesk" to GbFonts.SpaceGrotesk, "mono" to FontFamily.Monospace,
        "serif" to FontFamily.Serif, "sans" to FontFamily.SansSerif,
    )
    fun fontKey(f: FontFamily): String = fonts.entries.firstOrNull { it.value == f }?.key ?: "inter"
}

/** The active theme (built-in, downloaded or user-made). Implemented by the themes feature. */
interface ThemeSource {
    val current: kotlinx.coroutines.flow.Flow<ThemeSpec>
}
