package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.ExerciseCategory
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.PrType
import kotlin.math.floor
import kotlin.math.roundToInt

object OneRepMax {
    /** Epley: 1RM = w × (1 + reps/30). Unreliable past ~12 reps, so capped there. */
    fun epley(weightKg: Double, reps: Int): Double =
        if (reps <= 1) weightKg else weightKg * (1 + reps.coerceAtMost(12) / 30.0)

    /** Weight for [reps] given a 1RM (inverse Epley). */
    fun weightFor(oneRm: Double, reps: Int): Double = if (reps <= 1) oneRm else oneRm / (1 + reps / 30.0)
}

object WorkoutCalories {
    private const val SECONDS_PER_REP = 3.0
    private const val REST_MET = 1.5

    /**
     * Σ MET × kg × hours. Working time from reps × 3 s (or the set's duration); rest = remaining session time at MET 1.5.
     * Returns (estimate, ±range) because this is an estimate, not a measurement.
     */
    fun estimate(sets: List<LoggedSet>, exercises: Map<String, Exercise>, bodyKg: Double, sessionSeconds: Long): Pair<Int, Int> {
        var workSec = 0.0
        var kcal = 0.0
        sets.filter { it.completed }.forEach { s ->
            val met = (exercises[s.exerciseId]?.category ?: ExerciseCategory.ISOLATION).met
            val sec = s.durationSec?.toDouble() ?: ((s.reps ?: 0) * SECONDS_PER_REP)
            workSec += sec
            kcal += met * bodyKg * sec / 3600.0
        }
        val restSec = (sessionSeconds - workSec).coerceAtLeast(0.0)
        kcal += REST_MET * bodyKg * restSec / 3600.0
        val est = kcal.roundToInt()
        return est to (est * 0.2).roundToInt()
    }
}

object Volume {
    fun of(sets: List<LoggedSet>): Double =
        sets.filter { it.completed && !it.isWarmup }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
}

/**
 * Progressive overload rules (plan §2):
 * - all working sets at the top of the range in the last 2 sessions (or RIR ≥ 3 at the top) → add the increment;
 * - missed the bottom of the range 3 sessions running → drop 10%; missed twice → hold.
 */
object OverloadCoach {
    fun next(exercise: Exercise, history: List<List<LoggedSet>>, defaultSets: Int = 3): OverloadTarget {
        val range = exercise.repRange
        val sessions = history.map { s -> s.filter { it.completed && !it.isWarmup } }.filter { it.isNotEmpty() }
        if (sessions.isEmpty()) return OverloadTarget(null, range, defaultSets, "First time — pick a weight you can lift ${range.last} times with good form.")
        val last = sessions.first()
        val lastWeight = last.mapNotNull { it.weightKg }.maxOrNull()
        val sets = last.size.coerceIn(2, 5)
        if (lastWeight == null || !exercise.isWeighted) {
            val best = last.mapNotNull { it.reps }.maxOrNull() ?: range.first
            return OverloadTarget(null, (best + 1)..(best + 2), sets, "Bodyweight: beat last time by a rep or two.")
        }
        fun topped(s: List<LoggedSet>, w: Double) = s.filter { it.weightKg == w }.let { ws ->
            ws.isNotEmpty() && ws.all { (it.reps ?: 0) >= range.last }
        }
        fun easyTop(s: List<LoggedSet>) = s.any { (it.reps ?: 0) >= range.last && (it.rir ?: 0) >= 3 }
        fun missed(s: List<LoggedSet>) = s.any { (it.reps ?: 0) < range.first }

        val inc = exercise.increment
        return when {
            easyTop(last) -> OverloadTarget(roundPlate(lastWeight + inc), range, sets, "Last time felt easy at the top of the range — add $inc kg.")
            sessions.size >= 2 && topped(last, lastWeight) && topped(sessions[1], lastWeight) ->
                OverloadTarget(roundPlate(lastWeight + inc), range, sets, "Hit ${range.last} reps twice in a row — add $inc kg.")
            sessions.size >= 3 && sessions.take(3).all(::missed) ->
                OverloadTarget(roundPlate(lastWeight * 0.9), range, sets, "Missed three times — drop 10% and rebuild.")
            missed(last) -> OverloadTarget(lastWeight, range, sets, "Missed reps last time — hold the weight.")
            else -> OverloadTarget(lastWeight, range, sets, "Same weight — aim for more reps than last time.")
        }
    }

