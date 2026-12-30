package com.blez.caloriestracker.feature.workout.impl.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.model.WorkoutSession
import com.blez.caloriestracker.core.model.WorkoutWithSets
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

data class TrainUiState(
    val active: WorkoutWithSets? = null,
    val recent: List<WorkoutSession> = emptyList(),
    val weekSessions: Int = 0,
    val weekVolume: Double = 0.0,
    val weekKcal: Int = 0,
    val prCount: Int = 0,
)

@HiltViewModel
class TrainViewModel @Inject constructor(
    workouts: WorkoutRepository,
    private val manager: WorkoutSessionManager,
    time: TimeProvider,
) : ViewModel() {
    private val weekStart = time.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(time.zone()).toInstant().toEpochMilli()

    val state: StateFlow<TrainUiState> = combine(workouts.active, workouts.history, workouts.records) { a, h, r ->
        val week = h.filter { it.startedAtMs >= weekStart }
        TrainUiState(a, h.take(5), week.size, week.sumOf { it.volumeKg ?: 0.0 }, week.sumOf { it.kcal ?: 0 }, r.count { it.type == PrType.WEIGHT })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainUiState())

    fun start(then: () -> Unit) = viewModelScope.launch { manager.start(); then() }
}

@HiltViewModel
class HistoryViewModel @Inject constructor(workouts: WorkoutRepository) : ViewModel() {
    val sessions: StateFlow<List<WorkoutSession>> = workouts.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** PR wall: best weight / e1RM per exercise plus a timeline of every record. */
data class PrWallState(val best: List<Pair<String, List<PersonalRecord>>> = emptyList(), val timeline: List<PersonalRecord> = emptyList())

@HiltViewModel
class PrWallViewModel @Inject constructor(workouts: WorkoutRepository) : ViewModel() {
    val state: StateFlow<PrWallState> = workouts.records.map { all ->
        val shown = all.filter { it.type == PrType.WEIGHT || it.type == PrType.E1RM }
        PrWallState(
            best = shown.groupBy { it.exerciseName }.map { (name, l) ->
                name to listOfNotNull(l.filter { it.type == PrType.WEIGHT }.maxByOrNull { it.value }, l.filter { it.type == PrType.E1RM }.maxByOrNull { it.value })
            }.sortedBy { it.first },
            timeline = all.filter { it.type == PrType.WEIGHT }.sortedByDescending { it.achievedAtMs },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrWallState())
}
