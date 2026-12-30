package com.blez.caloriestracker.feature.food.api

import kotlinx.serialization.Serializable

/** Today's food log. */
@Serializable
data object FoodRoute

/** Thali builder / food picker. [mealType] is a MealType name; null lets the screen guess from the time of day. */
@Serializable
data class ThaliRoute(val mealType: String? = null)
