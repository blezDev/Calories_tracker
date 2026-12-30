package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

/** MET bucket used for calorie estimates. */
enum class ExerciseCategory(val met: Double, val label: String) {
    COMPOUND(6.0, "Compound"),
    ISOLATION(3.5, "Isolation"),
    BODYWEIGHT(4.5, "Bodyweight"),
    CARDIO(8.0, "Cardio"),
    MOBILITY(2.5, "Mobility"),
}

enum class ExerciseSource { EXERCISEDB, BUILTIN, CUSTOM }

data class Exercise(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val imageUrlHd: String?,
    val videoUrl: String?,
    val bodyParts: List<String>,
    val equipment: List<String>,
    val type: String?,
    val targetMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val overview: String?,
    val instructions: List<String>,
    val tips: List<String>,
    val related: List<String>,
    val category: ExerciseCategory,
    val source: ExerciseSource,
    /** Attribution for photos found by search (e.g. "Jane Doe on Unsplash"), with a link to show beside it. */
    val imageCredit: String? = null,
    val imageCreditUrl: String? = null,
) {
    val isWeighted: Boolean get() = equipment.any { it != "BODY WEIGHT" }
    val isTimed: Boolean get() = category == ExerciseCategory.CARDIO || category == ExerciseCategory.MOBILITY ||
        name.contains("plank", ignoreCase = true) || name.contains("hold", ignoreCase = true)
    /** Rep range the overload coach aims for. */
    val repRange: IntRange get() = when (category) {
        ExerciseCategory.COMPOUND -> 6..10
        ExerciseCategory.ISOLATION -> 10..15
        else -> 8..15
    }
    /** Weight jump when the coach adds load. */
    val increment: Double get() = if (category == ExerciseCategory.COMPOUND) 2.5 else 1.0
}

data class LoggedSet(
    val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String,
    val exerciseName: String,
    /** Position of the exercise within the session (0-based). */
    val exerciseOrder: Int,
    val setIndex: Int,
    val reps: Int?,
    val weightKg: Double?,
    val durationSec: Int?,
    val rpe: Double? = null,
    val rir: Int? = null,
    val isWarmup: Boolean = false,
    val completed: Boolean = false,
    val completedAtMs: Long? = null,
    /** Exercises sharing a group run as a superset / tri-set / circuit. */
    val supersetGroup: Int? = null,
)

data class WorkoutSession(
    val id: Long = 0,
    val name: String,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val notes: String? = null,
    val kcal: Int? = null,
    val volumeKg: Double? = null,
    val restSeconds: Int = 90,
    /** Epoch ms when the current rest ends; null when not resting. */
    val restEndsAtMs: Long? = null,
) {
    val isActive: Boolean get() = endedAtMs == null
}

enum class PrType(val label: String) {
    WEIGHT("Heaviest"),
    E1RM("Best est. 1RM"),
    REPS_AT_WEIGHT("Most reps"),
    VOLUME("Best set volume"),
}

data class PersonalRecord(
    val id: Long = 0,
    val exerciseId: String,
    val exerciseName: String,
    val type: PrType,
    val value: Double,
    val weightKg: Double?,
    val reps: Int?,
    val sessionId: Long,
    val achievedAtMs: Long,
)

/** What the overload coach recommends for the next session of an exercise. */
data class OverloadTarget(
    val weightKg: Double?,
    val reps: IntRange,
    val sets: Int,
    val reason: String,
)

@Serializable
enum class EquipmentProfile(val label: String, val allowed: Set<String>) {
    COMMERCIAL_GYM("Commercial gym", emptySet()), // empty = everything
    HOME_DUMBBELLS("Home (dumbbells + bench)", setOf("BODY WEIGHT", "DUMBBELL", "BAND", "ROPE")),
    BODYWEIGHT("Travel / bodyweight", setOf("BODY WEIGHT")),
    ;

    fun allows(e: Exercise) = allowed.isEmpty() || e.equipment.all { it in allowed }
}

/** A session with its sets, grouped for the logger. */
data class WorkoutWithSets(val session: WorkoutSession, val sets: List<LoggedSet>) {
    /** Exercises in order, each with its sets. */
    val exercises: List<Pair<Int, List<LoggedSet>>>
        get() = sets.groupBy { it.exerciseOrder }.toSortedMap().map { it.key to it.value.sortedBy { s -> s.setIndex } }
}

/** A ready-made routine: days of exercises, cycled in order. */
data class Program(
    val id: String,
    val name: String,
    val summary: String,
    val daysPerWeek: Int,
    val level: TrainingExperience,
    val equipment: EquipmentProfile,
    val days: List<ProgramDay>,
)

data class ProgramDay(val name: String, val exerciseIds: List<String>)

/** Quick cardio entry types with typical MET values (Compendium of Physical Activities, rounded). */
enum class CardioType(val label: String, val met: Double, val hasDistance: Boolean) {
    WALK("Walk", 3.5, true),
    BRISK_WALK("Brisk walk", 4.8, true),
    RUN("Run", 9.0, true),
    CYCLE("Cycling", 7.0, true),
    SKIPPING("Skipping", 11.0, false),
    SWIM("Swimming", 7.0, true),
    STAIRS("Stair climbing", 8.0, false),
    BADMINTON("Badminton", 5.5, false),
    CRICKET("Cricket", 5.0, false),
    FOOTBALL("Football", 7.0, false),
    YOGA("Yoga", 2.5, false),
    DANCE("Dance", 6.0, false),
    HIIT("HIIT", 8.0, false),
}

/** A photo found by search for something that has no media of its own. */
data class ImageHit(val url: String, val source: String, val credit: String?, val creditUrl: String?)
