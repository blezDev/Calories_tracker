package com.blez.caloriestracker.feature.food.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.DaySummary
import com.blez.caloriestracker.core.model.MealEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FoodLogViewModel @Inject constructor(
    observeDay: ObserveDaySummary,
    time: TimeProvider,
    private val meals: MealRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    val day: StateFlow<DaySummary?> = observeDay(time.today())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var lastRemoved: MealEntry? = null

    fun remove(entry: MealEntry) = viewModelScope.launch {
        lastRemoved = entry
        meals.remove(entry.id)
        haptics.play(HapticEvent.WARNING)
    }

    fun undo() = viewModelScope.launch {
        lastRemoved?.let { meals.add(listOf(it)) }
        lastRemoved = null
        haptics.play(HapticEvent.TAP)
    }
}
