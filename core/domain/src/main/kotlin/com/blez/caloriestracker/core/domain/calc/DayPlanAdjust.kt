package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.FestivalDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Per-day targets on top of the base daily target, keeping the weekly total the same:
 * - Calorie cycling: training days get extra carbs, rest days fewer. Protein never changes.
 * - Festival days: a planned higher-kcal day, paid back evenly over the other days of that Monday–Sunday
 *   week that were still ahead when it was planned.
 */
object DayPlanAdjust {
    /** Share of the daily target moved between rest and training days. */
    const val CYCLE_SHARE = 0.10
    /** Largest planned extra for one day. */
    const val MAX_FESTIVAL_EXTRA = 1500

    fun defaultWeekdays(daysPerWeek: Int): Set<Int> = when (daysPerWeek.coerceIn(1, 7)) {
        1 -> setOf(3)
        2 -> setOf(2, 5)
        3 -> setOf(1, 3, 5)
        4 -> setOf(1, 2, 4, 5)
        5 -> setOf(1, 2, 3, 4, 5)
        6 -> setOf(1, 2, 3, 4, 5, 6)
        else -> (1..7).toSet()
    }

    fun weekdays(s: AppSettings, daysPerWeek: Int): Set<Int> = s.trainingWeekdays?.takeIf { it.isNotEmpty() } ?: defaultWeekdays(daysPerWeek)

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Kcal shift for [date] from cycling: + on training days, − on rest days; 0 when off or every day is the same. */
    fun cycleDelta(base: Int, date: LocalDate, enabled: Boolean, trainingDays: Set<Int>): Int {
        if (!enabled) return 0
        val n = trainingDays.size
        if (n == 0 || n == 7) return 0
        val pool = base * CYCLE_SHARE
        // n days get +pool·(7−n)/7 and 7−n days get −pool·n/7: the week sums to zero.
        return if (date.dayOfWeek.value in trainingDays) (pool * (7 - n) / 7).roundToInt() else -(pool * n / 7).roundToInt()
    }

    /** Kcal shift for [date] from festival days in its week. */
    fun festivalDelta(date: LocalDate, festivals: List<FestivalDay>): Int {
        val day = date.toEpochDay()
        val wk = weekStart(date)
        var delta = 0.0
        for (f in festivals) {
            val fd = LocalDate.ofEpochDay(f.epochDay)
            if (weekStart(fd) != wk) continue
            if (f.epochDay == day) { delta += f.extraKcal; continue }
            val payers = payDays(f)
            if (day in payers) delta -= f.extraKcal.toDouble() / payers.size
        }
        return delta.roundToInt()
    }

    /** Days of the festival's week (not the festival itself) that were still ahead when it was planned. */
    fun payDays(f: FestivalDay): List<Long> {
        val start = weekStart(LocalDate.ofEpochDay(f.epochDay)).toEpochDay()
        return (start until start + 7).filter { it != f.epochDay && it >= f.plannedOnEpochDay }
    }

    /** The festival day's week has room to pay it back: at least 2 other days ahead. */
    fun canPlan(epochDay: Long, todayEpochDay: Long): Boolean =
        epochDay >= todayEpochDay && payDays(FestivalDay(epochDay, "", 0, todayEpochDay)).size >= 2

    fun festivalOn(date: LocalDate, festivals: List<FestivalDay>): FestivalDay? = festivals.firstOrNull { it.epochDay == date.toEpochDay() }

    /**
     * Targets for [date]. Extra or fewer kcal go to carbs (fat for the part carbs can't cover), never protein.
     * Never below [floor] kcal.
     */
    fun adjust(base: DailyTargets, date: LocalDate, s: AppSettings, daysPerWeek: Int, floor: Int): DailyTargets {
        val delta = cycleDelta(base.kcal, date, s.calorieCycling, weekdays(s, daysPerWeek)) + festivalDelta(date, s.festivals)
        if (delta == 0) return base
        val kcal = max(floor, base.kcal + delta)
        val d = kcal - base.kcal
        var carbs = base.carbsG + d / 4.0
        var fat = base.fatG.toDouble()
        if (carbs < 50) { fat = max(20.0, fat - (50 - carbs) * 4 / 9); carbs = 50.0 }
        return base.copy(kcal = kcal, carbsG = carbs.roundToInt(), fatG = fat.roundToInt())
    }
}
