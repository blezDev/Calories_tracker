package com.blez.caloriestracker.feature.home.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.core.navigation.TopLevelTab
import com.blez.caloriestracker.feature.food.api.ThaliRoute
import com.blez.caloriestracker.feature.home.api.HomeRoute
import com.blez.caloriestracker.feature.hydration.api.HydrationRoute
import com.blez.caloriestracker.feature.settings.api.SettingsRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class HomeEntry @Inject constructor() : FeatureEntry {
    override val tab = TopLevelTab(HomeRoute, "Home", GbIcons.Home, order = 0)

    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<HomeRoute> {
            HomeRoute(
                viewModel = hiltViewModel(),
                onAddFood = { type -> navController.navigate(ThaliRoute(type?.name)) },
                onOpenWater = { navController.navigate(HydrationRoute) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenInjuries = { navController.navigate(com.blez.caloriestracker.feature.body.api.InjuriesRoute) },
                onOpenLogger = { navController.navigate(com.blez.caloriestracker.feature.workout.api.LoggerRoute) },
                onOpenTrain = { navController.navigate(com.blez.caloriestracker.feature.workout.api.TrainRoute) { launchSingleTop = true } },
                onOpenRecipe = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.RecipeRoute(it)) },
                onOpenRecipes = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.RecipesRoute) },
                onOpenPantry = { navController.navigate(com.blez.caloriestracker.feature.recipes.api.PantryRoute) },
                onOpenCoach = { navController.navigate(com.blez.caloriestracker.feature.coach.api.CoachRoute()) },
                onVoice = { navController.navigate(com.blez.caloriestracker.feature.voice.api.VoiceRoute()) },
                onProgress = { navController.navigate(com.blez.caloriestracker.feature.progress.api.ProgressRoute) },
                onAlarms = { navController.navigate(com.blez.caloriestracker.feature.alarms.api.AlarmsRoute) },
                onOpen = { navController.navigate(it) },
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HomeModule {
    @Binds @IntoSet abstract fun entry(e: HomeEntry): FeatureEntry
}
