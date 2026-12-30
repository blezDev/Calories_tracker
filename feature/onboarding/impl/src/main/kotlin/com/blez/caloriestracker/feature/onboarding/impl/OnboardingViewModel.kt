package com.blez.caloriestracker.feature.onboarding.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val ready: Boolean = false,
    val index: Int = 0,
    val draft: OnboardingDraft = OnboardingDraft(),
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    stepSet: Set<@JvmSuppressWildcards OnboardingStep>,
    private val users: UserRepository,
    private val scheduler: WaterReminderScheduler,
    private val haptics: HapticEngine,
) : ViewModel() {
    val steps: List<OnboardingStep> = stepSet.sortedBy { it.order }

    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state

    private val _done = Channel<Unit>(Channel.BUFFERED)
    val done = _done.receiveAsFlow()

    init {
        // Resume: rebuild the draft from whatever was saved before.
        viewModelScope.launch {
            val p = users.profile.first()
            val g = users.goal.first()
            val s = users.settings.first()
            var d = OnboardingDraft(unit = s.unitSystem, proteinFirst = s.proteinFirst, wakeMinute = s.wakeMinute, sleepMinute = s.sleepMinute, waterReminder = s.waterReminder.enabled, use24Hour = s.use24Hour)
            if (p != null) d = d.copy(
                name = p.name.orEmpty(), ageYears = p.ageYears, sex = p.sex, heightCm = p.heightCm, weightKg = p.weightKg,
                activity = p.activity, experience = p.experience, trainingDays = p.trainingDaysPerWeek, diet = p.diet,
                hasAirFryer = p.hasAirFryer, injuries = p.injuries.toSet(),
            )
            if (g != null) d = d.copy(goalType = g.type, targetKg = g.targetWeightKg, weeklyRate = g.weeklyRateKg.takeIf { it > 0 } ?: 0.5)
            val idx = users.onboardingStep.first().coerceIn(0, steps.lastIndex)
            _state.value = OnboardingUiState(ready = true, index = idx, draft = d)
        }
    }

    fun update(transform: (OnboardingDraft) -> OnboardingDraft) {
        _state.update { it.copy(draft = transform(it.draft)) }
        haptics.play(HapticEvent.TICK)
    }

    private var advancing = false

    fun next() {
        if (advancing) return
        advancing = true
        viewModelScope.launch {
            try {
                val s = _state.value
                if (!steps[s.index].isValid(s.draft)) { haptics.play(HapticEvent.ERROR); return@launch }
                persist(s.draft)
                if (s.index == steps.lastIndex) { finish(s.draft); return@launch }
                val nextIdx = s.index + 1
                users.setOnboardingStep(nextIdx)
                _state.update { it.copy(index = nextIdx) }
                haptics.play(HapticEvent.SUCCESS)
            } finally {
                advancing = false
            }
        }
    }

    fun back() {
        val s = _state.value
        if (s.index == 0) return
        _state.update { it.copy(index = s.index - 1) }
        viewModelScope.launch { users.setOnboardingStep(s.index - 1) }
        haptics.play(HapticEvent.TAP)
    }

    private suspend fun persist(d: OnboardingDraft) {
        users.saveProfile(d.profile())
        users.saveGoal(d.goal())
        users.updateSettings {
            it.copy(
                unitSystem = d.unit,
                proteinFirst = d.proteinFirst,
                wakeMinute = d.wakeMinute,
                use24Hour = d.use24Hour,
                sleepMinute = d.sleepMinute,
                waterReminder = it.waterReminder.copy(
                    enabled = d.waterReminder,
                    startMinute = (d.wakeMinute + 30).coerceAtMost(23 * 60),
                    endMinute = if (d.sleepMinute > d.wakeMinute) (d.sleepMinute - 60).coerceAtLeast(d.wakeMinute + 90) else 23 * 60 + 30,
                ),
            )
        }
    }

    private suspend fun finish(d: OnboardingDraft) {
        persist(d)
        users.setOnboardingComplete(true)
        users.setOnboardingStep(0)
        scheduler.reschedule()
        haptics.play(HapticEvent.LEVEL_UP)
        _done.send(Unit)
    }
}
