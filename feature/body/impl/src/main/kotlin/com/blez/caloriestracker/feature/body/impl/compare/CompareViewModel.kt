package com.blez.caloriestracker.feature.body.impl.compare

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.PhotoSeries
import com.blez.caloriestracker.feature.body.api.PhotoCompareRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CompareUiState(
    val series: PhotoSeries,
    /** Oldest first. */
    val photos: List<BodyPhoto> = emptyList(),
    val before: BodyPhoto? = null,
    val after: BodyPhoto? = null,
    val align: Boolean = true,
    val loading: Boolean = true,
)

@HiltViewModel
class CompareViewModel @Inject constructor(savedState: SavedStateHandle, private val repo: BodyPhotoRepository) : ViewModel() {
    private val route = savedState.toRoute<PhotoCompareRoute>()
    val state = MutableStateFlow(CompareUiState(runCatching { PhotoSeries.valueOf(route.series) }.getOrDefault(PhotoSeries.FACE)))

    init { reload(route.beforeId, route.afterId) }

    private fun reload(beforeId: Long, afterId: Long) = viewModelScope.launch {
        val list = repo.oldestFirst(state.value.series)
        state.update {
            it.copy(
                photos = list,
                before = list.firstOrNull { p -> p.id == beforeId } ?: list.firstOrNull(),
                after = list.firstOrNull { p -> p.id == afterId } ?: list.lastOrNull(),
                loading = false,
            )
        }
    }

    fun pickBefore(p: BodyPhoto) = state.update { it.copy(before = p) }
    fun pickAfter(p: BodyPhoto) = state.update { it.copy(after = p) }
    fun toggleAlign() = state.update { it.copy(align = !it.align) }

    fun delete(p: BodyPhoto) = viewModelScope.launch {
        repo.delete(p)
        val s = state.value
        reload(s.before?.id?.takeIf { it != p.id } ?: 0, s.after?.id?.takeIf { it != p.id } ?: 0)
    }
}
