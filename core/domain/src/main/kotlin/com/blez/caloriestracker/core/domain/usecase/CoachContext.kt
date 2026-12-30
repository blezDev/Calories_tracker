package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.InjuryRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * The coach's system prompt: who the user is and today's real numbers, so answers are grounded in the app's
 * data instead of guesses. Kept short — small models have small context windows.
 */
class CoachContext @Inject constructor(
    private val users: UserRepository,
    private val observeDay: ObserveDaySummary,
    private val workouts: WorkoutRepository,
    private val injuries: InjuryRepository,
    private val muscleLoad: ObserveMuscleLoad,
    private val suggest: SuggestWorkout,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(): String {
        val p = users.profile.first()
        val goal = users.goal.first()
        val day = observeDay(time.today()).first()
        val load = muscleLoad().first()
        val last = workouts.history.first().firstOrNull()
        val open = injuries.open()
        val idea = runCatching { suggest.once() }.getOrNull()
        val facts = buildList {
            p?.let {
                add("User: ${it.name ?: "friend"}, ${it.ageYears} y, ${it.sex.name.lowercase()}, ${it.heightCm.roundToInt()} cm, ${"%.1f".format(it.weightKg)} kg, ${it.diet.label}, ${it.experience.name.lowercase()} lifter, trains ${it.trainingDaysPerWeek}x a week.")
            }
            goal?.let { add("Goal: ${it.type.label}.") }
            add("Today: ate ${day.eaten.kcal.roundToInt()} of ${day.targets.kcal} kcal, ${day.eaten.proteinG.roundToInt()} of ${day.targets.proteinG} g protein, water ${day.waterMl} ml, burned ${day.burnedKcal} kcal.")
            last?.let {
                val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(it.startedAtMs).atZone(time.zone()).toLocalDate(), time.today())
                add("Last workout: ${it.name}, ${if (days == 0L) "today" else "$days days ago"}.")
            }
            val low = load.sets.entries.sortedBy { it.value }.take(3).map { it.key.label }
            if (load.sets.isNotEmpty()) add("Least trained this week: ${low.joinToString()}.")
            if (load.recovering.isNotEmpty()) add("Recovering (trained hard in 48 h): ${load.recovering.joinToString { it.label }}.")
            if (open.isNotEmpty()) add("Open injuries: ${open.joinToString { it.area.label }}. Avoid loading these.")
            idea?.let { add("App's workout idea: ${it.title} — ${it.exercises.joinToString { e -> e.exercise.name }}.") }
        }
        return """
            You are Gym Buddy, a friendly fitness and nutrition coach inside an Indian calorie and gym app.
            Answer in 2–4 short sentences, plain text, no markdown. Be practical and encouraging.
            Use the facts below; don't invent the user's numbers. Suggest Indian vegetarian-friendly foods when relevant.
            For pain, injury or medical questions, give general advice and suggest seeing a doctor or physio.
            Facts:
            ${facts.joinToString("\n")}
        """.trimIndent()
    }
}
