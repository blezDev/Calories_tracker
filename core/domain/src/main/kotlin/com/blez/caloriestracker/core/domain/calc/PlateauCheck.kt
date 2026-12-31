package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DayLog
import com.blez.caloriestracker.core.model.GoalType
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.Readiness
import com.blez.caloriestracker.core.model.WeighIn
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Spots a stalled weight trend (or stalled lifts) and ranks the likely causes from your own logs.
 * Rules only: the on-device model may word the result, but every cause and number comes from here.
 */
object PlateauCheck {
    enum class Kind { WEIGHT, LIFT }

    enum class Action(val label: String) {
        LOWER_TARGET("Lower my target by 150 kcal"),
        RAISE_TARGET("Raise my target by 150 kcal"),
        DELOAD("Take a deload week"),
        LOG_FULLY("Got it, I'll log every meal"),
    }

    data class Cause(val text: String, val evidence: Double, val action: Action? = null)

    data class Result(val kind: Kind, val headline: String, val causes: List<Cause>, val action: Action?) {
        /** The plain explanation, used without Smart or when the model's wording doesn't pass. */
        fun template(): String = buildString {
            causes.firstOrNull()?.let { append("Most likely: ${it.text}.") }
            causes.getOrNull(1)?.let { append(" Also possible: ${it.text}.") }
        }

        fun facts(): String = (listOf(headline) + causes.take(3).map { "- ${it.text} (evidence ${"%.1f".format(java.util.Locale.ENGLISH, it.evidence)})" } +
            listOfNotNull(action?.let { "Suggested fix: ${it.label}." })).joinToString("\n")
    }

    data class Input(
        val goal: GoalType,
        val weighIns: List<WeighIn>,
        /** At least the last 28 days. */
        val days: List<DayLog>,
        val targetKcal: Int,
        val proteinTargetG: Int,
        /** Measured maintenance from adaptive TDEE, when known. */
        val measuredTdee: Int?,
        /** End dates of finished workouts, last 42 days. */
        val workoutDates: List<LocalDate>,
        /** Completed working sets, last 42 days. */
        val sets: List<LoggedSet>,
        val deloadUntilEpochDay: Long?,
        val readiness: List<Readiness>,
        val today: LocalDate,
    )

    fun check(i: Input): Result? = weight(i) ?: lifts(i)

    private fun goodDay(d: DayLog) = d.meals >= 2 && d.kcal >= 800

    fun weight(i: Input): Result? {
        if (i.goal == GoalType.MAINTAIN) return null
        val from = i.today.minusDays(21)
        val recent = i.weighIns.filter { !it.date.isBefore(from) }.sortedBy { it.date }
        if (recent.size < 4 || java.time.temporal.ChronoUnit.DAYS.between(recent.first().date, recent.last().date) < 14) return null
        val trend = AdaptiveTdee.trend(i.weighIns, i.today)
        val now = trend.lastOrNull()?.trendKg ?: return null
        val then = trend.lastOrNull { !it.date.isAfter(i.today.minusDays(14)) }?.trendKg ?: return null
        val moved = if (i.goal == GoalType.LOSE) then - now else now - then
        if (moved >= 0.2) return null

        val headline = "Your trend weight has barely moved in 2 weeks (${fmt(then)} → ${fmt(now)} kg)."
        val last14 = i.days.filter { it.date.isAfter(i.today.minusDays(15)) && it.date.isBefore(i.today) }
        val logged = last14.filter(::goodDay)
        if (logged.size < 9) {
            return Result(Kind.WEIGHT, headline, listOf(Cause("only ${logged.size} of the last 14 days were fully logged, so the cause is hard to tell", 2.0, Action.LOG_FULLY)), Action.LOG_FULLY)
        }
        val causes = mutableListOf<Cause>()
        val avg = logged.map { it.kcal }.average()
        // Weekends: Fri–Sun against Mon–Thu.
        val weekend = logged.filter { it.date.dayOfWeek in setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }.map { it.kcal }
        val weekday = logged.filter { it.date.dayOfWeek !in setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }.map { it.kcal }
        if (weekend.size >= 2 && weekday.size >= 3) {
            val diff = weekend.average() - weekday.average()
            if (i.goal == GoalType.LOSE && diff >= 300) causes += Cause("weekends run about ${diff.roundToInt()} kcal a day above weekdays", diff / 300)
        }
        if (i.measuredTdee != null) {
            if (i.goal == GoalType.LOSE && avg >= i.measuredTdee - 150) {
                causes += Cause("you're eating about ${avg.roundToInt()} kcal a day, close to your measured maintenance of ${i.measuredTdee}", 1.6, Action.LOWER_TARGET)
            }
            if (i.goal == GoalType.GAIN && avg <= i.measuredTdee + 150) {
                causes += Cause("you're eating about ${avg.roundToInt()} kcal a day, close to your measured maintenance of ${i.measuredTdee}", 1.6, Action.RAISE_TARGET)
            }
        }
        val over = avg - i.targetKcal
        if (i.goal == GoalType.LOSE && over >= 150) causes += Cause("you're averaging ${over.roundToInt()} kcal a day above your target", 1.3)
        if (i.goal == GoalType.GAIN && over <= -150) causes += Cause("you're averaging ${(-over).roundToInt()} kcal a day below your target", 1.3)
        // Water: a jumpy scale, or a jump in training (new block, sore muscles hold water).
        val byDay = trend.associateBy { it.date }
        val residuals = recent.mapNotNull { w -> byDay[w.date]?.let { w.weightKg - it.trendKg } }
        if (residuals.size >= 4) {
            val sd = sqrt(residuals.map { it * it }.average())
            if (sd >= 0.7) causes += Cause("your daily weigh-ins swing by about ${fmt(sd)} kg, which is mostly water and can hide fat loss", 0.8)
        }
        val lastWeek = i.workoutDates.count { it.isAfter(i.today.minusDays(8)) }
        val before = i.workoutDates.count { it.isAfter(i.today.minusDays(29)) && !it.isAfter(i.today.minusDays(8)) } / 3.0
        if (lastWeek >= before * 1.5 && lastWeek - before >= 2) causes += Cause("you trained much more this week, and new training holds water for a while", 0.9)
        val older14 = i.workoutDates.count { it.isAfter(i.today.minusDays(29)) && !it.isAfter(i.today.minusDays(15)) }
        val recent14 = i.workoutDates.count { it.isAfter(i.today.minusDays(15)) }
        if (older14 >= 3 && recent14 < older14 * 0.6) causes += Cause("you did $recent14 workouts in the last 2 weeks against $older14 before", 0.7)
        val protein = logged.map { it.proteinG }.average()
        if (i.proteinTargetG > 0 && protein < i.proteinTargetG * 0.8) {
            causes += Cause("protein is averaging ${protein.roundToInt()} g against your ${i.proteinTargetG} g target", if (i.goal == GoalType.GAIN) 0.9 else 0.5)
        }
        if (causes.isEmpty()) {
            val fix = if (i.goal == GoalType.LOSE) Action.LOWER_TARGET else Action.RAISE_TARGET
            causes += Cause("your logs look on target, so your real maintenance is probably lower than the formula says".let { if (i.goal == GoalType.GAIN) "your logs look on target, so your real maintenance is probably higher than the formula says" else it }, 1.0, fix)
        }
        val sorted = causes.sortedByDescending { it.evidence }
        return Result(Kind.WEIGHT, headline, sorted, sorted.firstNotNullOfOrNull { it.action })
    }

