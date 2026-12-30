package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

enum class RecipeDiet(val label: String) { VEGAN("Vegan"), VEG("Veg"), EGG("Egg"), NONVEG("Non-veg") }

enum class RecipeCategory(val label: String) {
    STARTER("Starter"), SNACK("Snack"), MAIN("Main"), CURRY("Curry"), SIDE("Side"), BREAD("Bread"), BREAKFAST("Breakfast"), DESSERT("Sweet")
}

@Serializable
data class RecipeIngredient(val text: String, val key: String, val optional: Boolean = false)

@Serializable
data class RecipeStep(val text: String, val timerSec: Int? = null)

/** How to cook it in the air fryer (every recipe has one). */
@Serializable
data class AirFryerSpec(val tempC: Int, val minutes: Int, val tray: Boolean = false, val preheat: Boolean = true, val flipAtMin: Int? = null)

/** A recipe; macros are per serving. */
@Serializable
data class Recipe(
    val id: String,
    val name: String,
    val description: String,
    val cuisine: String = "Indian",
    val mealTypes: List<MealType> = emptyList(),
    val diet: RecipeDiet,
    val category: RecipeCategory,
    val servings: Int,
    val prepMin: Int,
    val cookMin: Int,
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val ingredients: List<RecipeIngredient>,
    val steps: List<RecipeStep>,
    val airFryer: AirFryerSpec,
    val tags: List<String> = emptyList(),
    /** Converted from an oven/stove recipe by rules. */
    val adapted: Boolean = false,
    /** Online recipes give only kcal and protein; carbs and fat are unknown. */
    val partialMacros: Boolean = false,
    /** Where it came from, shown as a credit ("RecipeAPI"). Null for bundled recipes. */
    val source: String? = null,
) {
    val totalMin get() = prepMin + cookMin
    val isHighProtein get() = proteinG >= 20
    /** Stable negative id used for MealEntry.foodId when a recipe is logged. */
    val logId: Long get() = -(id.hashCode().toLong() and 0x7fffffffL) - 1

    fun fits(diet: DietPreference): Boolean = when (diet) {
        DietPreference.VEGAN -> this.diet == RecipeDiet.VEGAN
        DietPreference.VEG, DietPreference.JAIN -> this.diet == RecipeDiet.VEG || this.diet == RecipeDiet.VEGAN
        DietPreference.EGGETARIAN -> this.diet != RecipeDiet.NONVEG
        DietPreference.NON_VEG -> true
    }
}

/** A pantry item; [key] matches RecipeIngredient.key. */
data class PantryItem(
    val id: Long,
    val name: String,
    val key: String,
    val quantity: String?,
    val expiresEpochDay: Long?,
    val addedEpochDay: Long,
)
