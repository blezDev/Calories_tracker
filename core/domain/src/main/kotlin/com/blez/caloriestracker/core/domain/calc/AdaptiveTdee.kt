package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DayLog
import com.blez.caloriestracker.core.model.WeighIn
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class TrendPoint(val date: LocalDate, val scaleKg: Double?, val trendKg: Double)

data class TdeeEstimate(
    /** Estimated real maintenance kcal, or null when there isn't enough data yet. */
    val tdee: Int?,
    val formulaTdee: Int,
    val loggedDays: Int,
    val spanDays: Int,
    /** Trend change per week over the window (negative = losing). */
    val trendKgPerWeek: Double?,
    val avgIntake: Int?,
    /** What's still needed before an estimate, e.g. "4 more logged days". */
    val needs: String?,
    /** Goal date range at the current trend, when moving toward the goal. */
    val goalEarliest: LocalDate? = null,
    val goalLatest: LocalDate? = null,
) {
    val difference: Int? get() = tdee?.let { it - formulaTdee }
    /** Only worth suggesting a change when the gap is meaningful. */
    val worthSuggesting: Boolean get() = (difference?.let { abs(it) >= 100 }) == true
}

/**
 * Weight trend and real-world TDEE from your own logs.
 * Trend: exponentially smoothed weight (10% per day, gaps carried), which hides daily water swings.
 * TDEE: average intake on well-logged days minus the energy of the trend change (7700 kcal per kg).
 */
object AdaptiveTdee {
    private const val ALPHA = 0.1
    private const val KCAL_PER_KG = 7700.0
    const val WINDOW_DAYS = 21
    private const val MIN_LOGGED = 10
    private const val MIN_SPAN = 14

    fun trend(weighIns: List<WeighIn>, until: LocalDate = LocalDate.now()): List<TrendPoint> {
        val sorted = weighIns.sortedBy { it.date }
        if (sorted.isEmpty()) return emptyList()
        val byDay = sorted.associate { it.date to it.weightKg }
        val out = ArrayList<TrendPoint>()
        var t = sorted.first().weightKg
        var d = sorted.first().date
        while (!d.isAfter(until)) {
            val w = byDay[d]
            if (w != null) t += ALPHA * (w - t)
            out += TrendPoint(d, w, t)
            d = d.plusDays(1)
        }
        return out
    }

    fun estimate(
        weighIns: List<WeighIn>,
        meals: List<DayLog>,
        formulaTdee: Int,
        goalKg: Double?,
        today: LocalDate = LocalDate.now(),
    ): TdeeEstimate {
        val from = today.minusDays(WINDOW_DAYS.toLong())
        // A day counts when at least 2 meals and a plausible total were logged (half-logged days skew low).
        val good = meals.filter { !it.date.isBefore(from) && it.date.isBefore(today) && it.meals >= 2 && it.kcal >= 800 }
        val trend = trend(weighIns, today).filter { !it.date.isBefore(from) }
        val inWindow = weighIns.filter { !it.date.isBefore(from) }.sortedBy { it.date }
        val span = if (inWindow.size >= 2) ChronoUnit.DAYS.between(inWindow.first().date, inWindow.last().date).toInt() else 0

        val needs = buildList {
            if (good.size < MIN_LOGGED) add("${MIN_LOGGED - good.size} more fully logged days")
            if (inWindow.size < 3 || span < MIN_SPAN) add("weigh-ins spread over ${MIN_SPAN}+ days (have ${inWindow.size} over $span)")
        }
        val avgIntake = good.takeIf { it.isNotEmpty() }?.map { it.kcal }?.average()
        if (needs.isNotEmpty() || trend.size < 2 || avgIntake == null) {
            return TdeeEstimate(null, formulaTdee, good.size, span, null, avgIntake?.roundToInt(), needs.joinToString(" and "))
        }
        // Least-squares slope of the trend line: steadier than first-vs-last.
        val xs = trend.map { ChronoUnit.DAYS.between(from, it.date).toDouble() }
        val ys = trend.map { it.trendKg }
        val mx = xs.average(); val my = ys.average()
        val slopePerDay = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.indices.sumOf { (xs[it] - mx).pow(2) }.coerceAtLeast(1e-9)
        val tdee = (avgIntake - slopePerDay * KCAL_PER_KG).roundToInt()
            // Guard against wild results from noisy logs: stay within ±35% of the formula.
            .coerceIn((formulaTdee * 0.65).roundToInt(), (formulaTdee * 1.35).roundToInt())

        var early: LocalDate? = null; var late: LocalDate? = null
        val current = trend.last().trendKg
        if (goalKg != null && abs(slopePerDay) > 0.005 && (goalKg - current) * slopePerDay > 0) {
            val days = (goalKg - current) / slopePerDay
            early = today.plusDays((days * 0.8).roundToInt().toLong())
            late = today.plusDays((days * 1.3).roundToInt().toLong())
        }
        return TdeeEstimate(tdee, formulaTdee, good.size, span, slopePerDay * 7, avgIntake.roundToInt(), null, early, late)
    }
}
