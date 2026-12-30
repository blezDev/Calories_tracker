package com.blez.caloriestracker.core.model

import java.time.LocalDate

enum class FoodCategory { BREAD, RICE, DAL, SABZI, CURD, SALAD, PROTEIN, SNACK, FRUIT, DRINK, SWEET, OTHER }

/** Thali compartments the live plate drawing uses. */
enum class PlateSlot { ROTI, KATORI, RICE, SALAD, SIDE }

data class Food(
    val id: Long,
    val name: String,
    val aliases: List<String>,
    val portionLabel: String,
    val portionGrams: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val category: FoodCategory,
    val plateSlot: PlateSlot,
    val isVeg: Boolean,
    val isCustom: Boolean = false,
)

enum class MealType(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snacks"),
}

data class MealEntry(
    val id: Long = 0,
    val date: LocalDate,
    val mealType: MealType,
    val foodId: Long,
    val foodName: String,
    val portions: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val loggedAtEpochMs: Long,
)

data class Macros(
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
) {
    operator fun plus(other: Macros) =
        Macros(kcal + other.kcal, proteinG + other.proteinG, carbsG + other.carbsG, fatG + other.fatG)
}
