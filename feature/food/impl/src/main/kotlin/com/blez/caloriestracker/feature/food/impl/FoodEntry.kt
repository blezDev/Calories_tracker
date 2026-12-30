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
            FoodLogRoute(hiltViewModel(), onAdd = { navController.navigate(ThaliRoute(it?.name)) })
        }
        builder.composable<ThaliRoute> {
            ThaliRoute(hiltViewModel(), onBack = { navController.popBackStack() })
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class FoodModule {
    @Binds @IntoSet abstract fun entry(e: FoodEntry): FeatureEntry
}
