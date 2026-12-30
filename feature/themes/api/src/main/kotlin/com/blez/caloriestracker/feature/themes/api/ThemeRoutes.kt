package com.blez.caloriestracker.feature.themes.api

import kotlinx.serialization.Serializable

/** Pick a theme; import/export .gbtheme. */
@Serializable data object ThemesRoute
/** Theme studio: edit a copy of [baseId] (or an existing user theme). */
@Serializable data class ThemeStudioRoute(val baseId: String = "buddy")
