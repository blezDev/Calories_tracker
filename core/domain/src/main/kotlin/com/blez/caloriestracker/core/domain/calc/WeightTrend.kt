package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.WeighIn
import java.time.LocalDate

/** 7-day moving average over weigh-ins, so daily water swings don't hide the real trend. */
object WeightTrend {
    fun smoothed(weighIns: List<WeighIn>, windowDays: Long = 7): List<Pair<LocalDate, Double>> {
        val sorted = weighIns.sortedBy { it.date }
        return sorted.map { w ->
            val from = w.date.minusDays(windowDays - 1)
            val window = sorted.filter { it.date in from..w.date }
            w.date to window.map { it.weightKg }.average()
        }
    }
}
