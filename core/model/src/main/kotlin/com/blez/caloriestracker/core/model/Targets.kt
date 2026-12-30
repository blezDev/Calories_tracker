package com.blez.caloriestracker.core.model

import java.time.LocalDate

enum class Difficulty(val label: String) {
    EASY("Easy"),
    MODERATE("Moderate"),
    HARD("Hard"),
    VERY_HARD("Very hard"),
}

data class DailyTargets(
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val waterMl: Int,
    val tdee: Int,
    /** True when the requested rate was unsafe and got clamped by the guardrails. */
    val clamped: Boolean = false,
)

data class RateOption(
    val weeklyRateKg: Double,
    val difficulty: Difficulty,
    val dailyKcal: Int,
    val goalDate: LocalDate?,
    val recommended: Boolean,
    val hunger: String,
    val energy: String,
    val trackingEffort: String,
)
