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
import kotlinx.coroutines.flow.first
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
    private val foodRepo: com.blez.caloriestracker.core.domain.repository.FoodRepository,
    private val fasting: com.blez.caloriestracker.core.domain.repository.FastingRepository,
) : ViewModel() {
    private var attached: SavedStateHandle? = null

    /**
     * Results from the label/barcode scanner and meal photo arrive on the nav entry's own SavedStateHandle,
     * which isn't the one this ViewModel was given, so the screen hands it over here.
     */
    fun attach(savedState: SavedStateHandle) {
        if (attached === savedState) return
        attached = savedState
        // A food saved by the label scanner comes back here and goes straight onto the plate.
        viewModelScope.launch {
            savedState.getStateFlow(SCANNED_FOOD_ID, 0L).collect { id ->
                if (id <= 0) return@collect
                savedState[SCANNED_FOOD_ID] = 0L
                val food = kotlinx.coroutines.withTimeoutOrNull(3_000) {
                    foodRepo.foods.first { list -> list.any { it.id == id } }.first { it.id == id }
                } ?: return@collect
                change(food, 1.0)
            }
        }
        // Dishes confirmed from a meal photo: "id:portions,…".
        viewModelScope.launch {
            savedState.getStateFlow(SNAP_FOODS, "").collect { enc ->
                if (enc.isBlank()) return@collect
                savedState[SNAP_FOODS] = ""
                val all = foodRepo.foods.first().associateBy { it.id }
                val add = enc.split(',').mapNotNull { e ->
                    val (id, p) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                    all[id.toLongOrNull()]?.let { f -> f to (p.toDoubleOrNull() ?: 1.0) }
                }
                if (add.isNotEmpty()) {
                    plate.update { cur -> cur + add.associate { (f, p) -> f to ((cur[f] ?: 0.0) + p).coerceAtMost(10.0) } }
                    haptics.play(HapticEvent.SUCCESS)
                }
            }
        }
    }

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

    /** Non-null ("12:30") while asking whether to end the running fast before logging. */
    val fastingConfirm = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Logs, but asks first if a fast is running. */
    fun requestLog() = viewModelScope.launch {
        if (plate.value.isEmpty()) return@launch
        val f = fasting.active()
        if (f == null) { log(); return@launch }
        val min = ((time.nowMs() - f.startMs) / 60_000).coerceAtLeast(0)
        fastingConfirm.value = "%d:%02d h".format(min / 60, min % 60)
        haptics.play(HapticEvent.WARNING)
    }

    fun cancelLog() { fastingConfirm.value = null }

    fun endFastAndLog() = viewModelScope.launch {
        fastingConfirm.value = null
        fasting.active()?.let { fasting.end(it.id, time.nowMs()) }
        log()
    }

    fun log() = viewModelScope.launch {
        val p = plate.value
        if (p.isEmpty()) return@launch
        logFoods(time.today(), mealType.value, p, time.nowMs())
        haptics.play(HapticEvent.SUCCESS)
        plate.value = emptyMap()
        _events.send(Unit)
    }

    companion object { const val SCANNED_FOOD_ID = "scannedFoodId"; const val SNAP_FOODS = "snapFoods" }

    private fun guessMeal(t: LocalTime): MealType = when (t.hour) {
        in 4..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 19..23 -> MealType.DINNER
        else -> MealType.SNACK
    }
}
