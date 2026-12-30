package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.FoodMention
import com.blez.caloriestracker.core.domain.calc.FoodSearch
import com.blez.caloriestracker.core.domain.calc.VoiceContext
import com.blez.caloriestracker.core.domain.calc.VoiceIntent
import com.blez.caloriestracker.core.domain.calc.VoiceIntentParser
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.MealType
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** One spoken food, matched to the database: [food] null means "didn't find it" (with [alternatives]). */
data class FoodLine(val said: FoodMention, val food: Food?, val portions: Double, val alternatives: List<Food>)

data class FoodDraft(val lines: List<FoodLine>, val meal: MealType) {
    val kcal get() = lines.sumOf { (it.food?.kcal ?: 0.0) * it.portions }
    val protein get() = lines.sumOf { (it.food?.proteinG ?: 0.0) * it.portions }
}

/**
 * Text → intent, with the database in the loop for food. When the rules can't match a food and the local AI is
 * on, the model rewrites the sentence into simple "qty name" items, which are matched again (never trusted blindly).
 */
class UnderstandVoice @Inject constructor(
    private val foods: FoodRepository,
    private val assistant: SmartAssistant,
    private val time: TimeProvider,
) {
    suspend fun intent(text: String, context: VoiceContext): VoiceIntent = VoiceIntentParser.parse(text, context)

    suspend fun foodDraft(intent: VoiceIntent.LogFood, original: String): FoodDraft {
        val all = foods.foods.first()
        val usage = foods.usage.first()
        var lines = intent.items.map { match(it, all, usage) }
        if (lines.any { it.food == null }) {
            smartItems(original)?.let { better ->
                val retry = better.map { match(it, all, usage) }
                if (retry.count { it.food != null } > lines.count { it.food != null }) lines = retry
            }
        }
        return FoodDraft(lines, intent.meal ?: mealNow())
    }

    fun mealNow(): MealType = when (time.now().hour) {
        in 4..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 16..18 -> MealType.SNACK
        else -> MealType.DINNER
    }

    private fun match(m: FoodMention, all: List<Food>, usage: Map<Long, Int>): FoodLine {
        val hits = FoodSearch.search(all, m.name, usage, limit = 4)
        val best = hits.firstOrNull()
        val portions = when {
            best == null -> m.qty
            m.unit == "g" && best.portionGrams > 0 -> m.qty / best.portionGrams
            m.unit == "ml" && best.portionGrams > 0 -> m.qty / best.portionGrams
            m.unit == "small" -> m.qty * 0.75
            m.unit == "large" -> m.qty * 1.5
            else -> m.qty
        }
        return FoodLine(m, best, ((portions * 4).toInt().coerceAtLeast(1)) / 4.0, hits.drop(1))
    }

    private suspend fun smartItems(text: String): List<FoodMention>? {
        val prompt = """
            Extract the foods from: "$text"
            Reply with JSON only: {"items":[{"name":"simple food name","qty":number}]}. Use common Indian names (roti, dal, curd, rice).
        """.trimIndent()
        val raw = assistant.generate(prompt, "You turn food sentences into compact JSON and nothing else.", timeoutMs = 8_000) ?: return null
        return Regex(""""name"\s*:\s*"([^"]{2,40})"\s*,\s*"qty"\s*:\s*([\d.]+)""").findAll(raw)
            .mapNotNull { m -> m.groupValues[2].toDoubleOrNull()?.takeIf { it in 0.25..20.0 }?.let { FoodMention(m.groupValues[1].lowercase(), it, null) } }
            .toList().takeIf { it.isNotEmpty() }
    }
}
