package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.Difficulty
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.GoalType
import com.blez.caloriestracker.core.model.RateOption
import com.blez.caloriestracker.core.model.Sex
import com.blez.caloriestracker.core.model.UserProfile
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Daily calorie and macro targets.
 * BMR: Mifflin-St Jeor. 1 kg of body fat ≈ 7,700 kcal, so daily change = rate × 7,700 ÷ 7.
 * Guardrails: never below 1,200 kcal (female) / 1,500 kcal (male); loss capped at ~1% body weight a week;
 * gain capped at 0.5 kg a week.
 */
object TargetCalculator {
    const val KCAL_PER_KG = 7700.0
    const val MAX_GAIN_RATE = 0.5

    fun bmr(p: UserProfile): Double {
        val base = 10 * p.weightKg + 6.25 * p.heightCm - 5 * p.ageYears
        return if (p.sex == Sex.MALE) base + 5 else base - 161
    }

    fun tdee(p: UserProfile): Double = bmr(p) * p.activity.factor

    fun kcalFloor(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200

    fun maxLossRate(weightKg: Double): Double = (weightKg * 0.01).coerceAtLeast(0.25)

    fun dailyDelta(rateKgPerWeek: Double): Double = rateKgPerWeek * KCAL_PER_KG / 7.0

    /** Clamp a requested rate to what the guardrails allow for this goal. */
    fun safeRate(p: UserProfile, goal: Goal): Double = when (goal.type) {
        GoalType.LOSE -> min(abs(goal.weeklyRateKg), maxLossRate(p.weightKg))
        GoalType.GAIN -> min(abs(goal.weeklyRateKg), MAX_GAIN_RATE)
        GoalType.MAINTAIN, GoalType.RECOMP -> 0.0
    }

    /** [tdeeOverride]: measured maintenance from your own logs (adaptive TDEE), replacing the formula. */
    fun targets(p: UserProfile, goal: Goal, proteinFirst: Boolean, extraWaterMl: Int = 0, tdeeOverride: Int? = null): DailyTargets {
        val tdee = tdeeOverride?.toDouble() ?: tdee(p)
        val rate = safeRate(p, goal)
        var clamped = rate + 1e-9 < abs(goal.weeklyRateKg) && goal.type in setOf(GoalType.LOSE, GoalType.GAIN)
        val raw = when (goal.type) {
            GoalType.LOSE -> tdee - dailyDelta(rate)
            GoalType.GAIN -> tdee + dailyDelta(rate)
            GoalType.RECOMP -> tdee - 200
            GoalType.MAINTAIN -> tdee
        }
        val floor = kcalFloor(p.sex)
        val kcal = if (raw < floor) {
            clamped = true; floor.toDouble()
        } else raw

        val proteinPerKg = when {
            proteinFirst -> 2.0
            goal.type == GoalType.LOSE || goal.type == GoalType.RECOMP -> 1.8
            else -> 1.6
        }
        val protein = p.weightKg * proteinPerKg
        val fat = kcal * 0.25 / 9.0
        val carbs = max(0.0, (kcal - protein * 4 - fat * 9) / 4.0)
        return DailyTargets(
            kcal = kcal.roundToInt(),
            proteinG = protein.roundToInt(),
            carbsG = carbs.roundToInt(),
            fatG = fat.roundToInt(),
            waterMl = HydrationCalculator.baseTargetMl(p.weightKg) + extraWaterMl,
            tdee = tdee.roundToInt(),
            clamped = clamped,
        )
    }

    /** Suggested weekly rate: ~0.6% of body weight for loss (0.25 kg steps), 0.25 kg for lean gain. */
    fun recommendedRate(p: UserProfile, type: GoalType): Double = when (type) {
        GoalType.LOSE -> roundToQuarter((p.weightKg * 0.006).coerceIn(0.25, maxLossRate(p.weightKg)))
        GoalType.GAIN -> 0.25
        else -> 0.0
    }

    fun weeksToGoal(currentKg: Double, targetKg: Double, rate: Double): Double? =
        if (rate <= 0.0) null else abs(currentKg - targetKg) / rate

    fun goalDate(today: LocalDate, currentKg: Double, targetKg: Double, rate: Double): LocalDate? =
        weeksToGoal(currentKg, targetKg, rate)?.let { today.plusDays(ceil(it * 7).toLong()) }

    fun rateOptions(p: UserProfile, goal: Goal, today: LocalDate): List<RateOption> {
        val recommended = recommendedRate(p, goal.type)
        val rates = when (goal.type) {
            GoalType.LOSE -> listOf(0.25, 0.5, 0.75, 1.0)
            GoalType.GAIN -> listOf(0.1, 0.25, 0.5)
            else -> emptyList()
        }
        val tdee = tdee(p)
        return rates.map { r ->
            val difficulty = difficultyFor(goal.type, r)
            val kcal = if (goal.type == GoalType.LOSE) tdee - dailyDelta(r) else tdee + dailyDelta(r)
            val feel = feelFor(difficulty, goal.type)
            RateOption(
                weeklyRateKg = r,
                difficulty = difficulty,
                dailyKcal = kcal.roundToInt(),
                goalDate = goalDate(today, p.weightKg, goal.targetWeightKg, r),
                recommended = abs(r - recommended) < 0.01,
                hunger = feel.first,
                energy = feel.second,
                trackingEffort = feel.third,
            )
        }
    }

    fun difficultyFor(type: GoalType, rate: Double): Difficulty = when (type) {
        GoalType.LOSE -> when {
            rate <= 0.25 -> Difficulty.EASY
            rate <= 0.5 -> Difficulty.MODERATE
            rate <= 0.75 -> Difficulty.HARD
            else -> Difficulty.VERY_HARD
        }
        GoalType.GAIN -> when {
            rate <= 0.1 -> Difficulty.EASY
            rate <= 0.25 -> Difficulty.MODERATE
            else -> Difficulty.HARD
        }
        else -> Difficulty.EASY
    }

    private fun feelFor(d: Difficulty, type: GoalType): Triple<String, String, String> =
        if (type == GoalType.GAIN) when (d) {
            Difficulty.EASY -> Triple("normal", "full", "light")
            Difficulty.MODERATE -> Triple("a bit full", "great", "steady")
            else -> Triple("often full", "great", "strict")
        } else when (d) {
            Difficulty.EASY -> Triple("low", "full", "light")
            Difficulty.MODERATE -> Triple("mild", "good", "steady")
            Difficulty.HARD -> Triple("noticeable", "lower", "strict")
            Difficulty.VERY_HARD -> Triple("high", "low", "very strict")
        }

    private fun roundToQuarter(v: Double) = (v * 4).roundToInt() / 4.0
}
