package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.ExerciseCategory
import com.blez.caloriestracker.core.model.Injury
import com.blez.caloriestracker.core.model.MuscleGroup
import kotlin.math.roundToInt

data class SuggestedExercise(val exercise: Exercise, val reason: String)

/** A ready-to-start session built from what's under-trained this week and what's fresh. */
data class WorkoutIdea(
    val title: String,
    val focus: List<MuscleGroup>,
    val exercises: List<SuggestedExercise>,
    /** Muscles left out because they're still recovering. */
    val skipped: List<MuscleGroup>,
    /** Exercises left out because of an injury. */
    val avoidedForInjury: Int,
    /** The LLM's one-line "why", when it's on. */
    val why: String? = null,
)

/**
 * Rules pick real exercises from the library: the family (push / pull / legs / core) with the biggest
 * weekly gap, minus anything recovering or injured, using the user's equipment and favouring lifts they know.
 */
object WorkoutSuggester {
    private enum class Family(val title: String, val groups: List<MuscleGroup>) {
        PUSH("Push day", listOf(MuscleGroup.CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.TRICEPS)),
        PULL("Pull day", listOf(MuscleGroup.LATS, MuscleGroup.TRAPS, MuscleGroup.REAR_DELTS, MuscleGroup.BICEPS)),
        LEGS("Leg day", listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES)),
        CORE("Core & lower back", listOf(MuscleGroup.ABS, MuscleGroup.OBLIQUES, MuscleGroup.LOWER_BACK)),
    }

    fun suggest(
        all: List<Exercise>,
        load: MuscleLoad,
        injuries: List<Injury>,
        profile: EquipmentProfile,
        familiar: Set<String>,
        count: Int = 5,
    ): WorkoutIdea? {
        val open = injuries.filter { it.isOpen }
        fun deficit(g: MuscleGroup) = (MuscleLoadCalc.FULL_WEEK - load.of(g)).coerceAtLeast(0.0)
        val family = Family.entries
            .map { f -> f to f.groups.filter { it !in load.recovering }.sumOf(::deficit) * (if (f == Family.CORE) 0.6 else 1.0) }
            .filter { it.second > 0.5 }
            .maxByOrNull { it.second }?.first ?: return null
        val focus = family.groups.filter { it !in load.recovering }.sortedByDescending(::deficit)
        if (focus.isEmpty()) return null

        var avoided = 0
        val pool = all.filter { e ->
            if (!profile.allows(e) || isDrill(e) || e.category == ExerciseCategory.CARDIO || e.category == ExerciseCategory.MOBILITY) return@filter false
            if (family != Family.CORE && e.isTimed) return@filter false
            if (InjuryRules.affecting(e, open).isNotEmpty()) { avoided++; return@filter false }
            // Don't hammer a recovering muscle as a main mover.
            MuscleMap.primary(e).none { it in load.recovering }
        }
        val picked = mutableListOf<SuggestedExercise>()
        val usedNames = mutableSetOf<String>()
        // One or two per focus muscle, biggest gap first, until we have [count].
        val perGroup = if (focus.size >= count) 1 else 2
        for (round in 0 until perGroup) for (g in focus) {
            if (picked.size >= count) break
            val best = pool.asSequence()
                .filter { g in MuscleMap.primary(it) && it.name.lowercase() !in usedNames && picked.none { p -> p.exercise.id == it.id } }
                .map { e ->
                    var score = 0.0
                    if (e.id in familiar) score += 5
                    if (round == 0 && e.category == ExerciseCategory.COMPOUND) score += 3
                    if (round == 1 && e.category == ExerciseCategory.ISOLATION) score += 2
                    if (e.imageUrl != null) score += 1
                    score += (MuscleMap.primary(e) intersect focus.toSet()).size * 0.5
                    e to score
                }
                .maxByOrNull { it.second }?.first ?: continue
            usedNames += best.name.lowercase()
            val sets = load.of(g).roundToInt()
            picked += SuggestedExercise(best, "${g.label}: $sets of ~${MuscleLoadCalc.FULL_WEEK.toInt()} sets this week" + if (best.id in familiar) " · you know this one" else "")
        }
        if (picked.isEmpty()) return null
        // Compounds first, the way you'd actually train.
        val ordered = picked.sortedBy { if (it.exercise.category == ExerciseCategory.COMPOUND) 0 else 1 }
        return WorkoutIdea(family.title, focus, ordered, family.groups.filter { it in load.recovering }, avoided)
    }

    private fun isDrill(e: Exercise): Boolean {
        val n = e.name.lowercase()
        return listOf("stretch", "pose", "yoga", "mobility", "warm", "circle", "roll").any { it in n }
    }
}
