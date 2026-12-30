package com.blez.caloriestracker.feature.hydration.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.WaterReminderSettings
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HydrationUiState(
    val consumedMl: Int = 0,
    val targetMl: Int = 2500,
    val glasses: Int = 0,
    val reminder: WaterReminderSettings = WaterReminderSettings(),
    val exactAlarmsAllowed: Boolean = true,
)

@HiltViewModel
class HydrationViewModel @Inject constructor(
    targets: ObserveDailyTargets,
    private val water: WaterRepository,
    private val users: UserRepository,
    private val scheduler: WaterReminderScheduler,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val today = time.today()

    val state: StateFlow<HydrationUiState> = combine(
        water.totalMlFor(today), water.glassesFor(today), targets(), users.settings,
    ) { ml, glasses, t, s ->
        HydrationUiState(ml, t.waterMl, glasses, s.waterReminder, scheduler.canScheduleExact())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HydrationUiState())

    fun add(ml: Int) = viewModelScope.launch {
        val before = state.value.consumedMl
        water.add(ml, time.now())
        haptics.play(if (before < state.value.targetMl && before + ml >= state.value.targetMl) HapticEvent.GOAL_HIT else HapticEvent.WATER)
    }

    fun undo() = viewModelScope.launch { water.removeLast(today); haptics.play(HapticEvent.TICK) }

    fun updateReminder(transform: (WaterReminderSettings) -> WaterReminderSettings) = viewModelScope.launch {
        users.updateSettings { it.copy(waterReminder = transform(it.waterReminder)) }
        scheduler.reschedule()
        haptics.play(HapticEvent.SELECT)
    }
}