    fun lifts(i: Input): Result? {
        val zone = ZoneId.systemDefault()
        fun day(s: LoggedSet): LocalDate? = s.completedAtMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val split = i.today.minusDays(21)
        val stalled = i.sets.filter { (it.weightKg ?: 0.0) > 0 && (it.reps ?: 0) > 0 }.groupBy { it.exerciseId }.mapNotNull { (_, sets) ->
            val days = sets.mapNotNull(::day)
            if (days.distinct().size < 4) return@mapNotNull null
            val e1 = { s: LoggedSet -> s.weightKg!! * (1 + s.reps!! / 30.0) }
            val recentBest = sets.filter { day(it)?.isAfter(split) == true }.maxOfOrNull(e1) ?: return@mapNotNull null
            val olderBest = sets.filter { day(it)?.isAfter(split) == false }.maxOfOrNull(e1) ?: return@mapNotNull null
            if (recentBest <= olderBest + 0.01) sets.first().exerciseName else null
        }
        if (stalled.isEmpty()) return null
        val headline = "No progress in 3 weeks on ${stalled.take(3).joinToString(", ")}."
        val causes = mutableListOf<Cause>()
        val lastDeload = i.deloadUntilEpochDay
        if (lastDeload == null || lastDeload < i.today.toEpochDay() - 42) causes += Cause("no deload in the last 6 weeks, so fatigue may be masking your strength", 1.2, Action.DELOAD)
        val rpe = i.sets.filter { s -> day(s)?.isAfter(split) == true }.mapNotNull { it.rpe }
        if (rpe.size >= 6 && rpe.average() >= 9.0) causes += Cause("most recent sets were close to failure (average effort ${"%.1f".format(java.util.Locale.ENGLISH, rpe.average())} out of 10)", 1.0, Action.DELOAD)
        val sleep = i.readiness.filter { it.epochDay > i.today.toEpochDay() - 14 }.map { it.sleep }
        if (sleep.size >= 3 && sleep.average() <= 2.5) causes += Cause("your readiness check-ins show poor sleep lately", 0.8)
        val logged = i.days.filter { it.date.isAfter(i.today.minusDays(15)) && goodDay(it) }
        if (logged.size >= 5 && i.proteinTargetG > 0) {
            val protein = logged.map { it.proteinG }.average()
            if (protein < i.proteinTargetG * 0.8) causes += Cause("protein is averaging ${protein.roundToInt()} g against your ${i.proteinTargetG} g target", 0.7)
        }
        if (i.goal == GoalType.LOSE) causes += Cause("you're in a calorie deficit, where holding strength is a win", 0.4)
        if (causes.isEmpty()) return null
        val sorted = causes.sortedByDescending { it.evidence }
        return Result(Kind.LIFT, headline, sorted, sorted.firstNotNullOfOrNull { it.action })
    }

    private fun fmt(v: Double) = "%.1f".format(java.util.Locale.ENGLISH, abs(v))
}
