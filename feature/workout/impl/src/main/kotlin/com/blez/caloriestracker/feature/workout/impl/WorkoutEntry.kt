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
            )
        }
        builder.composable<LoggerRoute> {
            LoggerScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onAddExercise = { navController.navigate(ExerciseLibraryRoute(pickForWorkout = true)) },
                onOpenExercise = { navController.navigate(ExerciseDetailRoute(it)) },
                onFinished = { navController.popBackStack(TrainRoute, inclusive = false) },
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
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WorkoutModule {
    @Binds @IntoSet abstract fun entry(e: WorkoutEntry): FeatureEntry
}
