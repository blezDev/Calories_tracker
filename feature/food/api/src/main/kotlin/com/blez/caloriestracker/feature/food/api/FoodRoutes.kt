package com.blez.caloriestracker.feature.food.api

import kotlinx.serialization.Serializable

/** Today's food log. */
@Serializable
data object FoodRoute

/** Thali builder / food picker. [mealType] is a MealType name; null lets the screen guess from the time of day. */
@Serializable
data class ThaliRoute(val mealType: String? = null)

/** Scan a packaged food's nutrition label into a custom food. */
@Serializable
data object ScanLabelRoute

/** Photograph a meal; on-device vision suggests dishes and portions to confirm. */
@Serializable
data object SnapMealRoute
