package com.blez.caloriestracker.feature.hydration.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.core.navigation.TopLevelTab
import com.blez.caloriestracker.feature.hydration.api.HydrationRoute
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import com.blez.caloriestracker.feature.hydration.impl.reminder.WaterReminderSchedulerImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class HydrationEntry @Inject constructor() : FeatureEntry {
    override val tab = TopLevelTab(HydrationRoute, "Water", GbIcons.Water, order = 20)

    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<HydrationRoute> {
            HydrationRoute(hiltViewModel(), onBack = { navController.popBackStack() })
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HydrationModule {
    @Binds @IntoSet abstract fun entry(e: HydrationEntry): FeatureEntry
    @Binds abstract fun scheduler(impl: WaterReminderSchedulerImpl): WaterReminderScheduler
}
