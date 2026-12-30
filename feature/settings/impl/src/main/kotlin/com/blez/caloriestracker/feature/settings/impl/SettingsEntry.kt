package com.blez.caloriestracker.feature.settings.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.hydration.api.HydrationRoute
import com.blez.caloriestracker.feature.settings.api.SettingsRoute
import com.blez.caloriestracker.feature.updates.api.UpdatesRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class SettingsEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<SettingsRoute> {
            SettingsRoute(
                vm = hiltViewModel(),
                onBack = { navController.popBackStack() },
                onWater = { navController.navigate(HydrationRoute) },
                onUpdates = { navController.navigate(UpdatesRoute) },
                // Clearing onboardingComplete makes the app restart the graph at onboarding.
                onRedoSetup = {},
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SettingsModule {
    @Binds @IntoSet abstract fun entry(e: SettingsEntry): FeatureEntry
}
