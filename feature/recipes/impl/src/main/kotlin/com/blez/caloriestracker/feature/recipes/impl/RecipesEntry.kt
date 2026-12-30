package com.blez.caloriestracker.feature.recipes.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.recipes.api.MealPrepRoute
import com.blez.caloriestracker.feature.recipes.api.PantryRoute
import com.blez.caloriestracker.feature.recipes.api.RecipeRoute
import com.blez.caloriestracker.feature.recipes.api.RecipesRoute
import com.blez.caloriestracker.feature.recipes.api.WhatCanICookRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class RecipesEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        val back: () -> Unit = { navController.popBackStack() }
        val open: (String) -> Unit = { navController.navigate(RecipeRoute(it)) }
        builder.composable<RecipesRoute> {
            RecipeListScreen(
                hiltViewModel(), back, open,
                onWhatCanICook = { navController.navigate(WhatCanICookRoute()) },
                onPantry = { navController.navigate(PantryRoute) },
                onMealPrep = { navController.navigate(MealPrepRoute) },
            )
        }
        builder.composable<RecipeRoute> { RecipeDetailScreen(hiltViewModel(), back) }
        builder.composable<WhatCanICookRoute> {
            WhatCanICookScreen(hiltViewModel(), back, open, onPantry = { navController.navigate(PantryRoute) { launchSingleTop = true } })
        }
        builder.composable<PantryRoute> {
            PantryScreen(hiltViewModel(), back, onCook = { navController.navigate(WhatCanICookRoute()) { launchSingleTop = true } })
        }
        builder.composable<MealPrepRoute> { MealPrepScreen(hiltViewModel(), back, open) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RecipesModule {
    @Binds @IntoSet abstract fun entry(e: RecipesEntry): FeatureEntry
}
