package com.blez.caloriestracker.feature.onboarding.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.onboarding.api.OnboardingRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class OnboardingEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<OnboardingRoute> {
            // Finishing sets onboardingComplete; the app reacts by starting a fresh graph at Home.
            OnboardingRoute(hiltViewModel(), onDone = {})
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class OnboardingModule {
    @Binds @IntoSet abstract fun entry(e: OnboardingEntry): FeatureEntry
}
