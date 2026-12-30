package com.blez.caloriestracker.feature.voice.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.VoiceContext
import com.blez.caloriestracker.core.domain.calc.VoiceIntent
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.domain.usecase.FoodDraft
import com.blez.caloriestracker.core.domain.usecase.LogFoods
import com.blez.caloriestracker.core.domain.usecase.UnderstandVoice
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.voice.VoiceOutput
import com.blez.caloriestracker.feature.voice.api.VoiceRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface VoicePhase {
    data object Listening : VoicePhase
    data class Thinking(val heard: String) : VoicePhase
    data class Food(val heard: String, val draft: FoodDraft) : VoicePhase
    data class Water(val heard: String, val ml: Int) : VoicePhase
    /** Nothing to confirm; [action] is an optional button. */
    data class Message(val heard: String?, val text: String, val action: VoiceAction? = null) : VoicePhase
}

enum class VoiceAction(val label: String) { OPEN_LOGGER("Open workout"), ASK_COACH("Ask the coach instead"), SETTINGS("Voice settings") }

sealed interface VoiceNav {
    data class Coach(val question: String) : VoiceNav
    data class Cook(val ingredients: List<String>) : VoiceNav
    data object Logger : VoiceNav
    data object Settings : VoiceNav
    data object Close : VoiceNav
}

@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val understand: UnderstandVoice,
    private val logFoods: LogFoods,
    private val water: WaterRepository,
    private val workouts: WorkoutRepository,
    private val foods: FoodRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val voice: VoiceOutput,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = runCatching { savedState.toRoute<VoiceRoute>() }.getOrNull()
    private val context = runCatching { VoiceContext.valueOf(route?.context ?: "GENERAL") }.getOrDefault(VoiceContext.GENERAL)
    private val forcedMeal = route?.meal?.let { runCatching { MealType.valueOf(it) }.getOrNull() }
    private val _phase = MutableStateFlow<VoicePhase>(VoicePhase.Listening)
    val phase: StateFlow<VoicePhase> = _phase.asStateFlow()
    private val _nav = Channel<VoiceNav>(Channel.BUFFERED)
    val nav = _nav.receiveAsFlow()
    private var lastHeard = ""

    val hint: String = when (context) {
        VoiceContext.FOOD -> "Try “2 roti, dal and a bowl of curd for lunch”"
        VoiceContext.COOK -> "Try “paneer, capsicum and onion”"
        else -> "Try “2 glasses of water”, “dal chawal for lunch” or “how much protein is left?”"
    }

    fun listenAgain() { _phase.value = VoicePhase.Listening }

    fun failed(message: String) { _phase.value = VoicePhase.Message(null, message) }

    fun heard(text: String) {
        lastHeard = text
        _phase.value = VoicePhase.Thinking(text)
        viewModelScope.launch {
            if (!users.settings.first().voiceEnabled) {
                _phase.value = VoicePhase.Message(text, "Voice is switched off.", VoiceAction.SETTINGS); return@launch
            }
            when (val intent = understand.intent(text, context)) {
                is VoiceIntent.LogFood -> {
                    val draft = understand.foodDraft(intent, text).let { d -> forcedMeal?.let { d.copy(meal = it) } ?: d }
                    _phase.value = if (draft.lines.none { it.food != null }) {
                        VoicePhase.Message(text, "I couldn't find those foods.", VoiceAction.ASK_COACH)
                    } else VoicePhase.Food(text, draft)
                }
                is VoiceIntent.LogWater -> _phase.value = VoicePhase.Water(text, intent.ml)
                is VoiceIntent.Cook -> _nav.send(VoiceNav.Cook(intent.ingredients))
                is VoiceIntent.Ask -> _nav.send(VoiceNav.Coach(intent.text))
                is VoiceIntent.LogSet, VoiceIntent.CompleteSet, VoiceIntent.NextExercise, VoiceIntent.SkipRest,
                is VoiceIntent.AddRest, is VoiceIntent.AddWeight -> {
                    val active = workouts.activeNow() != null
                    _phase.value = VoicePhase.Message(
                        text,
                        if (active) "Use the mic on the workout screen to log sets." else "No workout running. Start one, then log sets by voice.",
                        if (active) VoiceAction.OPEN_LOGGER else null,
                    )
                }
            }
        }
    }

    fun action(a: VoiceAction) = viewModelScope.launch {
        _nav.send(
            when (a) {
                VoiceAction.OPEN_LOGGER -> VoiceNav.Logger
                VoiceAction.ASK_COACH -> VoiceNav.Coach(lastHeard)
                VoiceAction.SETTINGS -> VoiceNav.Settings
            },
        )
    }

    // ---- editing the food card ----
    private fun editFood(transform: (FoodDraft) -> FoodDraft) = _phase.update { p -> if (p is VoicePhase.Food) p.copy(draft = transform(p.draft)) else p }

    fun portions(index: Int, delta: Double) = editFood { d ->
        d.copy(lines = d.lines.mapIndexed { i, l -> if (i == index) l.copy(portions = (l.portions + delta).coerceIn(0.25, 20.0)) else l })
    }

    fun swap(index: Int, food: Food) = editFood { d ->
        d.copy(lines = d.lines.mapIndexed { i, l -> if (i == index) l.copy(food = food, alternatives = listOfNotNull(l.food) + l.alternatives.filter { it.id != food.id }) else l })
    }

    fun remove(index: Int) = editFood { d -> d.copy(lines = d.lines.filterIndexed { i, _ -> i != index }) }

    fun meal(m: MealType) = editFood { it.copy(meal = m) }

    fun saveFood() = viewModelScope.launch {
        val p = _phase.value as? VoicePhase.Food ?: return@launch
        val items = LinkedHashMap<Food, Double>()
        p.draft.lines.forEach { l -> l.food?.let { items[it] = (items[it] ?: 0.0) + l.portions } }
        if (items.isEmpty()) return@launch
        logFoods(time.today(), p.draft.meal, items, time.nowMs())
        // Teach the search what this person calls things ("chapathi" → Roti).
        p.draft.lines.forEach { l -> l.food?.let { f -> if (l.said.name.lowercase() != f.name.lowercase() && l.said.name.length >= 3 && f.aliases.none { it.equals(l.said.name, true) }) runCatching { foods.addAlias(f.id, l.said.name) } } }
        haptics.play(HapticEvent.SUCCESS)
        speakIfOn("Logged ${p.draft.kcal.toInt()} calories for ${p.draft.meal.label.lowercase()}.")
        _nav.send(VoiceNav.Close)
    }

    fun saveWater() = viewModelScope.launch {
        val p = _phase.value as? VoicePhase.Water ?: return@launch
        water.add(p.ml, time.now())
        haptics.play(HapticEvent.WATER)
        speakIfOn("Added ${p.ml} millilitres of water.")
        _nav.send(VoiceNav.Close)
    }

    private suspend fun speakIfOn(text: String) {
        if (users.settings.first().coachVoice != com.blez.caloriestracker.core.model.CoachVoice.OFF) voice.speak(text)
    }
}
