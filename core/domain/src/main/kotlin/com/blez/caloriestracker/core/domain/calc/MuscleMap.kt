package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.Joint
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.MuscleGroup

/** ExerciseDB anatomy names → our muscle groups, and exercises → the joints they load. */
object MuscleMap {
    fun groupOf(name: String): MuscleGroup? {
        val n = name.uppercase()
        return when {
            "PECTORALIS" in n || n == "SERRATUS ANTERIOR" || n == "SERRATUS ANTE" -> MuscleGroup.CHEST
            "ANTERIOR DELTOID" in n -> MuscleGroup.FRONT_DELTS
            "LATERAL DELTOID" in n -> MuscleGroup.SIDE_DELTS
            "POSTERIOR DELTOID" in n || n in setOf("INFRASPINATUS", "TERES MINOR", "SUBSCAPULARIS") -> MuscleGroup.REAR_DELTS
            "BICEPS" in n || n == "BRACHIALIS" -> MuscleGroup.BICEPS
            "TRICEPS" in n -> MuscleGroup.TRICEPS
            n == "BRACHIORADIALIS" || "WRIST" in n -> MuscleGroup.FOREARMS
            n == "RECTUS ABDOMINIS" || n == "TRANSVERSUS ABDOMINIS" || n == "ILIOPSOAS" -> MuscleGroup.ABS
            n == "OBLIQUES" -> MuscleGroup.OBLIQUES
            "TRAPEZIUS" in n || n == "LEVATOR SCAPULAE" -> MuscleGroup.TRAPS
            n == "LATISSIMUS DORSI" || n == "TERES MAJOR" -> MuscleGroup.LATS
            n == "ERECTOR SPINAE" -> MuscleGroup.LOWER_BACK
            "GLUTEUS" in n || n == "DEEP HIP EXTERNAL ROTATORS" || n == "TENSOR FASCIAE LATAE" -> MuscleGroup.GLUTES
            n == "QUADRICEPS" || n == "SARTORIUS" -> MuscleGroup.QUADS
            "ADDUCTOR" in n || n == "GRACILIS" || n == "PECTINEUS" -> MuscleGroup.ADDUCTORS
            n == "HAMSTRINGS" -> MuscleGroup.HAMSTRINGS
            n == "GASTROCNEMIUS" || n == "SOLEUS" || n == "TIBIALIS ANTERIOR" -> MuscleGroup.CALVES
            n == "STERNOCLEIDOMASTOID" || n == "SPLENIUS" -> MuscleGroup.NECK
            else -> null
        }
    }

    fun primary(e: Exercise): Set<MuscleGroup> = e.targetMuscles.mapNotNull(::groupOf).toSet()
    fun secondary(e: Exercise): Set<MuscleGroup> = e.secondaryMuscles.mapNotNull(::groupOf).toSet() - primary(e)

    /** Joints an exercise puts real load through (for the injury log). */
    fun joints(e: Exercise): Set<Joint> {
        val n = e.name.lowercase()
        // Primary movers only: a hip thrust's hamstrings help, but the knee isn't really loaded.
        val muscles = primary(e)
        val j = mutableSetOf<Joint>()
        if (muscles.any { it in setOf(MuscleGroup.CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.REAR_DELTS) } ||
            listOf("press", "dip", "pull-up", "pull up", "chin", "pulldown", "raise", "fly", "push-up", "push up").any { it in n }
        ) j += Joint.SHOULDER
        if (muscles.any { it == MuscleGroup.BICEPS || it == MuscleGroup.TRICEPS } || listOf("curl", "extension", "pushdown", "dip").any { it in n && "leg" !in n }) j += Joint.ELBOW
        if (MuscleGroup.FOREARMS in muscles || "wrist" in n || "push-up" in n || "push up" in n || "plank" in n) j += Joint.WRIST
        if (MuscleGroup.LOWER_BACK in muscles || listOf("deadlift", "good morning", "bent-over", "bent over", "squat", "swing", "row").any { it in n }) j += Joint.LOWER_BACK
        if (muscles.any { it == MuscleGroup.GLUTES || it == MuscleGroup.ADDUCTORS } || listOf("squat", "lunge", "deadlift", "hip", "step").any { it in n }) j += Joint.HIP
        if (muscles.any { it == MuscleGroup.QUADS || it == MuscleGroup.HAMSTRINGS } || listOf("squat", "lunge", "leg press", "leg extension", "leg curl", "jump", "step").any { it in n }) j += Joint.KNEE
        if (MuscleGroup.CALVES in muscles || listOf("jump", "calf", "run", "skip", "hop").any { it in n }) j += Joint.ANKLE
        if (MuscleGroup.NECK in muscles || "neck" in n || "shrug" in n) j += Joint.NECK
        return j
    }
}

/** Weekly training load per muscle, plus what's still recovering. */
data class MuscleLoad(
    /** Working sets this week; secondary muscles count half. */
    val sets: Map<MuscleGroup, Double>,
    /** Trained hard (≥ 3 sets) in the last 48 hours. */
    val recovering: Set<MuscleGroup>,
) {
    val max: Double get() = sets.values.maxOrNull() ?: 0.0
    fun of(g: MuscleGroup) = sets[g] ?: 0.0
}

object MuscleLoadCalc {
    /** Roughly 10–20 hard sets a week per muscle is a full dose; the colour scale tops out here. */
    const val FULL_WEEK = 12.0

    private val CARDIO_LEGS = listOf(MuscleGroup.QUADS, MuscleGroup.CALVES, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)

    fun compute(sets: List<LoggedSet>, exercises: Map<String, Exercise>, nowMs: Long): MuscleLoad {
        val week = HashMap<MuscleGroup, Double>()
        val recent = HashMap<MuscleGroup, Double>()
        val cutoff48 = nowMs - 48 * 3_600_000L
        for (s in sets) {
            if (!s.completed || s.isWarmup) continue
            // Hard sets (0–1 reps left) count a little more.
            val intensity = if (s.rir != null && s.rir!! <= 1) 1.2 else 1.0
            val shares: Map<MuscleGroup, Double> = if (s.exerciseId.startsWith("cardio_")) {
                // Cardio: one "set" for legs per 20 minutes.
                val units = (s.durationSec ?: 0) / 1200.0
                CARDIO_LEGS.associateWith { units * 0.5 }
            } else {
                val e = exercises[s.exerciseId] ?: continue
                MuscleMap.primary(e).associateWith { intensity } + MuscleMap.secondary(e).associateWith { intensity * 0.5 }
            }
            val isRecent = (s.completedAtMs ?: 0) >= cutoff48
            shares.forEach { (g, v) ->
                week[g] = (week[g] ?: 0.0) + v
                if (isRecent) recent[g] = (recent[g] ?: 0.0) + v
            }
        }
        return MuscleLoad(week, recent.filterValues { it >= 3.0 }.keys)
    }
}
