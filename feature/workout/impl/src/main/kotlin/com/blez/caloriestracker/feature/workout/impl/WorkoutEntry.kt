package com.blez.caloriestracker.feature.workout.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.core.navigation.TopLevelTab
import com.blez.caloriestracker.feature.workout.api.ExerciseDetailRoute
import com.blez.caloriestracker.feature.workout.api.ExerciseLibraryRoute
import com.blez.caloriestracker.feature.workout.api.HistoryRoute
import com.blez.caloriestracker.feature.workout.api.HiitRoute
import com.blez.caloriestracker.feature.workout.api.PlatesRoute
import com.blez.caloriestracker.feature.workout.api.ProgramsRoute
import com.blez.caloriestracker.feature.workout.impl.tools.HiitScreen
import com.blez.caloriestracker.feature.workout.impl.tools.PlatesScreen
import com.blez.caloriestracker.feature.workout.impl.tools.ProgramsScreen
import com.blez.caloriestracker.feature.workout.api.LoggerRoute
import com.blez.caloriestracker.feature.workout.api.PrWallRoute
import com.blez.caloriestracker.feature.workout.api.TrainRoute
import com.blez.caloriestracker.feature.workout.impl.history.HistoryScreen
import com.blez.caloriestracker.feature.workout.impl.history.PrWallScreen
import com.blez.caloriestracker.feature.workout.impl.history.TrainScreen
import com.blez.caloriestracker.feature.workout.impl.library.ExerciseDetailScreen
import com.blez.caloriestracker.feature.workout.impl.library.LibraryScreen
import com.blez.caloriestracker.feature.workout.impl.logger.LoggerScreen
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class WorkoutEntry @Inject constructor() : FeatureEntry {
    override val tab = TopLevelTab(TrainRoute, "Train", GbIcons.Flame, order = 5)

    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<TrainRoute> {
            TrainScreen(
                hiltViewModel(),
                onResume = { navController.navigate(LoggerRoute) { launchSingleTop = true } },
                onLibrary = { navController.navigate(ExerciseLibraryRoute()) },
                onHistory = { navController.navigate(HistoryRoute) },
                onPrs = { navController.navigate(PrWallRoute) },
                onPrograms = { navController.navigate(ProgramsRoute) },
                onPlates = { navController.navigate(PlatesRoute()) },
                onHiit = { navController.navigate(HiitRoute) },
                onPhotos = { navController.navigate(com.blez.caloriestracker.feature.body.api.PhotosRoute()) },
                onHeatmap = { navController.navigate(com.blez.caloriestracker.feature.workout.api.HeatmapRoute) },
                onInjuries = { navController.navigate(com.blez.caloriestracker.feature.body.api.InjuriesRoute) },
                onGrooming = { navController.navigate(com.blez.caloriestracker.feature.grooming.api.GroomingRoute) },
                onCoach = { navController.navigate(com.blez.caloriestracker.feature.coach.api.CoachRoute("Talk me through today's workout idea")) },
            )
        }
        builder.composable<com.blez.caloriestracker.feature.workout.api.HeatmapRoute> {
            com.blez.caloriestracker.feature.workout.impl.heatmap.HeatmapScreen(hiltViewModel(), onBack = { navController.popBackStack() })
        }
        builder.composable<LoggerRoute> {
            LoggerScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onAddExercise = { navController.navigate(ExerciseLibraryRoute(pickForWorkout = true)) },
                onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                onFinished = { navController.popBackStack(TrainRoute, inclusive = false) },
                onPlates = { navController.navigate(PlatesRoute(it)) },
                onAsk = { navController.navigate(com.blez.caloriestracker.feature.coach.api.CoachRoute(it, send = true)) },
            )
        }
        builder.composable<ExerciseLibraryRoute> {
            LibraryScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(ExerciseDetailRoute(it.id)) },
                onAdded = { navController.popBackStack() },
            )
        }
        builder.composable<ExerciseDetailRoute> {
            ExerciseDetailScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onAdded = {
                    navController.navigate(LoggerRoute) {
                        popUpTo(TrainRoute)
                        launchSingleTop = true
                    }
                },
            )
        }
        builder.composable<HistoryRoute> { HistoryScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<PrWallRoute> { PrWallScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<ProgramsRoute> { ProgramsScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<PlatesRoute> { PlatesScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
        builder.composable<HiitRoute> { HiitScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WorkoutModule {
    @Binds @IntoSet abstract fun entry(e: WorkoutEntry): FeatureEntry
}
