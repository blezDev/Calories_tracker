package com.blez.caloriestracker.core.domain.calc

import kotlin.math.roundToInt

object HydrationCalculator {
    /** ~35 ml per kg, rounded to a full 250 ml glass. */
    fun baseTargetMl(weightKg: Double): Int = roundToGlass(weightKg * 35)

    /** +500 ml per hour of training. */
    fun workoutExtraMl(trainingMinutes: Int): Int = roundToGlass(trainingMinutes / 60.0 * 500)

    private fun roundToGlass(ml: Double): Int = ((ml / 250.0).roundToInt() * 250)
}
