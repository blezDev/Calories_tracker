package com.blez.caloriestracker.feature.extras.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.extras.api.BarcodeRoute
import com.blez.caloriestracker.feature.extras.api.CaffeineRoute
import com.blez.caloriestracker.feature.extras.api.FastingRoute
import com.blez.caloriestracker.feature.extras.api.GroceryRoute
import com.blez.caloriestracker.feature.extras.api.HealthConnectRoute
import com.blez.caloriestracker.feature.extras.api.MealPlannerRoute
import com.blez.caloriestracker.feature.extras.api.PlanAheadRoute
import com.blez.caloriestracker.feature.extras.api.RestaurantRoute
import com.blez.caloriestracker.feature.extras.api.SupplementsRoute
import com.blez.caloriestracker.feature.extras.impl.barcode.BarcodeScreen
import com.blez.caloriestracker.feature.extras.impl.caffeine.CaffeineScreen
import com.blez.caloriestracker.feature.extras.impl.fasting.FastingScreen
import com.blez.caloriestracker.feature.extras.impl.health.HealthScreen
import com.blez.caloriestracker.feature.extras.impl.mealplan.GroceryScreen
import com.blez.caloriestracker.feature.extras.impl.mealplan.MealPlannerScreen
import com.blez.caloriestracker.feature.extras.impl.plan.PlanAheadScreen
import com.blez.caloriestracker.feature.extras.impl.restaurant.RestaurantScreen
import com.blez.caloriestracker.feature.extras.impl.supplements.SupplementsScreen
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class ExtrasEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        val back: () -> Unit = { navController.popBackStack() }
        builder.composable<FastingRoute> { FastingScreen(hiltViewModel(), back) }
        builder.composable<SupplementsRoute> { SupplementsScreen(hiltViewModel(), back) }
        builder.composable<CaffeineRoute> { CaffeineScreen(hiltViewModel(), back) }
        builder.composable<RestaurantRoute> { RestaurantScreen(hiltViewModel(), back) }
        builder.composable<PlanAheadRoute> { PlanAheadScreen(hiltViewModel(), back) }
        builder.composable<HealthConnectRoute> { HealthScreen(hiltViewModel(), back) }
        builder.composable<MealPlannerRoute> {
            MealPlannerScreen(
                hiltViewModel(), back,
                onRecipe = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.RecipeRoute(it)) },
                onGrocery = { navController.navigate(GroceryRoute(it)) },
            )
        }
        builder.composable<GroceryRoute> { GroceryScreen(hiltViewModel(), back) }
        builder.composable<BarcodeRoute> {
            BarcodeScreen(
                hiltViewModel(), back,
                onSaved = { id ->
                    // Same hand-off as the label scanner: the thali picks the new food up.
                    navController.previousBackStackEntry?.savedStateHandle?.set(SCANNED_FOOD_ID, id)
                    navController.popBackStack()
                },
                onScanLabel = {
                    navController.popBackStack()
                    navController.navigate(com.blez.caloriestracker.feature.food.api.ScanLabelRoute)
                },
            )
        }
    }

    private companion object { const val SCANNED_FOOD_ID = "scannedFoodId" }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ExtrasModule {
    @Binds @IntoSet abstract fun entry(e: ExtrasEntry): FeatureEntry
}
