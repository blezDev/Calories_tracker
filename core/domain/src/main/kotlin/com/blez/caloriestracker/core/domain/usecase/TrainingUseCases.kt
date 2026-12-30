package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.MuscleLoad
import com.blez.caloriestracker.core.domain.calc.MuscleLoadCalc
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/** Muscle load over the last 7 days (rolling), refreshed whenever a set is logged. */
class ObserveMuscleLoad @Inject constructor(
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val time: TimeProvider,
) {
    operator fun invoke(): Flow<MuscleLoad> {
        val now = time.nowMs()
        val catalogue = flow { emit(exercises.all().associateBy { it.id }) }
        // Upper bound far ahead so sets logged after this flow starts are included too.
        return combine(workouts.completedSetsBetween(now - 7 * 86_400_000L, Long.MAX_VALUE), catalogue) { sets, map ->
            MuscleLoadCalc.compute(sets, map, time.nowMs())
        }
    }
}


/** Starts (or continues) a rest-day mobility session with timed holds. Returns false if a workout is already running. */
class StartMobilitySession @Inject constructor(
    private val workouts: WorkoutRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(moves: List<com.blez.caloriestracker.core.model.Exercise>): Boolean {
        if (workouts.activeNow() != null) return false
        if (moves.isEmpty()) return false
        val id = workouts.start("Mobility", time.nowMs())
        workouts.setRest(id, null, 15)
        moves.forEach { workouts.addExercise(id, it, sets = 1, weightKg = null, reps = null, durationSec = com.blez.caloriestracker.core.domain.calc.RestDayPlan.HOLD_SEC) }
        return true
    }
}
