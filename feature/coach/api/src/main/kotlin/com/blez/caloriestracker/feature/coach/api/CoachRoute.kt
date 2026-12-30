package com.blez.caloriestracker.feature.coach.api

import kotlinx.serialization.Serializable

/** The coach chat; [prompt] pre-fills the message box, or is sent straight away with [send]. */
@Serializable data class CoachRoute(val prompt: String? = null, val send: Boolean = false)
