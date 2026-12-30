package com.blez.caloriestracker.feature.workout.impl.tools

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.CardioCalories
import com.blez.caloriestracker.core.domain.calc.PlateCalculator
import com.blez.caloriestracker.core.domain.calc.Programs
import com.blez.caloriestracker.core.domain.calc.WarmupCalculator
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import kotlinx.coroutines.flow.flow
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.CardioType
import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Program
import com.blez.caloriestracker.core.model.ProgramState
import com.blez.caloriestracker.core.model.TrainingExperience
import com.blez.caloriestracker.feature.workout.api.PlatesRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------- Programs ----------

data class ProgramsUiState(
    val equipment: EquipmentProfile = EquipmentProfile.COMMERCIAL_GYM,
    val recommended: Program? = null,
    val programs: List<Program> = Programs.all,
    val following: ProgramState? = null,
    val names: Map<String, String> = emptyMap(),
)

@HiltViewModel
class ProgramsViewModel @Inject constructor(private val users: UserRepository, exercises: ExerciseRepository) : ViewModel() {
    private val names = flow { emit(exercises.all().associate { it.id to it.name }) }

    val state: StateFlow<ProgramsUiState> = combine(users.settings, users.profile, names) { s, p, n ->
        ProgramsUiState(
            equipment = s.equipmentProfile,
            recommended = Programs.recommend(s.equipmentProfile, p?.experience ?: TrainingExperience.BEGINNER, p?.trainingDaysPerWeek ?: 3),
            programs = Programs.all.sortedBy { if (it.equipment == s.equipmentProfile) 0 else 1 },
            following = s.program,
            names = n,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramsUiState())

    fun setEquipment(e: EquipmentProfile) = viewModelScope.launch { users.updateSettings { it.copy(equipmentProfile = e) } }
    fun follow(p: Program) = viewModelScope.launch { users.updateSettings { it.copy(program = ProgramState(p.id, 0)) } }
    fun stop() = viewModelScope.launch { users.updateSettings { it.copy(program = null) } }
}

// ---------- Plates + warm-up ----------

data class PlatesUiState(
    val targetKg: Double,
    val barKg: Double = 20.0,
    val perSide: List<Double> = emptyList(),
    /** Total kg short of the target (smallest plate pair is 2.5 kg). */
    val leftover: Double = 0.0,
    val warmups: List<WarmupCalculator.WarmupSet> = emptyList(),
)

@HiltViewModel
class PlatesViewModel @Inject constructor(savedState: SavedStateHandle) : ViewModel() {
    private val _state = MutableStateFlow(calc(savedState.toRoute<PlatesRoute>().weightKg, 20.0))
    val state: StateFlow<PlatesUiState> = _state

    fun setTarget(kg: Double) { _state.value = calc(kg.coerceIn(0.0, 500.0), _state.value.barKg) }
    fun setBar(kg: Double) { _state.value = calc(_state.value.targetKg, kg) }

    private fun calc(target: Double, bar: Double): PlatesUiState {
        val (plates, loaded) = PlateCalculator.perSide(target, bar)
        val missing = (target - loaded).coerceAtLeast(0.0) // total kg the plate set can't make
        return PlatesUiState(target, bar, plates, missing, if (target > bar) WarmupCalculator.sets(target, bar) else emptyList())
    }
}

// ---------- HIIT timer ----------

enum class HiitPhase(val label: String) { READY("Get ready"), WORK("Work"), REST("Rest"), DONE("Done") }

data class HiitUiState(
    val workSec: Int = 30,
    val restSec: Int = 15,
    val rounds: Int = 8,
    val running: Boolean = false,
    val phase: HiitPhase = HiitPhase.READY,
    val round: Int = 0,
    val remainingSec: Int = 0,
    val phaseTotalSec: Int = 1,
    val savedKcal: Int? = null,
)

@HiltViewModel
class HiitViewModel @Inject constructor(
    private val haptics: HapticEngine,
    private val workouts: WorkoutRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(HiitUiState())
    val state: StateFlow<HiitUiState> = _state
    private var job: Job? = null
    private var startedAtMs = 0L

    fun setWork(v: Int) = _state.update { it.copy(workSec = v.coerceIn(5, 300)) }
    fun setRest(v: Int) = _state.update { it.copy(restSec = v.coerceIn(0, 300)) }
    fun setRounds(v: Int) = _state.update { it.copy(rounds = v.coerceIn(1, 50)) }

    fun start() {
        if (job?.isActive == true) return
        startedAtMs = time.nowMs()
        _state.update { it.copy(running = true, savedKcal = null) }
        job = viewModelScope.launch {
            val s = _state.value
            runPhase(HiitPhase.READY, 0, 5)
            for (r in 1..s.rounds) {
                runPhase(HiitPhase.WORK, r, s.workSec)
                if (r < s.rounds && s.restSec > 0) runPhase(HiitPhase.REST, r, s.restSec)
            }
            haptics.play(HapticEvent.GOAL_HIT)
            _state.update { it.copy(running = false, phase = HiitPhase.DONE, remainingSec = 0) }
            save(s.rounds * s.workSec + (s.rounds - 1) * s.restSec)
        }
    }

    fun stop() {
        job?.cancel()
        val doneSec = ((time.nowMs() - startedAtMs) / 1000).toInt()
        _state.update { it.copy(running = false, phase = HiitPhase.READY, round = 0) }
        if (doneSec >= 60) viewModelScope.launch { save(doneSec) }
    }

    /** Ticks on the monotonic clock so pauses in rendering don't drift the timer; buzzes for the last 3 seconds. */
    private suspend fun runPhase(phase: HiitPhase, round: Int, seconds: Int) {
        haptics.play(if (phase == HiitPhase.WORK) HapticEvent.LEVEL_UP else HapticEvent.SELECT)
        val end = SystemClock.elapsedRealtime() + seconds * 1000L
        var lastShown = -1
        while (true) {
            val left = ((end - SystemClock.elapsedRealtime() + 999) / 1000).toInt()
            if (left <= 0) break
            if (left != lastShown) {
                _state.update { it.copy(phase = phase, round = round, remainingSec = left, phaseTotalSec = seconds) }
                if (left <= 3) haptics.play(HapticEvent.TICK)
                lastShown = left
            }
            delay(100)
        }
    }

    private suspend fun save(seconds: Int) {
        val minutes = (seconds + 30) / 60
        if (minutes < 1) return
        val kg = users.profile.first()?.weightKg ?: 70.0
        val kcal = CardioCalories.estimate(CardioType.HIIT, minutes, kg)
        workouts.logCardio(CardioType.HIIT, minutes, null, kcal, time.nowMs())
        _state.update { it.copy(savedKcal = kcal) }
    }
}
