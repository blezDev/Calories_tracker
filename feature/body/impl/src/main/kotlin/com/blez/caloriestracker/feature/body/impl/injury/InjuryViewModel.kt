package com.blez.caloriestracker.feature.body.impl.injury

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.InjuryRepository
import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.Injury
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InjuryUiState(val open: List<Injury> = emptyList(), val history: List<Injury> = emptyList(), val today: Long = 0, val loading: Boolean = true)

@HiltViewModel
class InjuryViewModel @Inject constructor(
    private val repo: InjuryRepository,
    private val time: TimeProvider,
) : ViewModel() {
    init { viewModelScope.launch { repo.autoClose() } }

    val state: StateFlow<InjuryUiState> = repo.injuries.map { all ->
        InjuryUiState(all.filter { it.isOpen }, all.filter { !it.isOpen }, time.today().toEpochDay(), false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InjuryUiState())

    fun add(area: BodyArea, pain: Int, days: Int, notes: String) = viewModelScope.launch { repo.add(area, pain, days, notes) }
    fun checkIn(id: Long, pain: Int) = viewModelScope.launch { repo.checkIn(id, pain) }
    fun close(id: Long) = viewModelScope.launch { repo.close(id) }
    fun reopen(id: Long) = viewModelScope.launch { repo.reopen(id) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}
