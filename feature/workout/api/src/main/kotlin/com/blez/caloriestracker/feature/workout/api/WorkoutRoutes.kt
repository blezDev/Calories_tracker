package com.blez.caloriestracker.feature.workout.api

import kotlinx.serialization.Serializable

/** Train tab: start/resume a workout, library, history, PRs. */
@Serializable
data object TrainRoute

/** The active workout logger. */
@Serializable
data object LoggerRoute

/** Exercise library. [pickForWorkout] = tapping an exercise adds it to the active workout. */
@Serializable
data class ExerciseLibraryRoute(val pickForWorkout: Boolean = false)

@Serializable
data class ExerciseDetailRoute(val exerciseId: String)

@Serializable
data object HistoryRoute

@Serializable
data object PrWallRoute
