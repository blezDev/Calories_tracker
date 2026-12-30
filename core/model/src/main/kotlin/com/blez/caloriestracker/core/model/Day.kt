package com.blez.caloriestracker.core.model

import java.time.LocalDate

data class DaySummary(
    val date: LocalDate,
    val eaten: Macros,
    val burnedKcal: Int,
    val waterMl: Int,
    val glassesLogged: Int,
    val targets: DailyTargets,
    val meals: List<MealEntry>,
) {
    val kcalLeft: Int get() = targets.kcal - eaten.kcal.toInt() + burnedKcal
    val proteinLeft: Int get() = (targets.proteinG - eaten.proteinG).toInt()
}

data class WeighIn(val date: LocalDate, val weightKg: Double)
