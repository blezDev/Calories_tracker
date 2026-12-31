package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.PersonalRecord
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.roundToInt

/** One month in numbers, for the swipeable recap story. */
data class MonthlyRecap(
    val month: YearMonth,
    /** Days in the month counted so far (all of them for a past month). */
    val daysCounted: Int,
    val activeDays: Int,
    val workouts: Int,
    val sets: Int,
    val volumeKg: Double,
    val minutes: Int,
    val favouriteLift: String?,
    val prs: List<PersonalRecord>,
    val bestStreak: Int,
    val mealsLogged: Int,
    val avgKcal: Int?,
    val avgProteinG: Int?,
    val proteinDays: Int,
    val topFood: String?,
    val waterDays: Int,
    val weightChangeKg: Double?,
    val xp: Int,
) {
    val empty get() = activeDays == 0 && workouts == 0 && mealsLogged == 0
    /** One headline for the cover. */
    val headline: String get() = when {
        empty -> "A quiet month. Next one's yours."
        workouts >= 12 -> "Machine mode: $workouts workouts."
        prs.size >= 5 -> "${prs.size} personal records. Strong month."
        activeDays >= daysCounted * 0.8 -> "Showed up $activeDays of $daysCounted days."
        workouts > 0 -> if (workouts == 1) "1 workout down. More to come." else "$workouts workouts and counting."
        else -> if (activeDays == 1) "1 active day." else "$activeDays active days."
    }
}

class BuildMonthlyRecap @Inject constructor(
    private val game: ObserveGame,
    private val workouts: WorkoutRepository,
    private val meals: MealRepository,
    private val weights: WeightRepository,
    private val targets: ObserveDailyTargets,
) {
    /** Last month during the first 3 days, else this month so far. */
    fun defaultMonth(today: LocalDate = LocalDate.now()): YearMonth =
        if (today.dayOfMonth <= 3) YearMonth.from(today).minusMonths(1) else YearMonth.from(today)

    suspend operator fun invoke(month: YearMonth, today: LocalDate = LocalDate.now()): MonthlyRecap {
        val zone = ZoneId.systemDefault()
        val from = month.atDay(1)
        val to = minOf(month.atEndOfMonth(), today)
        val inMonth = { d: LocalDate -> !d.isBefore(from) && !d.isAfter(to) }
        val g = game().first()
        val t = targets().first()
        val days = g.days.filterKeys(inMonth).values.sortedBy { it.date }

        // Longest run of active days inside the month.
        var run = 0; var best = 0; var prev: LocalDate? = null
        days.forEach { f ->
            if (f.active(t)) { run = if (prev != null && f.date == prev!!.plusDays(1)) run + 1 else 1; best = maxOf(best, run); prev = f.date }
        }

        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val sessions = workouts.history.first().filter { it.endedAtMs != null && it.startedAtMs in fromMs until toMs }
        val ids = sessions.map { it.id }.toSet()
        val sets = workouts.completedSetsBetween(fromMs, toMs).first().filter { !it.isWarmup && it.sessionId in ids }
        val prs = workouts.records.first().filter { it.achievedAtMs in fromMs until toMs && it.sessionId in ids }
            .groupBy { it.exerciseId to it.type }.map { (_, l) -> l.maxBy { it.achievedAtMs } }
            .sortedByDescending { it.achievedAtMs }
        val logged = days.filter { it.meals > 0 }
        val weigh = weights.weighIns.first().filter { inMonth(it.date) }.sortedBy { it.date }

        return MonthlyRecap(
            month = month,
            daysCounted = java.time.temporal.ChronoUnit.DAYS.between(from, to).toInt() + 1,
            activeDays = days.count { it.active(t) },
            workouts = sessions.size,
            sets = sets.size,
            volumeKg = sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) },
            minutes = sessions.sumOf { ((it.endedAtMs!! - it.startedAtMs) / 60_000).toInt() },
            favouriteLift = sets.groupBy { it.exerciseName }.maxByOrNull { it.value.size }?.key,
            prs = prs,
            bestStreak = best,
            mealsLogged = logged.sumOf { it.meals },
            avgKcal = logged.takeIf { it.isNotEmpty() }?.map { it.kcal }?.average()?.roundToInt(),
            avgProteinG = logged.takeIf { it.isNotEmpty() }?.map { it.proteinG }?.average()?.roundToInt(),
            proteinDays = days.count { it.proteinHit(t) },
            topFood = runCatching { meals.topFoods(from, to, 1).firstOrNull()?.first }.getOrNull(),
            waterDays = days.count { it.waterHit(t) },
            weightChangeKg = if (weigh.size >= 2) weigh.last().weightKg - weigh.first().weightKg else null,
            xp = days.sumOf { com.blez.caloriestracker.core.domain.calc.Gamification.dayXp(it, t) },
        )
    }

    /** Months with any activity, newest first (for the month switcher). */
    suspend fun months(today: LocalDate = LocalDate.now()): List<YearMonth> {
        val first = game().first().days.keys.minOrNull() ?: return listOf(YearMonth.from(today))
        val out = ArrayList<YearMonth>()
        var m = YearMonth.from(today)
        while (!m.isBefore(YearMonth.from(first))) { out += m; m = m.minusMonths(1) }
        return out
    }

    companion object {
        fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    }
}
