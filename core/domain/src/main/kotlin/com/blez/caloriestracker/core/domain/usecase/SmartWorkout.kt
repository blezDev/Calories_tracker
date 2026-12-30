package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.WorkoutIdea
import com.blez.caloriestracker.core.domain.calc.WorkoutSuggester
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.InjuryRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/** Rule-built workout idea, live as training, injuries and equipment change. */
class SuggestWorkout @Inject constructor(
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val users: UserRepository,
    private val injuries: InjuryRepository,
    private val muscleLoad: ObserveMuscleLoad,
    private val time: TimeProvider,
) {
    operator fun invoke(): Flow<WorkoutIdea?> {
        val library = flow { emit(exercises.all()) }
        val familiar = workouts.completedSetsBetween(time.nowMs() - 60 * 86_400_000L, Long.MAX_VALUE)
        return combine(library, muscleLoad(), injuries.injuries, users.settings, familiar) { all, load, inj, s, sets ->
            WorkoutSuggester.suggest(all, load, inj, s.equipmentProfile, sets.map { it.exerciseId }.toSet())
        }
    }

    suspend fun once(): WorkoutIdea? = invoke().first()
}

/** The LLM may reorder the rule engine's exercises and add one line of "why"; it can't add exercises or numbers. */
class SmartWorkout @Inject constructor(private val assistant: SmartAssistant) {
    /** Waits for the selected model to load; false when AI is off or it never loads. */
    suspend fun awaitReady(timeoutMs: Long = 30_000): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
        assistant.status.first { !it.enabled || it.engine == null || it.ready }.ready
    } ?: false

    suspend operator fun invoke(idea: WorkoutIdea, readiness: String?): WorkoutIdea? {
        val lines = idea.exercises.joinToString("\n") { "- id=${it.exercise.id}: ${it.exercise.name} (${it.reason})" }
        val prompt = """
            Today's suggested ${idea.title.lowercase()}. Focus: ${idea.focus.joinToString { it.label }}.
            ${if (idea.skipped.isNotEmpty()) "Still recovering, skipped: ${idea.skipped.joinToString { it.label }}." else ""}
            ${readiness ?: ""}
            Exercises:
            $lines
            Reply with JSON only: {"order": [ids in the best training order], "why": "one motivating sentence under 22 words"}.
            Use only the ids above. Don't state any numbers in "why".
        """.trimIndent()
        val system = "You are Gym Buddy, an upbeat strength coach. You answer with compact JSON and nothing else."
        val raw = assistant.generate(prompt, system, timeoutMs = 10_000) ?: return null
        val parsed = SmartJson.orderAndLine(raw, "why", idea.exercises.map { it.exercise.id }) ?: return null
        val byId = idea.exercises.associateBy { it.exercise.id }
        // The model's order within each kind; big compound lifts always go first while you're fresh.
        val ordered = parsed.first.mapNotNull { byId[it] }
            .sortedBy { if (it.exercise.category == com.blez.caloriestracker.core.model.ExerciseCategory.COMPOUND) 0 else 1 }
        return idea.copy(exercises = ordered, why = parsed.second)
    }
}

/** Shared validation for the small JSON answers the models give. */
object SmartJson {
    /** ("order" ids filtered to [allowed], then the rest; the [lineKey] text) or null when it doesn't validate. */
    fun orderAndLine(raw: String, lineKey: String, allowed: List<String>): Pair<List<String>, String>? {
        val json = raw.substringAfter('{', "").substringBeforeLast('}', "").let { if (it.isBlank()) return null else "{$it}" }
        val line = Regex(""""$lineKey"\s*:\s*"([^"]{3,180})"""").find(json)?.groupValues?.get(1)?.trim() ?: return null
        // Invented numbers (sets, kg, kcal) are the rule engine's job.
        if (Regex("""\d{2,}""").containsMatchIn(line)) return null
        val ids = Regex(""""order"\s*:\s*\[(.*?)]""", RegexOption.DOT_MATCHES_ALL).find(json)?.groupValues?.get(1)
            ?.let { Regex(""""([^"]+)"""").findAll(it).map { m -> m.groupValues[1] }.toList() }.orEmpty()
        val valid = ids.filter { it in allowed }.distinct()
        return (valid + allowed.filter { it !in valid }) to line
    }
}
