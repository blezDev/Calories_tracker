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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FoodLogViewModel @Inject constructor(
    observeDay: ObserveDaySummary,
    private val meals: MealRepository,
    private val haptics: HapticEngine,
    private val time: TimeProvider,
) : ViewModel() {
    /** Yesterday's meals per type, for "Same as yesterday". */
    val yesterday: StateFlow<Map<com.blez.caloriestracker.core.model.MealType, List<MealEntry>>> =
        meals.entriesFor(time.today().minusDays(1)).map { l -> l.groupBy { it.mealType } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private var lastCopied: List<Long> = emptyList()

    /** Copies yesterday's [type] into today; returns how many foods. */
    fun copyYesterday(type: com.blez.caloriestracker.core.model.MealType) = viewModelScope.launch {
        val src = yesterday.value[type].orEmpty()
        if (src.isEmpty()) return@launch
        val now = time.nowMs()
        val before = meals.entriesFor(time.today()).first().map { it.id }.toSet()
        meals.add(src.map { it.copy(id = 0, date = time.today(), loggedAtEpochMs = now) })
        lastCopied = meals.entriesFor(time.today()).first().map { it.id }.filter { it !in before }
        haptics.play(HapticEvent.SUCCESS)
    }

    fun undoCopy() = viewModelScope.launch {
        lastCopied.forEach { meals.remove(it) }
        lastCopied = emptyList()
        haptics.play(HapticEvent.TAP)
    }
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
