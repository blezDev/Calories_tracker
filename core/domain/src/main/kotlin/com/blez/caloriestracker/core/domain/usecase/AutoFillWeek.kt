package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.DayPlanAdjust
import com.blez.caloriestracker.core.domain.calc.MealPlanFill
import com.blez.caloriestracker.core.domain.repository.MealPlanRepository
import com.blez.caloriestracker.core.domain.repository.PantryRepository
import com.blez.caloriestracker.core.domain.repository.RecipeRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.Recipe
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/**
 * Builds a "Plan my week" preview (nothing is saved). The on-device model only picks recipe ids from each
 * day's shortlist, for variety; the rules choose servings and check every day against its kcal target.
 */
class AutoFillWeek @Inject constructor(
    private val plan: MealPlanRepository,
    private val recipes: RecipeRepository,
    private val pantry: PantryRepository,
    private val users: UserRepository,
    private val targets: ObserveDailyTargets,
    private val assistant: SmartAssistant,
) {
    data class Preview(val days: List<MealPlanFill.DayPlan>, val smart: Boolean)

    suspend operator fun invoke(weekStart: LocalDate, options: MealPlanFill.Options, today: LocalDate = LocalDate.now()): Preview {
        val settings = users.settings.first()
        val profile = users.profile.first()
        val o = options.copy(
            diet = options.diet ?: profile?.diet,
            // Days already past aren't planned.
            days = options.days.filter { !weekStart.plusDays(it.toLong()).isBefore(today) }.toSet(),
        )
        val existing = plan.week(weekStart).first()
        val all = recipes.all()
        val trainingWeekdays = DayPlanAdjust.weekdays(settings, profile?.trainingDaysPerWeek ?: 3)
        val dates = o.days.map { weekStart.plusDays(it.toLong()) }
        val dayTargets = dates.associateWith { d -> targets.forDate(d).first().kcal }
        val training = dates.filter { it.dayOfWeek.value in trainingWeekdays }.toSet()
        var usedModel = false
        val smart = settings.smartEnabled
        val days = MealPlanFill.fill(
            weekStart, existing, all, dayTargets, training, pantry.items.first(), o,
            choose = { date, isTraining, lists, earlier ->
                if (!smart) null else pickWithModel(date, isTraining, lists, earlier)?.also { if (it.isNotEmpty()) usedModel = true }
            },
        )
        return Preview(days, usedModel)
    }

    private suspend fun pickWithModel(date: LocalDate, training: Boolean, lists: Map<MealType, List<Recipe>>, earlier: List<String>): Map<MealType, String>? {
        val day = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val body = lists.entries.joinToString("\n") { (m, l) ->
            "${m.name.lowercase()}: " + l.joinToString("; ") { "${it.id} = ${it.name} (${it.kcal} kcal, ${it.proteinG} g protein)" }
        }
        val raw = assistant.generate(
            prompt = """
                Plan $day${if (training) " (a training day: favour protein)" else ""}.
                Pick one option id for each meal from these lists:
                $body
                Planned earlier this week: ${earlier.joinToString(", ").ifEmpty { "nothing" }}. Prefer variety.
                Reply with JSON only, e.g. {"breakfast": "id", "lunch": "id"}.
            """.trimIndent(),
            system = "You are a meal planner. You answer with compact JSON and nothing else, using only the ids given.",
            timeoutMs = 8_000,
        ) ?: return null
        return lists.mapNotNull { (m, l) ->
            val id = Regex(""""${m.name.lowercase()}"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.get(1)?.trim()
            id?.takeIf { v -> l.any { it.id == v } }?.let { m to it }
        }.toMap()
    }
}
