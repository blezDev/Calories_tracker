package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.ExerciseCategory
import com.blez.caloriestracker.core.model.MuscleGroup

/** Rest-day recovery: a 10-15 min mobility session leaning towards muscles that are still recovering. */
object RestDayPlan {
    const val HOLD_SEC = 60

    fun isMobility(e: Exercise): Boolean {
        val n = e.name.lowercase()
        return e.category == ExerciseCategory.MOBILITY || "stretch" in n || "yoga" in n || "pose" in n
    }

    fun mobility(all: List<Exercise>, recovering: Set<MuscleGroup>, count: Int = 8): List<Exercise> {
        val pool = all.filter(::isMobility).distinctBy { it.name.lowercase() }
        val ranked = pool.sortedByDescending { e ->
            val hit = (MuscleMap.primary(e) + MuscleMap.secondary(e)).count { it in recovering }
            hit * 10 + (if (e.imageUrl != null) 1 else 0)
        }
        // Keep variety: no more than two moves for the same main muscle.
        val picked = mutableListOf<Exercise>()
        val perMuscle = mutableMapOf<MuscleGroup?, Int>()
        for (e in ranked) {
            val m = MuscleMap.primary(e).firstOrNull()
            if ((perMuscle[m] ?: 0) >= 2) continue
            picked += e
            perMuscle[m] = (perMuscle[m] ?: 0) + 1
            if (picked.size == count) break
        }
        return picked
    }

    /** Whole days since the last lifting/cardio session, or null if none. */
    fun daysSince(lastStartMs: Long?, nowMs: Long): Int? = lastStartMs?.let { ((nowMs - it) / DeloadCalc.DAY_MS).toInt() }
}
