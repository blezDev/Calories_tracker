package com.blez.caloriestracker.feature.food.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.core.navigation.TopLevelTab
import com.blez.caloriestracker.feature.food.api.FoodRoute
import com.blez.caloriestracker.feature.food.api.ThaliRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class FoodEntry @Inject constructor() : FeatureEntry {
    override val tab = TopLevelTab(FoodRoute, "Food", GbIcons.Food, order = 10)

    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<FoodRoute> {
            FoodLogRoute(
                hiltViewModel(), onAdd = { navController.navigate(ThaliRoute(it?.name)) },
                onRecipes = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.RecipesRoute) },
                onCook = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.WhatCanICookRoute()) },
                onVoice = { navController.navigate(com.blez.caloriestracker.feature.voice.api.VoiceRoute("FOOD")) },
                onOpen = { navController.navigate(it) },
            )
        }
        builder.composable<ThaliRoute> { entry ->
            ThaliRoute(hiltViewModel(), results = entry.savedStateHandle, onBack = { navController.popBackStack() }, onScan = { navController.navigate(com.blez.caloriestracker.feature.food.api.ScanLabelRoute) }, onSnap = { navController.navigate(com.blez.caloriestracker.feature.food.api.SnapMealRoute) }, onBarcode = { navController.navigate(com.blez.caloriestracker.feature.extras.api.BarcodeRoute) })
        }
        builder.composable<com.blez.caloriestracker.feature.food.api.SnapMealRoute> {
            com.blez.caloriestracker.feature.food.impl.snap.SnapMealScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onAdd = { enc ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(ThaliViewModel.SNAP_FOODS, enc)
                    navController.popBackStack()
                },
            )
        }
        builder.composable<com.blez.caloriestracker.feature.food.api.ScanLabelRoute> {
            com.blez.caloriestracker.feature.food.impl.label.LabelScanScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onSaved = { id ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(ThaliViewModel.SCANNED_FOOD_ID, id)
                    navController.popBackStack()
                },
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class FoodModule {
    @Binds @IntoSet abstract fun entry(e: FoodEntry): FeatureEntry
}
