package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.LoggedSet

/** "Machine busy": alternatives that hit the same main muscles with a similar movement, using your equipment. */
object ExerciseSwap {
    fun alternatives(
        current: Exercise,
        all: List<Exercise>,
        profile: EquipmentProfile,
        avoid: (Exercise) -> Boolean = { false },
        count: Int = 3,
    ): List<Exercise> {
        val primary = MuscleMap.primary(current)
        val secondary = MuscleMap.secondary(current)
        if (primary.isEmpty()) return emptyList()
        val pattern = movement(current.name)
        return all.asSequence()
            .filter { it.id != current.id && profile.allows(it) && !it.isTimed }
            .filter { !avoid(it) && !isDrill(it) }
            .map { e ->
                val p = MuscleMap.primary(e)
                val overlap = (p intersect primary).size
                var score = overlap * 4 + (MuscleMap.secondary(e) intersect secondary).size
                if (e.category == current.category) score += 2
                if (pattern != null && movement(e.name) == pattern) score += 3
                if (e.imageUrl != null) score += 1
                // Different equipment is the point when a machine is busy.
                if (e.equipment.toSet() != current.equipment.toSet()) score += 1
                e to if (overlap == 0) -1 else score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.name.lowercase() }
            .take(count)
            .toList()
    }

    /** Stretches, yoga poses and footwork drills are never a swap for a lift. */
    private fun isDrill(e: Exercise): Boolean {
        val n = e.name.lowercase()
        return listOf("stretch", "pose", "yoga", "dog", "feet", "mobility", "warm", "circle", "roll", "rotation").any { it in n }
    }

    private fun movement(name: String): String? {
        val n = name.lowercase()
        return listOf(
            "press" to "press", "push-up" to "press", "push up" to "press", "dip" to "press",
            "row" to "pull", "pulldown" to "vpull", "pull-up" to "vpull", "pull up" to "vpull", "chin" to "vpull",
            "squat" to "squat", "leg press" to "squat", "lunge" to "lunge", "split" to "lunge",
            "deadlift" to "hinge", "hip thrust" to "hinge", "bridge" to "hinge", "good morning" to "hinge",
            "curl" to "curl", "extension" to "extension", "pushdown" to "extension", "raise" to "raise", "fly" to "fly",
        ).firstOrNull { it.first in n }?.second
    }
}

/** How you're doing against the ghost: positive means ahead. */
data class GhostDelta(val reps: Int, val volumeKg: Double, val secondsAhead: Long?, val matchedSets: Int)

object GhostCalc {
    fun delta(current: List<LoggedSet>, currentStartMs: Long, ghost: List<LoggedSet>, ghostStartMs: Long): GhostDelta {
        val ghostDone = ghost.filter { it.completed && !it.isWarmup }
        val byKey = ghostDone.associateBy { it.exerciseId to it.setIndex }
        val done = current.filter { it.completed && !it.isWarmup }
        var reps = 0
        var vol = 0.0
        var matched = 0
        done.forEach { s ->
            val g = byKey[s.exerciseId to s.setIndex] ?: return@forEach
            matched++
            reps += (s.reps ?: 0) - (g.reps ?: 0)
            vol += (s.weightKg ?: 0.0) * (s.reps ?: 0) - (g.weightKg ?: 0.0) * (g.reps ?: 0)
        }
        // Time: when did the ghost finish as many sets as we have now?
        val ghostTimes = ghostDone.mapNotNull { it.completedAtMs }.sorted()
        val k = done.size
        val ours = done.mapNotNull { it.completedAtMs }.maxOrNull()
        val ahead = if (k in 1..ghostTimes.size && ours != null) ((ghostTimes[k - 1] - ghostStartMs) - (ours - currentStartMs)) / 1000 else null
        return GhostDelta(reps, vol, ahead, matched)
    }
}
