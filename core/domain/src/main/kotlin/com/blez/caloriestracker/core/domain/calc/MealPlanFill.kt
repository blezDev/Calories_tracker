package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DietPreference
import com.blez.caloriestracker.core.model.MealPlanSlot
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.PantryItem
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.model.RecipeCategory
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Plan my week": fills empty meal-planner slots from your recipes. The rules build a shortlist per slot
 * (diet, time, meal fit, kcal fit, protein, pantry items that expire soon, variety); a chooser (the
 * on-device model, or the top score) picks from it; then each day is fitted to its kcal target.
 */
object MealPlanFill {
    data class Options(
        /** 0 = Monday … 6 = Sunday. */
        val days: Set<Int> = (0..6).toSet(),
        val meals: Set<MealType> = setOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER),
        val diet: DietPreference? = null,
        val maxMinutes: Int? = null,
        val usePantry: Boolean = true,
        val highProtein: Boolean = false,
    )

    data class Pick(val date: LocalDate, val mealType: MealType, val recipe: Recipe, val servings: Double, val alternatives: List<Recipe>) {
        val kcal: Double get() = recipe.kcal * servings
        val proteinG: Double get() = recipe.proteinG * servings
    }

    data class DayPlan(val date: LocalDate, val targetKcal: Int, val existingKcal: Int, val training: Boolean, val picks: List<Pick>) {
        val totalKcal: Int get() = existingKcal + picks.sumOf { it.kcal }.roundToInt()
        val proteinG: Int get() = picks.sumOf { it.proteinG }.roundToInt()
    }

    /** Share of the day's kcal per meal. */
    val share = mapOf(MealType.BREAKFAST to 0.25, MealType.LUNCH to 0.35, MealType.DINNER to 0.30, MealType.SNACK to 0.10)

    fun suits(r: Recipe, type: MealType): Boolean {
        if (r.mealTypes.isNotEmpty()) return type in r.mealTypes
        return when (type) {
            MealType.BREAKFAST -> r.category == RecipeCategory.BREAKFAST
            MealType.LUNCH, MealType.DINNER -> r.category == RecipeCategory.MAIN || r.category == RecipeCategory.CURRY
            MealType.SNACK -> r.category == RecipeCategory.SNACK || r.category == RecipeCategory.STARTER
        }
    }

    fun candidates(recipes: List<Recipe>, type: MealType, o: Options): List<Recipe> = recipes.filter { r ->
        r.kcal > 0 && (o.diet == null || r.fits(o.diet)) && (o.maxMinutes == null || r.totalMin <= o.maxMinutes) && suits(r, type)
    }

    fun servingsFor(r: Recipe, budget: Double): Double =
        ((budget / r.kcal) * 2).roundToInt().coerceIn(1, 4) / 2.0

    /** Higher is better. */
    fun score(
        r: Recipe, budget: Double, training: Boolean, o: Options,
        expiring: Map<String, Int>, usedRecently: Set<String>, usedThisWeek: Map<String, Int>,
    ): Double {
        if (r.id in usedRecently) return Double.NEGATIVE_INFINITY
        val s = servingsFor(r, budget)
        val fit = 1.0 - (abs(r.kcal * s - budget) / budget).coerceAtMost(1.0)
        val proteinPer100 = r.proteinG * 100.0 / r.kcal
        val protein = (proteinPer100 / 10.0).coerceAtMost(1.0) * (if (o.highProtein || training) 1.5 else 0.8)
        val pantry = if (o.usePantry) r.ingredients.sumOf { i -> expiring[i.key]?.let { days -> (6 - days).coerceAtLeast(1) / 5.0 } ?: 0.0 }.coerceAtMost(1.5) else 0.0
        val repeat = (usedThisWeek[r.id] ?: 0) * 0.6
        return fit * 2.0 + protein + pantry - repeat
    }

    /** Pantry keys that expire within 5 days of [date] → days left. */
    fun expiring(pantry: List<PantryItem>, date: LocalDate): Map<String, Int> = pantry.mapNotNull { p ->
        val left = p.expiresEpochDay?.let { (it - date.toEpochDay()).toInt() } ?: return@mapNotNull null
        if (left in 0..5) p.key to left else null
    }.toMap()

    /**
     * Fills the week. [targets] is each day's kcal target (with cycling and festival days applied);
     * [choose] may pick a recipe id per meal from the day's shortlists, or return null to take the top scores.
     */
    suspend fun fill(
        weekStart: LocalDate,
        existing: List<MealPlanSlot>,
        recipes: List<Recipe>,
        targets: Map<LocalDate, Int>,
        trainingDays: Set<LocalDate>,
        pantry: List<PantryItem>,
        o: Options,
        choose: suspend (date: LocalDate, training: Boolean, shortlists: Map<MealType, List<Recipe>>, earlier: List<String>) -> Map<MealType, String>? = { _, _, _, _ -> null },
    ): List<DayPlan> {
        val byId = recipes.associateBy { it.id }
        val usedThisWeek = mutableMapOf<String, Int>()
        existing.forEach { usedThisWeek.merge(it.recipeId, 1, Int::plus) }
        val history = ArrayDeque<Pair<LocalDate, String>>()
        existing.forEach { history += LocalDate.ofEpochDay(it.epochDay) to it.recipeId }
        val out = mutableListOf<DayPlan>()
        for (i in o.days.sorted()) {
            val date = weekStart.plusDays(i.toLong())
            val target = targets[date] ?: continue
            val training = date in trainingDays
            val here = existing.filter { it.epochDay == date.toEpochDay() }
            val existingKcal = here.sumOf { s -> (byId[s.recipeId]?.kcal ?: 0) * s.servings }.roundToInt()
            val open = o.meals.filter { m -> here.none { it.mealType == m } }.sortedBy { it.ordinal }
            if (open.isEmpty()) continue
            val left = (target - existingKcal).coerceAtLeast(0)
            val shareSum = open.sumOf { share[it] ?: 0.1 }
            // No repeats within 2 days.
            val recent = history.filter { (d, _) -> abs(d.toEpochDay() - date.toEpochDay()) <= 2 }.map { it.second }.toMutableSet()
            val expiringHere = expiring(pantry, date)
            val budgets = open.associateWith { m -> left * (share[m] ?: 0.1) / shareSum }
            val shortlists = open.associateWith { m ->
                val b = budgets.getValue(m).coerceAtLeast(150.0)
                candidates(recipes, m, o)
                    .map { it to score(it, b, training, o, expiringHere, recent, usedThisWeek) }
                    .filter { it.second.isFinite() }
                    .sortedByDescending { it.second }
                    .take(5).map { it.first }
            }.filterValues { it.isNotEmpty() }
            val chosen = runCatching { choose(date, training, shortlists, history.map { byId[it.second]?.name.orEmpty() }.takeLast(10)) }.getOrNull()
            val picks = mutableListOf<Pick>()
            for ((m, list) in shortlists) {
                // A recipe used earlier the same day isn't picked again.
                val pool = list.filter { r -> picks.none { it.recipe.id == r.id } }
                if (pool.isEmpty()) continue
                val r = chosen?.get(m)?.let { id -> pool.firstOrNull { it.id == id } } ?: pool.first()
                picks += Pick(date, m, r, servingsFor(r, budgets.getValue(m).coerceAtLeast(150.0)), pool)
            }
            val fitted = fitDay(picks, target, existingKcal)
            fitted.forEach { p -> usedThisWeek.merge(p.recipe.id, 1, Int::plus); history += date to p.recipe.id; recent += p.recipe.id }
            out += DayPlan(date, target, existingKcal, training, fitted)
        }
        return out
    }

    /** Servings nudged in half steps so the day lands within ±10% of the target; it never overshoots on purpose. */
    fun fitDay(picks: List<Pick>, target: Int, existingKcal: Int): List<Pick> {
        var l = picks.toMutableList()
        fun total() = existingKcal + l.sumOf { it.kcal }
        var guard = 0
        while (total() > target * 1.10 && guard++ < 20) {
            val big = l.filter { it.servings > 0.5 }.maxByOrNull { it.kcal }
            if (big != null) l[l.indexOf(big)] = big.copy(servings = big.servings - 0.5)
            else {
                // Still over at half portions: drop the snack first, then the biggest meal.
                val drop = l.firstOrNull { it.mealType == MealType.SNACK } ?: l.maxByOrNull { it.kcal } ?: break
                l = l.filter { it !== drop }.toMutableList()
            }
        }
        guard = 0
        while (total() < target * 0.90 && guard++ < 20) {
            // Up to 3 servings when a day is still short (small recipes); never past +10%.
            val grow = l.filter { it.servings < 3.0 && total() + it.recipe.kcal * 0.5 <= target * 1.10 }.maxByOrNull { it.recipe.proteinG.toDouble() / it.recipe.kcal } ?: break
            l[l.indexOf(grow)] = grow.copy(servings = grow.servings + 0.5)
        }
        return l
    }
}
