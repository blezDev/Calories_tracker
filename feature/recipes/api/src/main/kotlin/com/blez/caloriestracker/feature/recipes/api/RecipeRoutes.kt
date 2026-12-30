package com.blez.caloriestracker.feature.recipes.api

import kotlinx.serialization.Serializable

@Serializable data object RecipesRoute
@Serializable data class RecipeRoute(val id: String)
/** [ingredients]: comma-separated, e.g. from voice ("paneer, capsicum"). */
@Serializable data class WhatCanICookRoute(val ingredients: String? = null)
@Serializable data object PantryRoute
@Serializable data object MealPrepRoute
