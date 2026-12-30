package com.blez.caloriestracker.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalThemeSpec = staticCompositionLocalOf { Themes.Buddy }

/** Shortcut: `Gb.spec.accent`, `Gb.type.number`. */
object Gb {
    val spec: ThemeSpec @Composable get() = LocalThemeSpec.current
    val type: GbType @Composable get() = GbType(LocalThemeSpec.current)
}

class GbType(spec: ThemeSpec) {
    val bigNumber = TextStyle(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp)
    val number = TextStyle(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    val title = TextStyle(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
    val headline = TextStyle(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp)
    val body = TextStyle(fontFamily = spec.bodyFont, fontSize = 14.sp, lineHeight = 20.sp)
    val bodyStrong = TextStyle(fontFamily = spec.bodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp)
    val label = TextStyle(fontFamily = spec.bodyFont, fontSize = 12.sp, lineHeight = 16.sp)
    val overline = TextStyle(fontFamily = spec.bodyFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.9.sp)
}

@Composable
fun GymBuddyTheme(spec: ThemeSpec = Themes.Buddy, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = spec.accent,
        onPrimary = spec.onAccent,
        secondary = spec.water,
        background = spec.background,
        onBackground = spec.text,
        surface = spec.surface,
        onSurface = spec.text,
        surfaceVariant = spec.surfaceHigh,
        onSurfaceVariant = spec.textMuted,
        outline = spec.outline,
        error = spec.danger,
    )
    val base = Typography()
    val typography = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = spec.displayFont),
        headlineMedium = base.headlineMedium.copy(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontFamily = spec.displayFont, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontFamily = spec.bodyFont, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontFamily = spec.bodyFont),
        bodyMedium = base.bodyMedium.copy(fontFamily = spec.bodyFont),
        bodySmall = base.bodySmall.copy(fontFamily = spec.bodyFont),
        labelLarge = base.labelLarge.copy(fontFamily = spec.bodyFont, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = spec.bodyFont),
    )
    CompositionLocalProvider(LocalThemeSpec provides spec) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
