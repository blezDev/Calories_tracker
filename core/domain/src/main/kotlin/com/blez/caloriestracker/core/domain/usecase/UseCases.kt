package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.FoodSearch
import com.blez.caloriestracker.core.domain.calc.TargetCalculator
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.DaySummary
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.GoalType
import com.blez.caloriestracker.core.model.Macros
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Today's targets from profile + goal + settings. */
class ObserveDailyTargets @Inject constructor(private val users: UserRepository) {
    operator fun invoke(): Flow<DailyTargets> = combine(
        users.profile.filterNotNull(),
        users.goal,
        users.settings,
    ) { profile, goal, settings ->
        TargetCalculator.targets(profile, goal ?: maintain(profile), settings.proteinFirst, tdeeOverride = settings.tdeeOverride)
    }

    /** Targets for one day, with calorie cycling and festival days applied (the weekly total stays the same). */
    fun forDate(date: LocalDate): Flow<DailyTargets> = combine(
        users.profile.filterNotNull(),
        users.goal,
        users.settings,
    ) { profile, goal, settings ->
        val base = TargetCalculator.targets(profile, goal ?: maintain(profile), settings.proteinFirst, tdeeOverride = settings.tdeeOverride)
        com.blez.caloriestracker.core.domain.calc.DayPlanAdjust.adjust(base, date, settings, profile.trainingDaysPerWeek, TargetCalculator.kcalFloor(profile.sex))
    }

    private fun maintain(p: UserProfile) = Goal(GoalType.MAINTAIN, p.weightKg, 0.0)
}

class ObserveDaySummary @Inject constructor(
    private val targets: ObserveDailyTargets,
    private val meals: MealRepository,
    private val water: WaterRepository,
    private val workouts: com.blez.caloriestracker.core.domain.repository.WorkoutRepository,
    private val health: com.blez.caloriestracker.core.domain.repository.HealthSync,
    private val users: UserRepository,
) {
    /** Burned kcal: logged workouts, or Health Connect's active kcal for today when it's higher (no double counting). */
    private fun burnedOn(date: LocalDate): Flow<Int> = combine(workouts.kcalBurnedOn(date), health.snapshot, users.settings) { w, hc, s ->
        val active = if (s.healthConnect && date == LocalDate.now()) hc.activeKcal ?: 0 else 0
        maxOf(w, active)
    }

    operator fun invoke(date: LocalDate): Flow<DaySummary> = combine(
        targets.forDate(date),
        meals.entriesFor(date),
        water.totalMlFor(date),
        water.glassesFor(date),
        burnedOn(date),
    ) { t, entries, waterMl, glasses, burned ->
        val eaten = entries.fold(Macros()) { acc, e -> acc + Macros(e.kcal, e.proteinG, e.carbsG, e.fatG) }
        DaySummary(date, eaten, burnedKcal = burned, waterMl = waterMl, glassesLogged = glasses, targets = t, meals = entries)
    }
}

class SearchFoods @Inject constructor(private val foods: FoodRepository) {
    operator fun invoke(query: Flow<String>): Flow<List<Food>> =
        combine(foods.foods, foods.usage, query) { all, usage, q -> FoodSearch.search(all, q, usage) }
}

/** Logs a thali/plate: each food × portions becomes one meal entry. */
class LogFoods @Inject constructor(private val meals: MealRepository) {
    suspend operator fun invoke(date: LocalDate, mealType: MealType, items: Map<Food, Double>, nowMs: Long) {
        val entries = items.filterValues { it > 0 }.map { (food, portions) ->
            MealEntry(
                date = date,
                mealType = mealType,
                foodId = food.id,
                foodName = food.name,
                portions = portions,
                kcal = food.kcal * portions,
                proteinG = food.proteinG * portions,
                carbsG = food.carbsG * portions,
                fatG = food.fatG * portions,
                loggedAtEpochMs = nowMs,
            )
        }
        if (entries.isNotEmpty()) meals.add(entries)
    }
}

fun Map<Food, Double>.totalMacros(): Macros = entries.fold(Macros()) { acc, (f, n) ->
    acc + Macros(f.kcal * n, f.proteinG * n, f.carbsG * n, f.fatG * n)
}

class ObserveOnboardingComplete @Inject constructor(private val users: UserRepository) {
    operator fun invoke(): Flow<Boolean> = users.onboardingComplete.map { it }
}
