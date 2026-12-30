package com.blez.caloriestracker.feature.coach.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.coach.api.CoachRoute
import com.blez.caloriestracker.feature.settings.api.SmartSuggestionsRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class CoachEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<CoachRoute> {
            CoachScreen(hiltViewModel(), onBack = { navController.popBackStack() }, onSetup = { navController.navigate(SmartSuggestionsRoute) })
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CoachModule {
    @Binds @IntoSet abstract fun entry(e: CoachEntry): FeatureEntry
}
