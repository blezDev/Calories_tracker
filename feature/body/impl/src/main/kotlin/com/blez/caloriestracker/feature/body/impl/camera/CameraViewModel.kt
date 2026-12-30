package com.blez.caloriestracker.feature.body.impl.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.EyePair
import com.blez.caloriestracker.core.model.PhotoSeries
import com.blez.caloriestracker.feature.body.api.PhotoCameraRoute
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.max

data class CameraUiState(
    val series: PhotoSeries,
    val frontLens: Boolean,
    val ghost: BodyPhoto? = null,
    val showGhost: Boolean = true,
    val timerSeconds: Int = 3,
    val countdown: Int? = null,
    val hint: FrameHint? = null,
    val saving: Boolean = false,
)

@HiltViewModel
class CameraViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val photos: BodyPhotoRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val series = runCatching { PhotoSeries.valueOf(savedState.toRoute<PhotoCameraRoute>().series) }.getOrDefault(PhotoSeries.FACE)
    val state = MutableStateFlow(CameraUiState(series, frontLens = series.frontCamera))
    private val _saved = Channel<Unit>(Channel.BUFFERED)
    val saved = _saved.receiveAsFlow()

    init {
        viewModelScope.launch { state.update { it.copy(ghost = photos.latest(series)) } }
    }

    fun flip() = state.update { it.copy(frontLens = !it.frontLens) }
    fun toggleGhost() = state.update { it.copy(showGhost = !it.showGhost) }
    fun cycleTimer() = state.update { it.copy(timerSeconds = when (it.timerSeconds) { 0 -> 3; 3 -> 10; else -> 0 }) }
    fun setHint(h: FrameHint?) = state.update { if (it.hint == h) it else it.copy(hint = h) }
    fun setCountdown(n: Int?) {
        state.update { it.copy(countdown = n) }
        if (n != null) haptics.play(HapticEvent.TICK)
    }
    fun captureStarted() = state.update { it.copy(saving = true, countdown = null) }
    fun captureFailed() = state.update { it.copy(saving = false) }

    /** Upright (and mirrored like the preview for the front lens), scaled down, eyes found, then saved privately. */
    fun process(raw: Bitmap, rotationDegrees: Int, mirror: Boolean) {
        viewModelScope.launch {
            val photo = withContext(Dispatchers.Default) {
                val m = Matrix().apply {
                    postRotate(rotationDegrees.toFloat())
                    if (mirror) postScale(-1f, 1f)
                }
                val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                val scale = MAX_SIDE.toFloat() / max(upright.width, upright.height)
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(upright, (upright.width * scale).toInt(), (upright.height * scale).toInt(), true) else upright
                val eyes = findEyes(bmp)
                val jpeg = ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it); it.toByteArray() }
                photos.save(series, jpeg, bmp.width, bmp.height, eyes)
            }
            haptics.play(HapticEvent.SUCCESS)
            state.update { it.copy(saving = false, ghost = photo) }
            _saved.send(Unit)
        }
    }

    /** Eye landmarks for auto-align; any face in the frame works, not just face selfies (mirror shots too). */
    private suspend fun findEyes(bmp: Bitmap): EyePair? {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build(),
        )
        return try {
            suspendCancellableCoroutine { cont ->
                detector.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { faces ->
                        val f = faces.maxByOrNull { it.boundingBox.width() }
                        val l = f?.getLandmark(FaceLandmark.LEFT_EYE)?.position
                        val r = f?.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                        cont.resume(if (l != null && r != null) EyePair(l.x, l.y, r.x, r.y) else null)
                    }
                    .addOnFailureListener { cont.resume(null) }
            }
        } finally {
            detector.close()
        }
    }

    private companion object { const val MAX_SIDE = 1600 }
}
