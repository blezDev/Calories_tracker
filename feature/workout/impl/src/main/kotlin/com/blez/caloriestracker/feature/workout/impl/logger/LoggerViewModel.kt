package com.blez.caloriestracker.feature.workout.impl.logger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.Volume
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.WorkoutWithSets
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExerciseBlock(
    val order: Int,
    val exercise: Exercise?,
    val name: String,
    val sets: List<LoggedSet>,
    val target: OverloadTarget?,
    /** Previous session's sets, matched by set index, for the "Previous" column. */
    val previous: List<LoggedSet>,
    /** Open injury this lift loads (label), if any. */
    val injury: String? = null,
    /** "A1", "A2" … when part of a superset. */
    val superset: String? = null,
    /** True when it's the last exercise (nothing below to link with). */
    val isLast: Boolean = false,
    /** The exercise below is already in this superset. */
    val nextInGroup: Boolean = false,
)

data class LoggerUiState(
    val loading: Boolean = true,
    val workout: WorkoutWithSets? = null,
    val blocks: List<ExerciseBlock> = emptyList(),
    val volumeKg: Double = 0.0,
    val doneSets: Int = 0,
    val lastCompletedSetId: Long? = null,
    /** The session being raced and how we're doing against it. */
    val ghostName: String? = null,
    val ghostDateMs: Long? = null,
    val ghost: com.blez.caloriestracker.core.domain.calc.GhostDelta? = null,
)

/** "Machine busy" sheet: alternatives for the exercise at [order]. */
data class SwapOptions(val order: Int, val from: String, val options: List<Exercise>, val injury: String? = null)

data class FinishSummary(val kcal: Int, val range: Int, val volumeKg: Double)

