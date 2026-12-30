package com.blez.caloriestracker.feature.alarms.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.domain.repository.MorningBriefingSource
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.alarms.api.AlarmEditRoute
import com.blez.caloriestracker.feature.alarms.api.AlarmsRoute
import com.blez.caloriestracker.feature.hydration.api.HydrationRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class AlarmsEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<AlarmsRoute> {
            AlarmsScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onEdit = { id, type -> navController.navigate(AlarmEditRoute(id, type.name)) },
                onWater = { navController.navigate(HydrationRoute) },
            )
        }
        builder.composable<AlarmEditRoute> { AlarmEditScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AlarmsModule {
    @Binds @IntoSet abstract fun entry(e: AlarmsEntry): FeatureEntry
    @Binds @IntoSet abstract fun init(i: AlarmsInitializer): AppInitializer
    @Binds abstract fun briefing(b: MorningBriefing): MorningBriefingSource
}
