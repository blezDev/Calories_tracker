package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.WeighIn
import java.time.LocalDate
import kotlin.math.roundToInt

data class WeeklyReport(
    val weekStart: LocalDate,
    val grade: String,
    val score: Int,
    val daysLogged: Int,
    val workouts: Int,
    val plannedWorkouts: Int,
    val kcalHitDays: Int,
    val proteinHitDays: Int,
    val waterHitDays: Int,
    val volumeKg: Double,
    val lastVolumeKg: Double,
    val prs: Int,
    val bestDay: LocalDate?,
    val proteinAvg: Int,
    val weightChangeKg: Double?,
    val topFoods: List<Pair<String, Int>>,
    val streak: Int,
    val tips: List<String>,
) {
    val weekEnd: LocalDate get() = weekStart.plusDays(6)
    val volumeChangePct: Int? get() = if (lastVolumeKg > 0) (((volumeKg - lastVolumeKg) / lastVolumeKg) * 100).roundToInt() else null
}

/** The Sunday report card: a grade from consistency, plus the week's numbers and rule-based tips. */
object WeeklyReports {
    fun build(
        weekStart: LocalDate,
        days: Map<LocalDate, DayFacts>,
        t: DailyTargets,
        plannedWorkouts: Int,
        weighIns: List<WeighIn>,
        topFoods: List<Pair<String, Int>>,
        streak: Int,
    ): WeeklyReport {
        val week = (0..6).map { weekStart.plusDays(it.toLong()) }.map { days[it] ?: DayFacts(it) }
        val last = (1..7).map { weekStart.minusDays(it.toLong()) }.mapNotNull { days[it] }
        val logged = week.count { it.meals > 0 }
        val workouts = week.sumOf { it.workouts }
        val kcalHit = week.count { it.kcalHit(t) }
        val proteinHit = week.count { it.proteinHit(t) }
        val waterHit = week.count { it.waterHit(t) }
        val planned = plannedWorkouts.coerceIn(1, 7)
        val parts = listOf(
            logged / 7.0,
            (workouts.toDouble() / planned).coerceAtMost(1.0),
            kcalHit / 7.0,
            proteinHit / 7.0,
            waterHit / 7.0,
        )
        val score = (parts.average() * 100).roundToInt()
        val grade = when {
            score >= 85 -> "A"; score >= 70 -> "B"; score >= 55 -> "C"; score >= 40 -> "D"; else -> "F"
        }
        val inWeek = weighIns.filter { !it.date.isBefore(weekStart.minusDays(3)) && !it.date.isAfter(weekStart.plusDays(6)) }.sortedBy { it.date }
        val weightChange = if (inWeek.size >= 2) inWeek.last().weightKg - inWeek.first().weightKg else null
        val best = week.maxByOrNull { Gamification.dayXp(it, t) }?.takeIf { Gamification.dayXp(it, t) > 0 }?.date
        val logDays = week.filter { it.meals > 0 }
        val proteinAvg = if (logDays.isEmpty()) 0 else logDays.map { it.proteinG }.average().roundToInt()

        val tips = buildList {
            if (workouts < planned) add("You trained $workouts of $planned planned days. Put next week's sessions in your alarms so they happen.")
            if (proteinHit < 4) add("Protein landed on $proteinHit days (average ${proteinAvg} g vs ${t.proteinG} g). Add one high-protein snack like paneer, curd or eggs.")
            if (waterHit < 4) add("Water target hit on $waterHit days. Keep a bottle at your desk and turn on drink reminders.")
            if (logged < 6) add("$logged days logged. Logging even rough meals keeps the streak and the numbers honest.")
            if (kcalHit >= 5) add("Calories were on target $kcalHit days. That consistency is what moves the scale.")
            if (week.sumOf { it.prs } > 0) add("${week.sumOf { it.prs }} new PR${if (week.sumOf { it.prs } > 1) "s" else ""} this week. Keep adding small amounts of weight.")
            if (isEmpty()) add("Solid week across the board. Repeat it.")
        }.take(3)

        return WeeklyReport(
            weekStart = weekStart, grade = grade, score = score, daysLogged = logged, workouts = workouts, plannedWorkouts = planned,
            kcalHitDays = kcalHit, proteinHitDays = proteinHit, waterHitDays = waterHit,
            volumeKg = week.sumOf { it.volumeKg }, lastVolumeKg = last.sumOf { it.volumeKg }, prs = week.sumOf { it.prs },
            bestDay = best, proteinAvg = proteinAvg, weightChangeKg = weightChange, topFoods = topFoods, streak = streak, tips = tips,
        )
    }
}
