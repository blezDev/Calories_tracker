package com.blez.caloriestracker.feature.grooming.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.domain.calc.GroomTip
import com.blez.caloriestracker.core.domain.calc.GroomingCatalog
import com.blez.caloriestracker.core.domain.calc.RoutineStep
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.FaceScan
import com.blez.caloriestracker.core.model.FaceShape
import com.blez.caloriestracker.core.model.GroomingData
import com.blez.caloriestracker.core.model.GroomingProfile
import com.blez.caloriestracker.core.model.Sex
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class GroomingUiState(
    val loading: Boolean = true,
    val data: GroomingData = GroomingData(),
    val sex: Sex = Sex.MALE,
    val scan: FaceScan? = null,
    val hair: List<GroomTip> = emptyList(),
    val beard: List<GroomTip> = emptyList(),
    /** Steps unlocked at the current level. */
    val routine: List<RoutineStep> = emptyList(),
    val lockedCount: Int = 0,
    val level: Int = 1,
    val daysToNext: Int = 0,
    val streak: Int = 0,
    val today: Set<String> = emptySet(),
    val rescanInDays: Int = 0,
)

@HiltViewModel
class GroomingViewModel @Inject constructor(
    private val store: GroomingStore,
    users: UserRepository,
    private val haptics: HapticEngine,
) : ViewModel() {

    val state: StateFlow<GroomingUiState> = combine(store.data, users.profile) { d, profile ->
        val sex = profile?.sex ?: Sex.MALE
        val scan = d.latest
        val all = GroomingCatalog.routine(d.profile, sex)
        val base = all.filter { it.level == 1 }.map { it.id }.toSet()
        val completeDays = d.done.count { (_, ids) -> ids.containsAll(base) }
        val level = GroomingCatalog.level(completeDays)
        val unlocked = all.filter { it.level <= level }
        val todayKey = LocalDate.now().toString()
        var streak = 0
        var day = LocalDate.now()
        if (d.done[todayKey]?.containsAll(base) != true) day = day.minusDays(1)
        while (d.done[day.toString()]?.containsAll(base) == true) { streak++; day = day.minusDays(1) }
        GroomingUiState(
            loading = false, data = d, sex = sex, scan = scan,
            hair = scan?.let { GroomingCatalog.hairstyles(it.shape, d.profile, sex) }.orEmpty(),
            beard = scan?.let { GroomingCatalog.beardStyles(it.shape, d.profile, sex) }.orEmpty(),
            routine = unlocked, lockedCount = all.size - unlocked.size, level = level,
            daysToNext = if (level >= 4 || unlocked.size == all.size) 0 else 5 - completeDays % 5,
            streak = streak, today = d.done[todayKey].orEmpty().toSet(),
            rescanInDays = scan?.let { (30 - TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it.atMs)).toInt().coerceAtLeast(0) } ?: 0,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroomingUiState())

    fun toggleStep(id: String) = viewModelScope.launch {
        val key = LocalDate.now().toString()
        var nowDone = false
        store.update { d ->
            val cur = d.done[key].orEmpty()
            nowDone = id !in cur
            val next = if (nowDone) cur + id else cur - id
            // Keep ~90 days of ticks.
            val cutoff = LocalDate.now().minusDays(90).toString()
            d.copy(done = (d.done + (key to next)).filterKeys { it >= cutoff })
        }
        haptics.play(if (nowDone) HapticEvent.SELECT else HapticEvent.TAP)
    }

    /** You know your face best: pick a different shape. */
    fun setShape(shape: FaceShape) = viewModelScope.launch {
        store.update { d ->
            val latest = d.latest ?: return@update d
            d.copy(scans = d.scans.map { if (it.atMs == latest.atMs) it.copy(shape = shape) else it })
        }
    }

    fun wipe() = viewModelScope.launch { store.wipe() }
}

@HiltViewModel
class GroomQuizViewModel @Inject constructor(
    private val store: GroomingStore,
    users: UserRepository,
) : ViewModel() {
    val draft = MutableStateFlow(store.data.value.profile)
    val sex: StateFlow<Sex> = combine(users.profile, MutableStateFlow(Unit)) { p, _ -> p?.sex ?: Sex.MALE }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Sex.MALE)

    init {
        // The store may still be loading on a cold start.
        viewModelScope.launch { store.data.collect { d -> if (draft.value == GroomingProfile()) draft.value = d.profile } }
    }

    fun edit(transform: (GroomingProfile) -> GroomingProfile) = draft.update(transform)

    fun save(then: () -> Unit) = viewModelScope.launch {
        store.update { it.copy(profile = draft.value) }
        then()
    }
}
