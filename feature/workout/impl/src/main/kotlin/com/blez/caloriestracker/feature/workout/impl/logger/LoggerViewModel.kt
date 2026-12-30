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
)

data class LoggerUiState(
    val loading: Boolean = true,
    val workout: WorkoutWithSets? = null,
    val blocks: List<ExerciseBlock> = emptyList(),
    val volumeKg: Double = 0.0,
    val doneSets: Int = 0,
    val lastCompletedSetId: Long? = null,
)

data class FinishSummary(val kcal: Int, val range: Int, val volumeKg: Double)

@HiltViewModel
class LoggerViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val manager: WorkoutSessionManager,
    val time: TimeProvider,
) : ViewModel() {
    private val targets = MutableStateFlow<Map<String, OverloadTarget>>(emptyMap())
    private val previous = MutableStateFlow<Map<String, List<LoggedSet>>>(emptyMap())
    private val catalog = MutableStateFlow<Map<String, Exercise>>(emptyMap())
    private val lastCompleted = MutableStateFlow<Long?>(null)

    private val _finished = Channel<FinishSummary?>(Channel.BUFFERED)
    /** Emits when the workout ends (summary) or is discarded (null). */
    val finished = _finished.receiveAsFlow()
    val prs = manager.prs

    val state: StateFlow<LoggerUiState> = combine(workouts.active, targets, previous, catalog, lastCompleted) { w, t, p, c, last ->
        if (w == null) return@combine LoggerUiState(loading = false)
        val blocks = w.exercises.map { (order, sets) ->
            val id = sets.first().exerciseId
            ExerciseBlock(order, c[id], sets.first().exerciseName, sets, t[id], p[id].orEmpty())
        }
        LoggerUiState(false, w, blocks, Volume.of(w.sets), w.sets.count { it.completed }, last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoggerUiState())

    init {
        viewModelScope.launch {
            catalog.value = exercises.all().associateBy { it.id }
            workouts.active.collect { w ->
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

    fun finish() = viewModelScope.launch {
        val r = manager.finish()
        _finished.send(r?.let { FinishSummary(it.first, it.second, it.third) })
    }

    fun discard() = viewModelScope.launch {
        manager.discard()
        _finished.send(null)
    }

}
