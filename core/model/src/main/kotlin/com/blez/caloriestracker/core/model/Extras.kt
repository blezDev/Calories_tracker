package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

/** Fasting plans: hours fasting : hours eating. */
enum class FastPlan(val label: String, val fastHours: Int) {
    P16_8("16:8", 16), P18_6("18:6", 18), P20_4("20:4", 20), OMAD("OMAD", 23), CUSTOM("Custom", 14);
}

data class FastSession(val id: Long, val startMs: Long, val endMs: Long?, val targetHours: Int, val plan: String) {
    val active get() = endMs == null
}

/** A supplement you take; [kcal]/[proteinG] are per dose (whey logs them as food). */
@Serializable
data class Supplement(
    val id: String,
    val name: String,
    val dose: String,
    /** Minutes after midnight. */
    val minute: Int,
    val reminder: Boolean = false,
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
)

/** A planned higher-kcal day (festival, wedding, cheat day). [plannedOnEpochDay]: days before it aren't trimmed. */
@Serializable
data class FestivalDay(val epochDay: Long, val name: String, val extraKcal: Int, val plannedOnEpochDay: Long)

data class CaffeineEntry(val id: Long, val atMs: Long, val mg: Int, val label: String)

data class MealPlanSlot(val id: Long, val epochDay: Long, val mealType: MealType, val recipeId: String, val servings: Double)

data class GroceryItem(val name: String, val key: String, val aisle: String, val recipes: List<String>, val inPantry: Boolean)

/** A packaged food found by barcode; macros per 100 g/ml and per serving when known. */
@Serializable
data class BarcodeProduct(
    val code: String,
    val name: String,
    val brand: String? = null,
    val kcal100: Double,
    val protein100: Double,
    val carbs100: Double,
    val fat100: Double,
    val servingG: Double? = null,
    val servingLabel: String? = null,
    val liquid: Boolean = false,
)

/** Today's numbers read from Health Connect. Null fields weren't available or weren't allowed. */
data class HealthSnapshot(
    val steps: Long? = null,
    val activeKcal: Int? = null,
    val sleepHours: Double? = null,
    val weightKg: Double? = null,
    val avgHeartRate: Int? = null,
    val otherWorkouts: Int? = null,
    val lastSyncMs: Long? = null,
)