    private fun roundPlate(kg: Double) = (kg / 1.25).roundToInt() * 1.25
}

object PrDetector {
    /**
     * Records [set] sets compared with [previous] records for the same exercise.
     * Each returned record should be stored; use [isCelebration] to decide whether to show a PR stamp
     * (the first time a record type exists it's only a baseline).
     */
    fun detect(set: LoggedSet, previous: List<PersonalRecord>, nowMs: Long): List<PersonalRecord> {
        val w = set.weightKg ?: return emptyList()
        val reps = set.reps ?: return emptyList()
        if (!set.completed || set.isWarmup || reps <= 0 || w <= 0) return emptyList()
        fun pr(t: PrType, v: Double) = PersonalRecord(0, set.exerciseId, set.exerciseName, t, v, w, reps, set.sessionId, nowMs)
        fun beats(t: PrType, v: Double, sameWeight: Boolean = false): Boolean {
            val best = previous.filter { it.type == t && (!sameWeight || it.weightKg == w) }.maxOfOrNull { it.value }
            return best == null || v > best + 1e-6
        }
        val e1rm = OneRepMax.epley(w, reps)
        val vol = w * reps
        return buildList {
            if (beats(PrType.WEIGHT, w)) add(pr(PrType.WEIGHT, w))
            if (beats(PrType.E1RM, e1rm)) add(pr(PrType.E1RM, e1rm))
            if (beats(PrType.VOLUME, vol)) add(pr(PrType.VOLUME, vol))
            if (beats(PrType.REPS_AT_WEIGHT, reps.toDouble(), sameWeight = true)) add(pr(PrType.REPS_AT_WEIGHT, reps.toDouble()))
        }
    }

    fun isCelebration(new: PersonalRecord, previous: List<PersonalRecord>): Boolean =
        previous.any { it.type == new.type && (new.type != PrType.REPS_AT_WEIGHT || it.weightKg == new.weightKg) }
}

object PlateCalculator {
    val standardPlates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** Plates per side for [targetKg] on a [barKg] bar. Returns plates and the weight actually loaded. */
    fun perSide(targetKg: Double, barKg: Double = 20.0, plates: List<Double> = standardPlates): Pair<List<Double>, Double> {
        var remaining = (targetKg - barKg) / 2
        if (remaining <= 0) return emptyList<Double>() to barKg
        val out = mutableListOf<Double>()
        for (p in plates.sortedDescending()) {
            val n = floor((remaining + 1e-9) / p).toInt()
            repeat(n) { out += p }
            remaining -= n * p
        }
        return out to barKg + out.sum() * 2
    }
}

object WarmupCalculator {
    data class WarmupSet(val weightKg: Double, val reps: Int)

    /** Bar × 10, then 40% × 5, 60% × 3, 80% × 1 of the working weight (skips steps below the bar). */
    fun sets(workingKg: Double, barKg: Double = 20.0): List<WarmupSet> {
        if (workingKg <= barKg) return listOf(WarmupSet(barKg, 10))
        val steps = listOf(0.4 to 5, 0.6 to 3, 0.8 to 1)
        return listOf(WarmupSet(barKg, 10)) + steps.map { (pct, reps) ->
            WarmupSet(((workingKg * pct) / 2.5).roundToInt() * 2.5, reps)
        }.filter { it.weightKg > barKg }.distinctBy { it.weightKg }
    }
}
