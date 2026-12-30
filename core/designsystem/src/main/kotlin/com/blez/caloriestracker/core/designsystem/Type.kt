package com.blez.caloriestracker.core.designsystem

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

@OptIn(ExperimentalTextApi::class)
object GbFonts {
    private fun inter(w: Int) = Font(
        R.font.inter_variable, weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)),
    )

    private fun grotesk(w: Int) = Font(
        R.font.space_grotesk_variable, weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)),
    )

    val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))
    val SpaceGrotesk = FontFamily(grotesk(500), grotesk(700))
}