@HiltViewModel
class LoggerViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val manager: WorkoutSessionManager,
    val time: TimeProvider,
    private val users: com.blez.caloriestracker.core.domain.repository.UserRepository,
    private val haptics: com.blez.caloriestracker.core.haptics.HapticEngine,
    private val injuryRepo: com.blez.caloriestracker.core.domain.repository.InjuryRepository,
) : ViewModel() {
    private val ghostSession = MutableStateFlow<WorkoutWithSets?>(null)
    private var ghostFor: Long? = null
    private var wasAhead = false
    val swap = MutableStateFlow<SwapOptions?>(null)
    private val _ghostPassed = Channel<Unit>(Channel.CONFLATED)
    /** Fires once when you pull ahead of the ghost. */
    val ghostPassed = _ghostPassed.receiveAsFlow()

    private val targets = MutableStateFlow<Map<String, OverloadTarget>>(emptyMap())
    private val previous = MutableStateFlow<Map<String, List<LoggedSet>>>(emptyMap())
    private val catalog = MutableStateFlow<Map<String, Exercise>>(emptyMap())
    private val lastCompleted = MutableStateFlow<Long?>(null)

    private val _finished = Channel<FinishSummary?>(Channel.BUFFERED)
    /** Emits when the workout ends (summary) or is discarded (null). */
    val finished = _finished.receiveAsFlow()
    val prs = manager.prs

    private val base = combine(workouts.active, targets, previous, catalog, lastCompleted) { w, t, p, c, last ->
        if (w == null) return@combine LoggerUiState(loading = false)
        val blocks = w.exercises.map { (order, sets) ->
            val id = sets.first().exerciseId
            ExerciseBlock(order, c[id], sets.first().exerciseName, sets, t[id], p[id].orEmpty())
        }
        val labels = com.blez.caloriestracker.core.domain.calc.Supersets.labels(w.sets)
        val lastOrder = blocks.maxOfOrNull { it.order }
        LoggerUiState(
            false, w, blocks.mapIndexed { i, b ->
                val tag = labels[b.order]
                val nextTag = blocks.getOrNull(i + 1)?.let { labels[it.order] }
                b.copy(superset = tag, isLast = b.order == lastOrder, nextInGroup = tag != null && nextTag?.first() == tag.first())
            },
            Volume.of(w.sets), w.sets.count { it.completed }, last,
        )
    }

    val state: StateFlow<LoggerUiState> = combine(base, ghostSession, injuryRepo.injuries) { s0, g, inj ->
        val open = inj.filter { it.isOpen }
        val s = s0.copy(blocks = s0.blocks.map { b ->
            b.copy(injury = b.exercise?.let { com.blez.caloriestracker.core.domain.calc.InjuryRules.affecting(it, open).firstOrNull()?.area?.label })
        })
        val w = s.workout
        if (w == null || g == null) return@combine s
        val d = com.blez.caloriestracker.core.domain.calc.GhostCalc.delta(w.sets, w.session.startedAtMs, g.sets, g.session.startedAtMs)
        val ahead = d.matchedSets > 0 && (d.reps > 0 || d.volumeKg > 0.5)
        if (ahead && !wasAhead) {
            haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.SUCCESS)
            _ghostPassed.trySend(Unit)
        }
        wasAhead = ahead
        s.copy(ghostName = g.session.name, ghostDateMs = g.session.startedAtMs, ghost = d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoggerUiState())

    init {
        viewModelScope.launch {
            catalog.value = exercises.all().associateBy { it.id }
            workouts.active.collect { w ->
                // Ghost: the last finished session with the same name, looked up once per workout.
                if (w != null && ghostFor != w.session.id) {
                    ghostFor = w.session.id
                    ghostSession.value = workouts.lastFinishedNamed(w.session.name, w.session.id)
                        ?.takeIf { g -> g.sets.any { it.completed } }
                }
                val ids = w?.sets?.map { it.exerciseId }?.distinct().orEmpty()
                val missing = ids.filter { it !in targets.value }
                missing.forEach { id ->
                    val e = catalog.value[id] ?: return@forEach
                    val t = manager.target(e)
                    val prev = workouts.recentSetsFor(id, 1).firstOrNull().orEmpty()
                    targets.update { it + (id to t) }
                    previous.update { it + (id to prev) }
                }
            }
        }
    }

    fun update(set: LoggedSet) = viewModelScope.launch { workouts.updateSet(set) }

    fun toggle(set: LoggedSet) = viewModelScope.launch {
        if (set.completed) {
            manager.uncomplete(set)
        } else {
            manager.complete(set)
            lastCompleted.value = set.id
            // Same weight next set: fill later, still-empty sets of this exercise.
            set.weightKg?.let { w ->
                state.value.workout?.sets
                    ?.filter { it.exerciseOrder == set.exerciseOrder && it.setIndex > set.setIndex && !it.completed && it.weightKg == null }
                    ?.forEach { workouts.updateSet(it.copy(weightKg = w)) }
            }
        }
    }

    fun setRir(set: LoggedSet, rir: Int) = viewModelScope.launch {
        workouts.updateSet(set.copy(rir = rir))
        lastCompleted.value = null
    }

    fun addSet(order: Int) = viewModelScope.launch { state.value.workout?.session?.id?.let { workouts.addSet(it, order) } }
    fun deleteSet(set: LoggedSet) = viewModelScope.launch { workouts.deleteSet(set.id) }
    fun removeExercise(order: Int) = viewModelScope.launch { state.value.workout?.session?.id?.let { workouts.removeExercise(it, order) } }
    fun addRest(sec: Int) = viewModelScope.launch { manager.addRest(sec) }
    fun skipRest() = viewModelScope.launch { manager.skipRest() }
    fun setRestLength(sec: Int) = viewModelScope.launch { manager.setRestLength(sec) }
    fun start() = viewModelScope.launch { manager.start() }

    fun openSwap(b: ExerciseBlock) = viewModelScope.launch {
        val e = b.exercise ?: return@launch
        val profile = users.settings.first().equipmentProfile
        val open = injuryRepo.open()
        val options = com.blez.caloriestracker.core.domain.calc.ExerciseSwap.alternatives(
            e, catalog.value.values.toList(), profile,
            avoid = { com.blez.caloriestracker.core.domain.calc.InjuryRules.affecting(it, open).isNotEmpty() },
        )
        swap.value = SwapOptions(b.order, b.name, options, b.injury)
    }

    fun closeSwap() { swap.value = null }

    /** Superset switch announcements from the session manager. */
    val switches = manager.switches

    fun linkWithNext(order: Int) = viewModelScope.launch { manager.linkWithNext(order) }
    fun unlink(order: Int) = viewModelScope.launch { manager.unlink(order) }

    fun swapTo(order: Int, e: Exercise) = viewModelScope.launch {
        val id = state.value.workout?.session?.id ?: return@launch
        val t = manager.target(e)
        workouts.swapExercise(
            id, order, e, t.weightKg,
            reps = if (e.isTimed) null else t.reps.last,
            durationSec = if (e.isTimed) 60 else null,
        )
        swap.value = null
    }

    fun finish() = viewModelScope.launch {
        val r = manager.finish()
        _finished.send(r?.let { FinishSummary(it.first, it.second, it.third) })
    }

    fun discard() = viewModelScope.launch {
        manager.discard()
        _finished.send(null)
    }

}
