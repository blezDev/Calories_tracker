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
) : ViewModel() {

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
