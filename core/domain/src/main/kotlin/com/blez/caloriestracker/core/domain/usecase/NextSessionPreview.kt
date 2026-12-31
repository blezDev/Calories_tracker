package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.DayPlanAdjust
import com.blez.caloriestracker.core.domain.calc.OverloadCoach
import com.blez.caloriestracker.core.domain.calc.Programs
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.Exercise
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/**
 * Tomorrow's session at a glance, for the evening "overload" reminder:
 * "Push day · Bench Press 62.5 kg × 8 (up 2.5 kg)". Uses the program's next day, or Buddy's pick.
 */
class NextSessionPreview @Inject constructor(
    private val users: UserRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val suggest: SuggestWorkout,
) {
    data class Line(val name: String, val text: String, val up: Boolean)
    data class Preview(val title: String, val lines: List<Line>) {
        fun body(): String = lines.joinToString("\n") { it.text }
    }

    /** Null when [date] isn't one of your training days or there's nothing to show. */
    suspend fun forDate(date: LocalDate): Preview? {
        val s = users.settings.first()
        val profile = users.profile.first() ?: return null
        if (date.dayOfWeek.value !in DayPlanAdjust.weekdays(s, profile.trainingDaysPerWeek)) return null
        if (s.deloadUntilEpochDay?.let { date.toEpochDay() <= it } == true) return null
        val all = exercises.all().associateBy { it.id }
        val program = s.program?.let { st -> Programs.byId(st.programId)?.let { p -> p to p.days[st.nextDay % p.days.size] } }
        val (title, moves) = if (program != null) {
            program.second.name to program.second.exerciseIds.mapNotNull { all[it] }
        } else {
            val idea = suggest.once() ?: return null
            idea.title to idea.exercises.map { it.exercise }
        }
        val lines = moves.take(4).mapNotNull { line(it) }
        if (lines.isEmpty()) return null
        return Preview(title, lines)
    }

    /** The next training day within a week, starting [from] (today counts). */
    suspend fun upcoming(from: LocalDate): Pair<LocalDate, Preview>? {
        for (i in 0..7) { val d = from.plusDays(i.toLong()); forDate(d)?.let { return d to it } }
        return null
    }

    private suspend fun line(e: Exercise): Line? {
        val recent = workouts.recentSetsFor(e.id, 3)
        val t = OverloadCoach.next(e, recent)
        val w = t.weightKg ?: return null
        val last = recent.firstOrNull()?.filter { it.completed && !it.isWarmup }?.mapNotNull { it.weightKg }?.maxOrNull()
        val diff = last?.let { w - it } ?: 0.0
        val change = when {
            diff > 0.01 -> " (up ${kg(diff)} kg)"
            diff < -0.01 -> " (down ${kg(-diff)} kg, rebuild)"
            else -> ", beat last time's reps"
        }
        return Line(e.name, "${e.name}: ${kg(w)} kg × ${t.reps.last}$change", diff > 0.01)
    }

    private fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.ENGLISH, "%.2f", v).trimEnd('0').trimEnd('.')
}
