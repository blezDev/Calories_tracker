package com.blez.caloriestracker.feature.home.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.DaySummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val name: String? = null,
    val summary: DaySummary? = null,
    val proteinFirst: Boolean = false,
    val glassMl: Int = 250,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeDay: ObserveDaySummary,
    users: UserRepository,
    private val water: WaterRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val injuries: com.blez.caloriestracker.core.domain.repository.InjuryRepository,
    private val workouts: com.blez.caloriestracker.core.domain.repository.WorkoutRepository,
    private val exercises: com.blez.caloriestracker.core.domain.repository.ExerciseRepository,
    muscleLoad: com.blez.caloriestracker.core.domain.usecase.ObserveMuscleLoad,
    private val startMobility: com.blez.caloriestracker.core.domain.usecase.StartMobilitySession,
    private val usersRepo: UserRepository,
) : ViewModel() {
    data class RestDay(
        val isRestDay: Boolean = false,
        val daysSinceWorkout: Int? = null,
        val recovering: List<String> = emptyList(),
        val mobility: List<com.blez.caloriestracker.core.model.Exercise> = emptyList(),
        val sleepBy: String = "",
        val wake: String = "",
        val hasActiveWorkout: Boolean = false,
    )

    private val catalog = kotlinx.coroutines.flow.flow { emit(exercises.all()) }

    val restDay: StateFlow<RestDay> = combine(users.settings, workouts.history, muscleLoad(), catalog, workouts.active) { st, h, load, all, active ->
        val today = time.today().toEpochDay()
        RestDay(
            isRestDay = st.restDayEpochDay == today,
            daysSinceWorkout = com.blez.caloriestracker.core.domain.calc.RestDayPlan.daysSince(h.firstOrNull()?.startedAtMs, time.nowMs()),
            recovering = load.recovering.map { it.label },
            mobility = com.blez.caloriestracker.core.domain.calc.RestDayPlan.mobility(all, load.recovering),
            sleepBy = "%d:%02d".format(st.sleepMinute / 60, st.sleepMinute % 60),
            wake = "%d:%02d".format(st.wakeMinute / 60, st.wakeMinute % 60),
            hasActiveWorkout = active != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RestDay())

    fun setRestDay(on: Boolean) = viewModelScope.launch {
        usersRepo.updateSettings { it.copy(restDayEpochDay = if (on) time.today().toEpochDay() else null) }
        haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.SELECT)
    }

    fun startMobility(then: () -> Unit) = viewModelScope.launch {
        val r = restDay.value
        if (r.hasActiveWorkout || startMobility(r.mobility)) then()
    }

    init { viewModelScope.launch { injuries.autoClose() } }

    /** Open injuries not yet checked in today ("How's the knee today?"). */
    val checkIns: StateFlow<List<com.blez.caloriestracker.core.model.Injury>> = injuries.injuries
        .map { all -> all.filter { it.isOpen && !it.checkedIn(time.today().toEpochDay()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun checkIn(id: Long, pain: Int) = viewModelScope.launch {
        injuries.checkIn(id, pain)
        haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.TAP)
    }

    val state: StateFlow<HomeUiState> = combine(
        observeDay(time.today()),
        users.profile,
        users.settings,
    ) { day, profile, settings ->
        HomeUiState(
            loading = false,
            name = profile?.name,
            summary = day,
            proteinFirst = settings.proteinFirst,
            glassMl = settings.waterReminder.glassMl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun addGlass() = viewModelScope.launch {
        val s = state.value
        water.add(s.glassMl, time.now())
        val target = s.summary?.targets?.waterMl ?: Int.MAX_VALUE
        val before = s.summary?.waterMl ?: 0
        haptics.play(if (before < target && before + s.glassMl >= target) HapticEvent.GOAL_HIT else HapticEvent.WATER)
    }

    fun removeGlass() = viewModelScope.launch {
        water.removeLast(time.today())
        haptics.play(HapticEvent.TICK)
    }
}
