package com.blez.caloriestracker.feature.workout.impl

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.OverloadCoach
import com.blez.caloriestracker.core.domain.calc.PrDetector
import com.blez.caloriestracker.core.domain.calc.Programs
import com.blez.caloriestracker.core.domain.calc.Volume
import com.blez.caloriestracker.core.domain.calc.WorkoutCalories
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.PersonalRecord
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One place that changes the active workout, used by the logger screen and the live notification actions,
 * so both behave the same (PR detection, rest timer, haptics, kcal).
 */
@Singleton
class WorkoutSessionManager @Inject constructor(
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val injuries: com.blez.caloriestracker.core.domain.repository.InjuryRepository,
) {
    private val _prs = MutableSharedFlow<List<PersonalRecord>>(extraBufferCapacity = 4)
    /** New records worth celebrating (PR stamp). */
    val prs: SharedFlow<List<PersonalRecord>> = _prs
    private val _switches = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Superset switch: the exercise to move to now (no rest). */
    val switches: SharedFlow<String> = _switches

    /** Links the exercise at [order] with the next one into a superset (joining an existing group). */
    suspend fun linkWithNext(order: Int) {
        val w = workouts.activeNow() ?: return
        val orders = w.sets.map { it.exerciseOrder }.distinct().sorted()
        val nextOrder = orders.firstOrNull { it > order } ?: return
        val group = w.sets.firstOrNull { it.exerciseOrder == order }?.supersetGroup
            ?: w.sets.firstOrNull { it.exerciseOrder == nextOrder }?.supersetGroup ?: order
        val members = w.sets.filter { it.supersetGroup == group }.map { it.exerciseOrder } + order + nextOrder
        workouts.setSuperset(w.session.id, members.distinct(), group)
        haptics.play(HapticEvent.SELECT)
    }

    suspend fun unlink(order: Int) {
        val w = workouts.activeNow() ?: return
        val group = w.sets.firstOrNull { it.exerciseOrder == order }?.supersetGroup ?: return
        workouts.setSuperset(w.session.id, listOf(order), null)
        // A group of one is no group.
        val left = w.sets.filter { it.supersetGroup == group && it.exerciseOrder != order }.map { it.exerciseOrder }.distinct()
        if (left.size == 1) workouts.setSuperset(w.session.id, left, null)
    }

    suspend fun start(name: String = defaultName()): Long {
        val existing = workouts.activeNow()?.session?.id
        val id = workouts.start(name, time.nowMs())
        if (existing == null) workouts.setRest(id, null, users.settings.first().restSeconds)
        haptics.play(HapticEvent.SELECT)
        return id
    }

    /** Starts the program's next day with all its exercises. The pointer moves on only when it's finished. */
    suspend fun startProgramDay(): Boolean {
        val state = users.settings.first().program ?: return false
        val program = Programs.byId(state.programId) ?: return false
        if (workouts.activeNow() != null) return true
        val day = program.days[state.nextDay % program.days.size]
        start(day.name)
        val catalog = exercises.all().associateBy { it.id }
        // Swap lifts that would load an open injury for the closest safe alternative.
        val open = injuries.open()
        val profile = users.settings.first().equipmentProfile
        val all = catalog.values.toList()
        day.exerciseIds.mapNotNull { catalog[it] }.forEach { e ->
            val pick = if (com.blez.caloriestracker.core.domain.calc.InjuryRules.affecting(e, open).isEmpty()) e
            else com.blez.caloriestracker.core.domain.calc.ExerciseSwap.alternatives(e, all, profile, avoid = { com.blez.caloriestracker.core.domain.calc.InjuryRules.affecting(it, open).isNotEmpty() }, count = 1).firstOrNull()
            pick?.let { addExercise(it) }
        }
        return true
    }

    suspend fun target(exercise: Exercise): OverloadTarget {
        val recent = workouts.recentSetsFor(exercise.id, 3)
        var base = OverloadCoach.next(exercise, recent)
        // Injury: hold the last weight instead of progressing.
        val hurt = com.blez.caloriestracker.core.domain.calc.InjuryRules.affecting(exercise, injuries.open()).firstOrNull()
        if (hurt != null) {
            val lastW = recent.firstOrNull()?.filter { it.completed && !it.isWarmup }?.mapNotNull { it.weightKg }?.maxOrNull()
            base = base.copy(weightKg = lastW ?: base.weightKg, reason = "Progression paused while your ${hurt.area.label.lowercase()} heals.")
        }
        val today = time.today().toEpochDay()
        val settings = users.settings.first()
        val r = settings.readiness.lastOrNull { it.epochDay == today }
        val withReadiness = com.blez.caloriestracker.core.domain.calc.ReadinessCalc.apply(base, r)
        return com.blez.caloriestracker.core.domain.calc.DeloadCalc.apply(withReadiness, settings, today)
    }

    /** Starts a new session with the same exercises as a past one (gym auto-detect "Start"). */
    suspend fun repeatSession(sessionId: Long): Boolean {
        if (workouts.activeNow() != null) return true
        val past = workouts.session(sessionId) ?: return false
        val catalog = exercises.all().associateBy { it.id }
        val ids = past.sets.sortedBy { it.exerciseOrder }.map { it.exerciseId }.distinct()
        if (ids.isEmpty()) return false
        start(past.session.name)
        ids.mapNotNull { catalog[it] }.forEach { addExercise(it) }
        return true
    }

    suspend fun saveReadiness(r: com.blez.caloriestracker.core.model.Readiness) {
        users.updateSettings { s -> s.copy(readiness = (s.readiness.filter { it.epochDay != r.epochDay && it.epochDay > r.epochDay - 42 } + r)) }
    }

    suspend fun addExercise(exercise: Exercise) {
        val sessionId = workouts.activeNow()?.session?.id ?: start()
        val t = target(exercise)
        workouts.addExercise(
            sessionId, exercise, sets = t.sets, weightKg = t.weightKg,
            reps = if (exercise.isTimed) null else t.reps.last,
            durationSec = if (exercise.isTimed) 60 else null,
        )
        haptics.play(HapticEvent.TAP)
    }

    /** Marks a set done: stores it, detects PRs, starts the rest timer. */
    suspend fun complete(set: LoggedSet) {
        val done = set.copy(completed = true, completedAtMs = time.nowMs())
        workouts.updateSet(done)
        val previous = workouts.recordsFor(set.exerciseId)
        val records = PrDetector.detect(done, previous, time.nowMs())
        if (records.isNotEmpty()) workouts.saveRecords(records)
        val celebrate = records.filter { PrDetector.isCelebration(it, previous) }
        if (celebrate.isNotEmpty()) {
            haptics.play(HapticEvent.LEVEL_UP)
            _prs.tryEmit(celebrate)
        } else {
            haptics.play(HapticEvent.SUCCESS)
        }
        val active = workouts.activeNow() ?: return
        val session = active.session
        // Superset: go straight to the partner exercise; the shared rest comes after the round.
        if (com.blez.caloriestracker.core.domain.calc.Supersets.isSwitch(done, active.sets)) {
            workouts.setRest(session.id, null)
            com.blez.caloriestracker.core.domain.calc.Supersets.next(active.sets)?.let { _switches.tryEmit(it.exerciseName) }
            return
        }
        workouts.setRest(session.id, time.nowMs() + session.restSeconds * 1000L)
    }

    suspend fun uncomplete(set: LoggedSet) {
        workouts.updateSet(set.copy(completed = false, completedAtMs = null))
        haptics.play(HapticEvent.TICK)
    }

    /** "Set done" from the notification: completes the next open set with its planned numbers. */
    suspend fun completeNextSet(): Boolean {
        val next = workouts.activeNow()?.sets?.let { com.blez.caloriestracker.core.domain.calc.Supersets.next(it) } ?: return false
        complete(next)
        return true
    }

    suspend fun addRest(seconds: Int) {
        val s = workouts.activeNow()?.session ?: return
        val base = maxOf(s.restEndsAtMs ?: time.nowMs(), time.nowMs())
        workouts.setRest(s.id, base + seconds * 1000L)
    }

    suspend fun skipRest() {
        val s = workouts.activeNow()?.session ?: return
        workouts.setRest(s.id, null)
    }

    suspend fun setRestLength(seconds: Int) {
        val s = workouts.activeNow()?.session ?: return
        workouts.setRest(s.id, s.restEndsAtMs, seconds)
    }

    /** Ends the workout; returns (kcal, ±range, volume). */
    suspend fun finish(): Triple<Int, Int, Double>? {
        val w = workouts.activeNow() ?: return null
        // Nothing ticked: an empty session isn't a workout (no XP, badges or streak).
        if (w.sets.none { it.completed }) { discard(); return null }
        val all = exercises.all().associateBy { it.id }
        val bodyKg = users.profile.first()?.weightKg ?: 70.0
        val seconds = (time.nowMs() - w.session.startedAtMs) / 1000
        val (kcal, range) = WorkoutCalories.estimate(w.sets, all, bodyKg, seconds)
        val volume = Volume.of(w.sets)
        workouts.finish(w.session.id, time.nowMs(), kcal, volume)
        advanceProgramIfDay(w.session.name)
        haptics.play(HapticEvent.GOAL_HIT)
        return Triple(kcal, range, volume)
    }

    /** Finishing the program's current day (matched by name) moves to the next day. */
    private suspend fun advanceProgramIfDay(sessionName: String) {
        val state = users.settings.first().program ?: return
        val program = Programs.byId(state.programId) ?: return
        if (program.days[state.nextDay % program.days.size].name != sessionName) return
        users.updateSettings { it.copy(program = state.copy(nextDay = (state.nextDay + 1) % program.days.size)) }
    }

    suspend fun discard() {
        val w = workouts.activeNow() ?: return
        workouts.discard(w.session.id)
        haptics.play(HapticEvent.WARNING)
    }

    private fun defaultName(): String {
        val h = time.now().hour
        return when (h) { in 4..11 -> "Morning workout"; in 12..16 -> "Afternoon workout"; else -> "Evening workout" }
    }
}
