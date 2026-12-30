package com.blez.caloriestracker.feature.settings.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.AppInfo
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val profile: UserProfile? = null,
    val goal: Goal? = null,
    val targets: DailyTargets? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val users: UserRepository,
    targets: ObserveDailyTargets,
    private val haptics: HapticEngine,
    val appInfo: AppInfo,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(users.settings, users.profile, users.goal, targets()) { s, p, g, t ->
        SettingsUiState(s, p, g, t)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun update(transform: (AppSettings) -> AppSettings) = viewModelScope.launch {
        users.updateSettings(transform)
        haptics.play(HapticEvent.SELECT)
    }

    fun redoSetup(then: () -> Unit) = viewModelScope.launch {
        users.setOnboardingStep(0)
        users.setOnboardingComplete(false)
        then()
    }
}
