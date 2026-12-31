package com.blez.caloriestracker.feature.progress.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.navigation.AppOverlay
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.progress.api.ProgressRoute
import com.blez.caloriestracker.feature.progress.api.WeeklyReportRoute
import com.blez.caloriestracker.feature.progress.api.WeightRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class ProgressEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<ProgressRoute> {
            ProgressScreen(
                hiltViewModel(), onBack = { navController.popBackStack() }, onReport = { navController.navigate(WeeklyReportRoute()) }, onWeight = { navController.navigate(WeightRoute) },
                onRecap = { navController.navigate(com.blez.caloriestracker.feature.progress.api.MonthlyRecapRoute()) },
                onPrWall = { navController.navigate(com.blez.caloriestracker.feature.progress.api.PrWallRoute) },
            )
        }
        builder.composable<com.blez.caloriestracker.feature.progress.api.MonthlyRecapRoute> { MonthlyRecapScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<com.blez.caloriestracker.feature.progress.api.PrWallRoute> { PrWallScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<WeightRoute> { WeightScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<WeeklyReportRoute>(deepLinks = listOf(navDeepLink { uriPattern = REPORT_LINK })) {
            ReportScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onWeek = { w -> navController.navigate(WeeklyReportRoute(w.toEpochDay())) },
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ProgressModule {
    @Binds @IntoSet abstract fun entry(e: ProgressEntry): FeatureEntry
    @Binds @IntoSet abstract fun overlay(o: GameOverlay): AppOverlay
    @Binds @IntoSet abstract fun init(i: WeeklyReportInitializer): AppInitializer
    @Binds @IntoSet abstract fun lapse(i: LapseInitializer): AppInitializer
}
