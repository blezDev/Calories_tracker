package com.blez.caloriestracker.feature.progress.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.calc.GameState
import com.blez.caloriestracker.core.domain.calc.Gamification
import com.blez.caloriestracker.core.domain.calc.WeeklyReport
import com.blez.caloriestracker.core.domain.calc.WeeklyReports
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.feature.progress.api.WeeklyReportRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** One-tap share XP, at most once a day so it isn't spammy. */
internal suspend fun UserRepository.awardShareXp() = updateSettings { s ->
    val key = LocalDate.now().toString() + ":share"
    if (s.bonusXp.containsKey(key)) s else s.copy(bonusXp = (s.bonusXp + (key to 10)).entries.toList().takeLast(400).associate { it.key to it.value })
}

@HiltViewModel
internal class ProgressViewModel @Inject constructor(
    game: ObserveGame,
    private val users: UserRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    val state: StateFlow<GameState?> = game().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val name: StateFlow<String?> = users.profile.map { p -> p?.name?.trim()?.split(" ")?.firstOrNull { it.length > 1 } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setStack(ids: List<String>?) = viewModelScope.launch { users.updateSettings { it.copy(habitStack = ids?.takeIf { l -> l.size >= 2 }) } }

    /** Back to level 1 for a Prestige star; lifetime XP, badges and cards stay. */
    fun prestige() = viewModelScope.launch {
        val s = state.value ?: return@launch
        if (!s.canPrestige) return@launch
        val used = Gamification.xpForLevel(Gamification.MAX_LEVEL)
        users.updateSettings { it.copy(prestigeOffsets = it.prestigeOffsets + used, seenLevel = 1) }
        haptics.play(HapticEvent.LEVEL_UP)
    }

    fun shared() = viewModelScope.launch { users.awardShareXp() }
}

@HiltViewModel
internal class WeeklyReportViewModel @Inject constructor(
    saved: SavedStateHandle,
    game: ObserveGame,
    private val users: UserRepository,
    weights: WeightRepository,
    targets: ObserveDailyTargets,
    private val meals: MealRepository,
) : ViewModel() {
    private val route = saved.toRoute<WeeklyReportRoute>()
    /** The requested week, or the last finished one (this week until Sunday evening counts as in progress). */
    val weekStart: LocalDate = if (route.weekStartEpochDay >= 0) LocalDate.ofEpochDay(route.weekStartEpochDay) else lastReportWeek()

    val report: StateFlow<WeeklyReport?> = combine(game(), weights.weighIns, users.profile, targets()) { g, w, p, t ->
        val top = meals.topFoods(weekStart, weekStart.plusDays(6), 3)
        WeeklyReports.build(weekStart, g.days, t, p?.trainingDaysPerWeek ?: 3, w, top, g.streak)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Recent weeks with any activity, newest first, for the history list. */
    val history: StateFlow<List<LocalDate>> = game().map { g ->
        val starts = g.days.keys.map { Gamification.weekStart(it) }.distinct().sortedDescending()
        starts.filter { it.isBefore(Gamification.weekStart(LocalDate.now())) || LocalDate.now().dayOfWeek.value == 7 }.take(12)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun shared() = viewModelScope.launch { users.awardShareXp() }

    companion object {
        fun lastReportWeek(today: LocalDate = LocalDate.now()): LocalDate {
            val thisWeek = Gamification.weekStart(today)
            return if (today.dayOfWeek.value == 7) thisWeek else thisWeek.minusDays(7)
        }
    }
}
