package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.PlateauCheck
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.GoalType
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** A plateau card: what's stalled, why (worded by Buddy or the templates), and a one-tap fix. */
data class PlateauCard(val result: PlateauCheck.Result, val explanation: String, val smart: Boolean)

/**
 * The plateau explainer (M8). Shown at most once a week; the fixes stay inside the existing guardrails
 * (the target change goes through the maintenance override, so the kcal floor still applies).
 */
class PlateauExplainer @Inject constructor(
    private val users: UserRepository,
    private val meals: MealRepository,
    private val weights: WeightRepository,
    private val workouts: WorkoutRepository,
    private val targets: ObserveDailyTargets,
    private val adaptive: ObserveAdaptiveTdee,
    private val assistant: SmartAssistant,
) {
    /** The card to show now, or null (nothing stalled, or dismissed less than a week ago). */
    suspend fun card(today: LocalDate = LocalDate.now()): PlateauCard? {
        val s = users.settings.first()
        s.plateauDismissedEpochDay?.let { if (today.toEpochDay() - it < 7) return null }
        val result = check(today) ?: return null
        val facts = result.facts()
        val worded = if (s.smartEnabled) {
            val reply = assistant.generate(
                prompt = "$facts\n\nExplain this plateau to me in 2 short sentences as my coach: the most likely cause first, then what to do. Use only these facts and numbers. Never just say \"eat less\". Plain text.",
                system = "You are Gym Buddy, a calm, practical coach. You only state facts you were given.",
                timeoutMs = 12_000,
            )
            SmartGuard.lines(reply, facts, maxLines = 2, maxWords = 35)?.joinToString(" ")
        } else null
        return PlateauCard(result, worded ?: result.template(), worded != null)
    }

    /**
     * Debug preview: runs the real check on made-up history (flat weight for 3 weeks, big weekends,
     * patchy logging). Nothing is saved.
     */
    fun sample(today: LocalDate = LocalDate.now()): PlateauCard? {
        val weighIns = (0..20 step 3).map { com.blez.caloriestracker.core.model.WeighIn(today.minusDays(20L - it), 80.0 + (it % 2) * 0.1) }
        val days = (0..27).map { i ->
            val d = today.minusDays(27L - i)
            val weekend = d.dayOfWeek.value >= 6
            com.blez.caloriestracker.core.model.DayLog(d, if (i % 4 == 0) 1 else 3, if (weekend) 2900.0 else 1750.0, 95.0, null)
        }
        val r = PlateauCheck.check(
            PlateauCheck.Input(
                goal = GoalType.LOSE, weighIns = weighIns, days = days, targetKcal = 1800, proteinTargetG = 140,
                measuredTdee = 2050, workoutDates = (0..5).map { today.minusDays(it * 6L) }, sets = emptyList(),
                deloadUntilEpochDay = null, readiness = emptyList(), today = today,
            ),
        ) ?: return null
        return PlateauCard(r, r.template(), false)
    }

    suspend fun check(today: LocalDate = LocalDate.now()): PlateauCheck.Result? {
        val s = users.settings.first()
        val goal = users.goal.first()?.type ?: GoalType.MAINTAIN
        val t = targets().first()
        val zone = ZoneId.systemDefault()
        val since = today.minusDays(42)
        val sinceMs = since.atStartOfDay(zone).toInstant().toEpochMilli()
        return PlateauCheck.check(
            PlateauCheck.Input(
                goal = goal,
                weighIns = weights.weighIns.first(),
                days = meals.dayLogs(today.minusDays(29), today).first(),
                targetKcal = t.kcal,
                proteinTargetG = t.proteinG,
                measuredTdee = adaptive().first()?.tdee,
                workoutDates = workouts.history.first().mapNotNull { w -> w.endedAtMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } }.filter { !it.isBefore(since) },
                sets = workouts.completedSetsBetween(sinceMs, System.currentTimeMillis()).first().filter { !it.isWarmup },
                deloadUntilEpochDay = s.deloadUntilEpochDay,
                readiness = s.readiness,
                today = today,
            ),
        )
    }

    /** Applies the card's fix; a week's quiet follows either way. */
    suspend fun apply(action: PlateauCheck.Action, today: LocalDate = LocalDate.now()) {
        val tdee = targets().first().tdee
        users.updateSettings { s ->
            val base = s.copy(plateauDismissedEpochDay = today.toEpochDay())
            when (action) {
                PlateauCheck.Action.LOWER_TARGET -> base.copy(tdeeOverride = tdee - 150)
                PlateauCheck.Action.RAISE_TARGET -> base.copy(tdeeOverride = tdee + 150)
                PlateauCheck.Action.DELOAD -> base.copy(deloadUntilEpochDay = today.toEpochDay() + 6)
                PlateauCheck.Action.LOG_FULLY -> base
            }
        }
    }

    suspend fun dismiss(today: LocalDate = LocalDate.now()) = users.updateSettings { it.copy(plateauDismissedEpochDay = today.toEpochDay()) }
}
