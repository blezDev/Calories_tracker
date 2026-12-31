package com.blez.caloriestracker.feature.extras.api

import kotlinx.serialization.Serializable

/** Fasting timer. */
@Serializable data object FastingRoute

/** Supplements checklist and setup. */
@Serializable data object SupplementsRoute

/** Caffeine log with the bedtime check. */
@Serializable data object CaffeineRoute

/** Eating out: estimate a restaurant meal. [mealType] is a MealType name. */
@Serializable data class RestaurantRoute(val mealType: String? = null)

/** Scan a packaged food's barcode; returns a food id to the thali like the label scanner. */
@Serializable data object BarcodeRoute

/** Calorie cycling and festival days. */
@Serializable data object PlanAheadRoute

/** Mon–Sun meal planner. */
@Serializable data object MealPlannerRoute

/** A week's grocery list from the planner; [weekStart] is the Monday's epoch day (null = this week). */
@Serializable data class GroceryRoute(val weekStart: Long? = null)

/** Health Connect sync. */
@Serializable data object HealthConnectRoute
