package com.blez.caloriestracker.feature.body.impl.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.PhotoSeries
import com.blez.caloriestracker.feature.body.api.PhotosRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class PhotosUiState(
    val series: PhotoSeries = PhotoSeries.FACE,
    val counts: Map<PhotoSeries, Int> = emptyMap(),
    /** Newest first. */
    val photos: List<BodyPhoto> = emptyList(),
    /** "About a month ago" and the newest, when there are at least two photos. */
    val then: BodyPhoto? = null,
    val now: BodyPhoto? = null,
    val loading: Boolean = true,
)

@HiltViewModel
class PhotosViewModel @Inject constructor(savedState: SavedStateHandle, repo: BodyPhotoRepository) : ViewModel() {
    private val series = MutableStateFlow(
        runCatching { PhotoSeries.valueOf(savedState.toRoute<PhotosRoute>().series) }.getOrDefault(PhotoSeries.FACE),
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = combine(series, repo.counts, series.flatMapLatest { repo.photos(it) }) { s, counts, list ->
        val now = list.firstOrNull()
        // The photo closest to 30 days before the newest one; with a short history, the oldest.
        val then = now?.let { n ->
            val target = n.date.minusDays(30)
            list.drop(1).minByOrNull { kotlin.math.abs(it.date.toEpochDay() - target.toEpochDay()) }
        }
        PhotosUiState(s, counts, list.filter { it.series == s }, then, now, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotosUiState())

    fun select(s: PhotoSeries) { series.value = s }
}
