package com.blez.caloriestracker.feature.food.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.usecase.LogFoods
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.domain.usecase.SearchFoods
import com.blez.caloriestracker.core.domain.usecase.totalMacros
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.DaySummary
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.Macros
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.feature.food.api.ThaliRoute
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
import java.time.LocalTime
import javax.inject.Inject

data class ThaliUiState(
    val query: String = "",
    val results: List<Food> = emptyList(),
    val plate: Map<Food, Double> = emptyMap(),
    val mealType: MealType = MealType.LUNCH,
    val day: DaySummary? = null,
) {
    val total: Macros get() = plate.totalMacros()
    val itemCount: Int get() = plate.count { it.value > 0 }
}

@HiltViewModel
class ThaliViewModel @Inject constructor(
    savedState: SavedStateHandle,
    searchFoods: SearchFoods,
    observeDay: ObserveDaySummary,
    private val logFoods: LogFoods,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val route = savedState.toRoute<ThaliRoute>()
    private val query = MutableStateFlow("")
    private val plate = MutableStateFlow<Map<Food, Double>>(emptyMap())
    private val mealType = MutableStateFlow(
        route.mealType?.let { runCatching { MealType.valueOf(it) }.getOrNull() } ?: guessMeal(LocalTime.now()),
    )
    private val _events = Channel<Unit>(Channel.BUFFERED)
    /** Emits once the plate is logged, so the screen can close. */
    val logged = _events.receiveAsFlow()

    val state: StateFlow<ThaliUiState> = combine(
        query, searchFoods(query), plate, mealType, observeDay(time.today()),
    ) { q, results, p, m, day -> ThaliUiState(q, results, p, m, day) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThaliUiState(mealType = mealType.value))

    fun onQuery(q: String) { query.value = q }
    fun onMealType(m: MealType) { mealType.value = m; haptics.play(HapticEvent.SELECT) }

    /** Half-portion steps for curd/rice style items would be nice later; whole portions keep M1 simple. */
    fun change(food: Food, delta: Double) {
        plate.update { current ->
            val next = ((current[food] ?: 0.0) + delta).coerceIn(0.0, 10.0)
            if (next == 0.0) current - food else current + (food to next)
        }
        haptics.play(HapticEvent.TICK)
    }

    fun clear() { plate.value = emptyMap(); haptics.play(HapticEvent.TAP) }

    fun log() = viewModelScope.launch {
        val p = plate.value
        if (p.isEmpty()) return@launch
        logFoods(time.today(), mealType.value, p, time.nowMs())
        haptics.play(HapticEvent.SUCCESS)
        plate.value = emptyMap()
        _events.send(Unit)
    }

    private fun guessMeal(t: LocalTime): MealType = when (t.hour) {
        in 4..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 19..23 -> MealType.DINNER
        else -> MealType.SNACK
    }
}
