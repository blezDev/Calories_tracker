package com.blez.caloriestracker.feature.body.impl.timelapse

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.PhotoSeries
import com.blez.caloriestracker.feature.body.api.TimelapseRoute
import com.blez.caloriestracker.feature.body.impl.drawAligned
import com.blez.caloriestracker.feature.body.impl.kg
import com.blez.caloriestracker.feature.body.impl.long
import com.blez.caloriestracker.feature.body.impl.loadPhotoBitmap
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume

data class TimelapseUiState(
    val series: PhotoSeries,
    val count: Int = 0,
    val secondsPerPhoto: Float = 0.4f,
    val captions: Boolean = true,
    val align: Boolean = true,
    /** 0..1 while building; null when idle. */
    val progress: Float? = null,
    val video: File? = null,
    val error: String? = null,
    val savedToMovies: Boolean = false,
)

/** Builds an MP4 of a photo series on the phone: aligned frames with date and weight, encoded by Media3 Transformer. */
@OptIn(UnstableApi::class)
@HiltViewModel
class TimelapseViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: BodyPhotoRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val series = runCatching { PhotoSeries.valueOf(savedState.toRoute<TimelapseRoute>().series) }.getOrDefault(PhotoSeries.FACE)
    val state = MutableStateFlow(TimelapseUiState(series))
    private var photos: List<BodyPhoto> = emptyList()

    init {
        viewModelScope.launch {
            photos = repo.oldestFirst(series)
            state.update { it.copy(count = photos.size) }
        }
    }

    fun setSpeed(sec: Float) = state.update { it.copy(secondsPerPhoto = sec, video = null, savedToMovies = false) }
    fun toggleCaptions() = state.update { it.copy(captions = !it.captions, video = null, savedToMovies = false) }
    fun toggleAlign() = state.update { it.copy(align = !it.align, video = null, savedToMovies = false) }

    fun build() {
        if (state.value.progress != null || photos.size < 2) return
        viewModelScope.launch {
            state.update { it.copy(progress = 0f, error = null, video = null, savedToMovies = false) }
            val dir = File(context.cacheDir, "timelapse").apply { deleteRecursively(); mkdirs() }
            val s = state.value
            val frames = withContext(Dispatchers.Default) {
                photos.mapIndexedNotNull { i, p ->
                    val f = renderFrame(p, File(dir, "f%04d.jpg".format(i)), s.captions, s.align)
                    state.update { it.copy(progress = 0.4f * (i + 1) / photos.size) }
                    f
                }
            }
            val out = File(dir, "gym-buddy-${series.name.lowercase()}.mp4")
            val result = encode(frames, out, (s.secondsPerPhoto * 1000).toLong())
            frames.forEach { it.delete() }
            state.update {
                if (result == null) it.copy(progress = null, video = out) else it.copy(progress = null, error = result)
            }
        }
    }

    /** Copies the video to Movies/Gym Buddy so it shows in the gallery (Android 10+). */
    fun saveToMovies() {
        val video = state.value.video ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        viewModelScope.launch(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "gym-buddy-${series.name.lowercase()}-${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Gym Buddy")
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            val ok = uri != null && runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { o -> video.inputStream().use { it.copyTo(o) } }
            }.isSuccess
            state.update { if (ok) it.copy(savedToMovies = true) else it.copy(error = "Couldn't save to Movies") }
        }
    }

    private fun renderFrame(p: BodyPhoto, out: File, captions: Boolean, align: Boolean): File? {
        val src = loadPhotoBitmap(p.path, 1200) ?: return null
        val frame = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.BLACK)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(W.toFloat(), H.toFloat())) {
            drawAligned(p, src, align)
        }
        if (captions) {
            val text = p.date.long() + (p.weightKg?.let { " · ${kg(it)} kg" } ?: "")
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 34f; typeface = Typeface.DEFAULT_BOLD }
            val bg = Paint().apply { color = Color.argb(140, 0, 0, 0) }
            val tw = paint.measureText(text)
            canvas.drawRoundRect(24f, H - 92f, 24f + tw + 32f, H - 32f, 16f, 16f, bg)
            canvas.drawText(text, 40f, H - 50f, paint)
        }
        out.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        src.recycle(); frame.recycle()
        return out
    }

    /** Returns null on success, else a message. Transformer must run on a thread with a Looper, so Main. */
    private suspend fun encode(frames: List<File>, out: File, msPerPhoto: Long): String? = withContext(Dispatchers.Main) {
        if (frames.size < 2) return@withContext "Not enough photos could be read"
        val items = frames.map { f ->
            EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(f)).setImageDurationMs(msPerPhoto).build())
                .setFrameRate(30)
                .build()
        }
        val composition = Composition.Builder(EditedMediaItemSequence.Builder(items).build()).build()
        var transformer: Transformer? = null
        val poll = launch {
            val holder = ProgressHolder()
            while (isActive) {
                val t = transformer
                if (t != null && t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    state.update { it.copy(progress = 0.4f + 0.6f * holder.progress / 100f) }
                }
                delay(200)
            }
        }
        try {
            suspendCancellableCoroutine<String?> { cont ->
                val t = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { cont.resume(null) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            cont.resume("Couldn't build the video (${exportException.errorCodeName})")
                        }
                    })
                    .build()
                transformer = t
                cont.invokeOnCancellation { t.cancel() }
                t.start(composition, out.absolutePath)
            }
        } finally {
            poll.cancel()
        }
    }

    private companion object { const val W = 720; const val H = 960 }
}
