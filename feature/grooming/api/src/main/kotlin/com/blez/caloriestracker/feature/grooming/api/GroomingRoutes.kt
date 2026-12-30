package com.blez.caloriestracker.feature.grooming.api

import kotlinx.serialization.Serializable

/** Face card: results, recommendations, routine. */
@Serializable data object GroomingRoute
/** Guided 3-angle face scan. */
@Serializable data object GroomScanRoute
/** Skin and hair questions; [afterScan] continues to the card when saved. */
@Serializable data class GroomQuizRoute(val afterScan: Boolean = false)
