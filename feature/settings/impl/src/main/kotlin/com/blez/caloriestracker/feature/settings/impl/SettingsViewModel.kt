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
import kotlinx.coroutines.flow.first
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
    private val exporter: DataExporter,
    private val meals: com.blez.caloriestracker.core.domain.repository.MealRepository,
    private val water: com.blez.caloriestracker.core.domain.repository.WaterRepository,
    private val plateau: com.blez.caloriestracker.core.domain.usecase.PlateauExplainer,
) : ViewModel() {
    fun exportCsv(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = "Exporting…"
        backupMessage.value = runCatching {
            val rows = context.contentResolver.openOutputStream(uri)?.use { exporter.exportCsv(it) } ?: error("Couldn't open the file")
            "Exported $rows rows (meals, workouts, weight, water) as CSV in a zip."
        }.getOrElse { "Export failed: ${it.message}" }
    }

    fun exportPdf(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = "Making the summary…"
        backupMessage.value = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { exporter.exportPdf(it) } ?: error("Couldn't open the file")
            "Summary saved: the last 30 days on one page. Share it with your trainer."
        }.getOrElse { "Export failed: ${it.message}" }
    }

    /** What "Undo last log" would remove, for the confirm dialog. */
    suspend fun lastLog(): String? {
        val today = java.time.LocalDate.now()
        val entries = meals.entriesFor(today).first()
        val meal = entries.maxByOrNull { it.loggedAtEpochMs }?.let { last -> entries.filter { it.loggedAtEpochMs == last.loggedAtEpochMs } }
        val glass = water.lastLogAt()?.takeIf { it.toLocalDate() == today }
        val glassMs = glass?.atZone(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        return when {
            meal != null && (glassMs == null || meal.first().loggedAtEpochMs >= glassMs) ->
                meal.first().foodName + if (meal.size > 1) " + ${meal.size - 1} more" else ""
            glass != null -> "a glass of water"
            else -> null
        }
    }

    fun undoLast() = viewModelScope.launch {
        val today = java.time.LocalDate.now()
        val entries = meals.entriesFor(today).first()
        val meal = entries.maxByOrNull { it.loggedAtEpochMs }?.let { last -> entries.filter { it.loggedAtEpochMs == last.loggedAtEpochMs } }
        val glassMs = water.lastLogAt()?.takeIf { it.toLocalDate() == today }?.atZone(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        if (meal != null && (glassMs == null || meal.first().loggedAtEpochMs >= glassMs)) meal.forEach { meals.remove(it.id) }
        else if (glassMs != null) water.removeLast(today)
        haptics.play(HapticEvent.SUCCESS)
    }

    /** Removes today's meals and water (workouts stay: delete those in History). */
    fun clearToday() = viewModelScope.launch {
        val today = java.time.LocalDate.now()
        meals.entriesFor(today).first().forEach { meals.remove(it.id) }
        var guard = 0
        while (water.totalMlOn(today) > 0 && guard++ < 200) water.removeLast(today)
        haptics.play(HapticEvent.SUCCESS)
    }

    fun plateauSample() = plateau.sample()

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
