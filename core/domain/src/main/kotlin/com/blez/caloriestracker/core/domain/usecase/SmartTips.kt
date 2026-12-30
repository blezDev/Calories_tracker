package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.model.Recipe
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** The LLM's take on the rule engine's picks: same candidates, maybe a new order, plus a one-line tip. */
data class SmartPick(val orderedIds: List<String>, val tip: String)

/**
 * Grounded tips: the rule engine picks real recipes; the model may only reorder those ids and write a
 * short line. Anything that doesn't validate (unknown ids, numbers it invented, too long) is dropped.
 */
class SmartTips @Inject constructor(private val assistant: SmartAssistant) {
    suspend operator fun invoke(
        picks: List<Pair<Recipe, String>>, meal: String, kcalLeft: Int, proteinLeft: Int, diet: String,
    ): SmartPick? {
        if (picks.isEmpty()) return null
        val lines = picks.joinToString("\n") { (r, _) -> "- id=${r.id}: ${r.name}, ${r.kcal} kcal, ${r.proteinG} g protein, ${r.totalMin} min" }
        val prompt = """
            It's $meal time. Left today: $kcalLeft kcal and $proteinLeft g protein. Diet: $diet.
            Candidate air-fryer recipes:
            $lines
            Reply with JSON only: {"order": [ids best first], "tip": "one friendly sentence under 20 words"}.
            Use only the ids above. Don't state any calorie or protein numbers in the tip.
        """.trimIndent()
        val system = "You are Gym Buddy, an upbeat Indian fitness coach. You answer with compact JSON and nothing else."
        val raw = assistant.generate(prompt, system, timeoutMs = 10_000) ?: return null
        return parse(raw, picks.map { it.first.id })
    }

    /** Waits (up to [timeoutMs]) for the selected model to finish loading. False when AI is off or it never loads. */
    suspend fun awaitReady(timeoutMs: Long = 30_000): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
        assistant.status.first { !it.enabled || it.engine == null || it.ready }.ready
    } ?: false

    internal fun parse(raw: String, allowed: List<String>): SmartPick? =
        SmartJson.orderAndLine(raw, "tip", allowed)?.let { (order, tip) -> SmartPick(order, tip) }
}
