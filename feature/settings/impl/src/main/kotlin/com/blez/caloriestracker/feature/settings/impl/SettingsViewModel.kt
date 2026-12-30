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
    private val voice: com.blez.caloriestracker.core.voice.VoiceOutput,
    private val backup: com.blez.caloriestracker.core.domain.repository.BackupRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    /** Backup progress/result shown in a dialog; [restoreReady] asks to restart. */
    val backupMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val restoreReady = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun exportBackup(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = "Saving backup…"
        backupMessage.value = runCatching {
            val bytes = context.contentResolver.openOutputStream(uri)?.use { backup.export(it) } ?: error("Couldn't open the file")
            "Backup saved (%.1f MB). Keep it somewhere safe, like Google Drive.".format(bytes / 1_048_576.0)
        }.getOrElse { "Backup failed: ${it.message}" }
    }

    fun importBackup(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = "Checking backup…"
        val r = runCatching { context.contentResolver.openInputStream(uri)?.use { backup.import(it) } ?: error("Couldn't open the file") }
            .getOrElse { Result.failure(it) }
        r.onSuccess { date -> backupMessage.value = null; restoreReady.value = true; restoreDate = date }
            .onFailure { backupMessage.value = "Restore failed: ${it.message}" }
    }
    var restoreDate: String = ""
        private set

    fun testVoice() = voice.speak("Set 2 of 4. 60 kilos, 8 reps. You've got this.")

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
