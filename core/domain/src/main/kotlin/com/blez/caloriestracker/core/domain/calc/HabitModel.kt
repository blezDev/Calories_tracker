package com.blez.caloriestracker.core.domain.calc

import java.time.LocalDate
import kotlin.math.exp

/**
 * A tiny logistic-regression model per habit, trained on the phone from your own day-by-day history.
 * Features: day of week, yesterday, same day last week, last-7-day rate, current streak.
 * Small, fast (milliseconds for a year of data) and explainable ("you usually skip Thursdays").
 */
object HabitModel {
    const val MIN_DAYS = 21
    private const val EPOCHS = 250
    private const val LR = 0.15
    private const val L2 = 0.01

    class Model(private val w: DoubleArray) {
        fun predict(x: DoubleArray): Double = sigmoid(x.indices.sumOf { w[it] * x[it] })
    }

    /** [done] says whether the habit happened on a day; days before [start] count as unknown (false). */
    fun features(day: LocalDate, done: (LocalDate) -> Boolean): DoubleArray {
        val x = DoubleArray(12)
        x[day.dayOfWeek.value - 1] = 1.0
        x[7] = if (done(day.minusDays(1))) 1.0 else 0.0
        x[8] = if (done(day.minusDays(7))) 1.0 else 0.0
        x[9] = (1..7).count { done(day.minusDays(it.toLong())) } / 7.0
        var streak = 0
        while (streak < 30 && done(day.minusDays((streak + 1).toLong()))) streak++
        x[10] = streak / 30.0
        x[11] = 1.0 // bias
        return x
    }

    /** Trains on days in (start+7 .. until-1]; null when there isn't enough history. */
    fun train(start: LocalDate, until: LocalDate, done: (LocalDate) -> Boolean): Model? {
        val days = generateSequence(start.plusDays(7)) { it.plusDays(1) }.takeWhile { it.isBefore(until) }.toList()
        if (days.size < MIN_DAYS - 7) return null
        val xs = days.map { features(it, done) }
        val ys = days.map { if (done(it)) 1.0 else 0.0 }
        // All-same history has nothing to learn; the rate itself is the prediction.
        if (ys.all { it == 1.0 } || ys.all { it == 0.0 }) return null
        val w = DoubleArray(12)
        repeat(EPOCHS) {
            val g = DoubleArray(12)
            for (i in xs.indices) {
                val err = sigmoid(xs[i].indices.sumOf { w[it] * xs[i][it] }) - ys[i]
                for (j in 0 until 12) g[j] += err * xs[i][j]
            }
            for (j in 0 until 12) w[j] -= LR * (g[j] / xs.size + L2 * w[j])
        }
        return Model(w)
    }

    /** Probability the habit happens on [day], or the plain rate when the model can't train. */
    fun probability(start: LocalDate, day: LocalDate, done: (LocalDate) -> Boolean): Double? {
        val model = train(start, day, done)
        if (model != null) return model.predict(features(day, done))
        val days = generateSequence(start) { it.plusDays(1) }.takeWhile { it.isBefore(day) }.toList()
        if (days.size < MIN_DAYS) return null
        return days.count(done).toDouble() / days.size
    }

    /** How often the habit happened on this weekday, for the explanation line. */
    fun weekdayRate(start: LocalDate, day: LocalDate, done: (LocalDate) -> Boolean): Double {
        val same = generateSequence(day.minusDays(7)) { it.minusDays(7) }.takeWhile { !it.isBefore(start) }.toList()
        return if (same.isEmpty()) 0.0 else same.count(done).toDouble() / same.size
    }

    private fun sigmoid(z: Double) = 1.0 / (1.0 + exp(-z.coerceIn(-30.0, 30.0)))
}
