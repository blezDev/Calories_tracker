package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.Readiness
import com.blez.caloriestracker.core.model.ReadinessLevel
import kotlin.math.roundToInt

/** Turns the 3-tap check-in into a suggestion. Always a suggestion: the user can train as planned. */
object ReadinessCalc {
    fun level(r: Readiness): ReadinessLevel {
        val avg = (r.sleep + r.soreness + r.energy) / 3.0
        val lows = listOf(r.sleep, r.soreness, r.energy).count { it <= 1 }
        return when {
            avg < 2.3 || lows >= 2 -> ReadinessLevel.RED
            avg < 3.4 || lows == 1 -> ReadinessLevel.AMBER
            else -> ReadinessLevel.GREEN
        }
    }

    /** Why, in plain words: the weakest of the three. */
    fun reason(r: Readiness): String {
        val parts = buildList {
            if (r.sleep <= 2) add("short or poor sleep")
            if (r.soreness <= 2) add("still sore")
            if (r.energy <= 2) add("low energy")
        }
        return when (level(r)) {
            ReadinessLevel.GREEN -> "You feel recovered. Planned targets today."
            ReadinessLevel.AMBER -> "${parts.ifEmpty { listOf("a so-so day") }.joinToString().replaceFirstChar { it.uppercase() }}. Suggest 90% load and one fewer set."
            ReadinessLevel.RED -> "${parts.joinToString().replaceFirstChar { it.uppercase() }}. A rest day or light mobility will do more good than a hard session."
        }
    }

    /** Lighter targets when the user accepted the suggestion. Red, if they still train, is 80%. */
    fun apply(t: OverloadTarget, r: Readiness?): OverloadTarget {
        if (r == null || !r.adjust) return t
        val f = when (level(r)) { ReadinessLevel.GREEN -> return t; ReadinessLevel.AMBER -> 0.9; ReadinessLevel.RED -> 0.8 }
        val w = t.weightKg?.let { ((it * f) / 2.5).roundToInt() * 2.5 }?.takeIf { it > 0 } ?: t.weightKg
        return t.copy(weightKg = w, sets = (t.sets - 1).coerceAtLeast(2), reason = "Readiness: lighter today. " + t.reason)
    }

    /** Low readiness several days running (feeds the deload suggestion). */
    fun lowStreak(history: List<Readiness>, today: Long, days: Int = 3): Boolean {
        val recent = history.filter { it.epochDay > today - 7 }.sortedBy { it.epochDay }.takeLast(days)
        return recent.size >= days && recent.all { level(it) != ReadinessLevel.GREEN }
    }
}
