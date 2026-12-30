package com.blez.caloriestracker.feature.workout.impl.live

import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.Supersets
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.CoachVoice
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.WorkoutWithSets
import com.blez.caloriestracker.core.voice.VoiceOutput
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spoken cues while a workout runs. Minimal: rest length, "10 seconds", "go" with what's next.
 * Full adds the set's numbers, PR call-outs, superset switches and a short recap. Music ducks while it talks.
 */
@Singleton
class VoiceCoach @Inject constructor(
    private val workouts: WorkoutRepository,
    private val users: UserRepository,
    private val manager: WorkoutSessionManager,
    private val voice: VoiceOutput,
    private val time: TimeProvider,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    private var restJob: Job? = null
    private var lastRestEnd: Long? = null
    private var sessionId: Long? = null
    private var lastDone = 0
    private var mode = CoachVoice.OFF

    override fun onAppStart() {
        scope.launch {
            combine(workouts.active, users.settings) { w, s -> w to s.coachVoice }.collect { (w, m) ->
                mode = m
                if (m == CoachVoice.OFF) { restJob?.cancel(); remember(w); return@collect }
                onChange(w)
            }
        }
        scope.launch { manager.prs.collect { prs -> if (mode != CoachVoice.OFF) prs.firstOrNull()?.let { voice.speak("New personal record on ${it.exerciseName}!", flush = false) } } }
        scope.launch { manager.switches.collect { name -> if (mode == CoachVoice.FULL) voice.speak("Switch. $name.") } }
    }

    private fun remember(w: WorkoutWithSets?) {
        sessionId = w?.session?.id; lastRestEnd = w?.session?.restEndsAtMs; lastDone = w?.sets?.count { it.completed } ?: 0
    }

    private fun onChange(w: WorkoutWithSets?) {
        if (w == null) {
            // Finished (not discarded with nothing done): a short recap.
            if (sessionId != null && lastDone > 0 && mode == CoachVoice.FULL) voice.speak("Workout done. $lastDone sets. Great work today.")
            restJob?.cancel(); remember(null); return
        }
        if (w.session.id != sessionId) {
            sessionId = w.session.id; lastDone = w.sets.count { it.completed }; lastRestEnd = w.session.restEndsAtMs
            if (mode == CoachVoice.FULL && lastDone == 0) Supersets.next(w.sets)?.let { voice.speak("Let's go. First up: ${describe(it, w)}") }
            return
        }
        lastDone = w.sets.count { it.completed }
        val end = w.session.restEndsAtMs
        if (end != lastRestEnd) {
            lastRestEnd = end
            restJob?.cancel()
            if (end != null && end > time.nowMs()) startRest(end)
        }
    }

    private fun startRest(end: Long) {
        restJob = scope.launch {
            val total = ((end - time.nowMs()) / 1000).toInt()
            val next = workouts.activeNow()?.let { a -> Supersets.next(a.sets)?.let { it to a } }
            val nextLine = next?.let { (s, a) -> if (mode == CoachVoice.FULL) describe(s, a) else s.exerciseName }
            voice.speak("Rest ${spokenTime(total)}." + (nextLine?.let { " Next: $it." } ?: ""))
            if (mode == CoachVoice.FULL && total >= 120) {
                delay((end - time.nowMs()) / 2)
                voice.speak("Halfway.")
            }
            if (total >= 25) {
                delay((end - 10_000 - time.nowMs()).coerceAtLeast(0))
                voice.speak("10 seconds. Get ready.")
            }
            delay((end - time.nowMs()).coerceAtLeast(0))
            // Rest still running to its end (not skipped or extended).
            val a = workouts.activeNow() ?: return@launch
            if (a.session.restEndsAtMs != null && kotlin.math.abs(a.session.restEndsAtMs!! - end) > 2_000) return@launch
            voice.speak("Go." + (Supersets.next(a.sets)?.let { " ${if (mode == CoachVoice.FULL) describe(it, a) else it.exerciseName}." } ?: ""))
        }
    }

    /** "Bench press, set 2 of 4, 60 kilos, 8 reps". */
    private fun describe(s: LoggedSet, w: WorkoutWithSets): String {
        val total = w.sets.count { it.exerciseOrder == s.exerciseOrder }
        return buildString {
            append(s.exerciseName).append(", set ${s.setIndex + 1} of $total")
            s.weightKg?.takeIf { it > 0 }?.let { append(", ${if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(it)} kilos") }
            s.reps?.let { append(", $it reps") }
            s.durationSec?.takeIf { s.reps == null }?.let { append(", ${spokenTime(it)}") }
        }
    }

    private fun spokenTime(sec: Int): String = when {
        sec < 60 -> "$sec seconds"
        sec % 60 == 0 -> "${sec / 60} minute${if (sec >= 120) "s" else ""}"
        else -> "${sec / 60} minute${if (sec >= 120) "s" else ""} ${sec % 60} seconds"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class VoiceCoachModule {
    @Binds @IntoSet abstract fun init(c: VoiceCoach): AppInitializer
}
