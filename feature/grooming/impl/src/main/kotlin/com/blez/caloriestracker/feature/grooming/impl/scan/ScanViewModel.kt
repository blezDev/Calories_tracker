package com.blez.caloriestracker.feature.grooming.impl.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.domain.calc.FaceShapeClassifier
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.FaceScan
import com.blez.caloriestracker.core.voice.VoiceOutput
import com.blez.caloriestracker.feature.grooming.impl.GroomingStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

enum class ScanStep(val title: String, val instruction: String) {
    FRONT("Front", "Look straight at the camera"),
    SIDE_A("Profile 1 of 2", "Turn your head to one side"),
    SIDE_B("Profile 2 of 2", "Now turn to the other side"),
}

/** White = no face, amber = adjusting, green = aligned. */
enum class Fit { NONE, ADJUST, OK }

data class ScanUiState(
    val step: ScanStep = ScanStep.FRONT,
    val frontLens: Boolean = true,
    val voiceGuide: Boolean = false,
    val fit: Fit = Fit.NONE,
    val hint: String = ScanStep.FRONT.instruction,
    /** 0..1 while holding still before auto-capture. */
    val hold: Float = 0f,
    val busy: Boolean = false,
    val done: List<ScanStep> = emptyList(),
)

sealed interface ScanResult { data class Saved(val needQuiz: Boolean) : ScanResult }

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val store: GroomingStore,
    private val voice: VoiceOutput,
    private val haptics: HapticEngine,
) : ViewModel() {
    val state = MutableStateFlow(ScanUiState())
    private val _shoot = Channel<Unit>(Channel.CONFLATED)
    /** The screen takes a photo when this fires (auto-capture). */
    val shoot = _shoot.receiveAsFlow()
    private val _result = Channel<ScanResult>(Channel.BUFFERED)
    val result = _result.receiveAsFlow()

    private val startedAt = System.currentTimeMillis()
    private val folder = File(store.dir, "scan_$startedAt")
    private val photos = HashMap<ScanStep, String>()
    private var firstSideSign = 0f
    private var okSince = 0L
    private var last: FaceFrame? = null
    private var lastSpoken = ""
    private var lastSpokenAt = 0L
    private var frontFace: FaceShapeClassifier.Result? = null

    init { voice.speak(ScanStep.FRONT.instruction) }

    fun flip() = state.update { it.copy(frontLens = !it.frontLens, voiceGuide = it.voiceGuide || it.frontLens) }
    fun toggleVoice() = state.update { it.copy(voiceGuide = !it.voiceGuide) }

    fun onFrame(f: FaceFrame) {
        val s = state.value
        if (s.busy) return
        val (fit, hint) = evaluate(s.step, f)
        val steady = last?.let { p -> p.found && abs(p.cx - f.cx) < 0.03f && abs(p.cy - f.cy) < 0.03f } ?: false
        last = f
        val now = SystemClock.elapsedRealtime()
        if (fit == Fit.OK && steady) {
            if (okSince == 0L) { okSince = now; haptics.play(HapticEvent.TICK) }
        } else okSince = 0L
        val hold = if (okSince == 0L) 0f else ((now - okSince) / HOLD_MS.toFloat()).coerceAtMost(1f)
        state.update { it.copy(fit = fit, hint = if (fit == Fit.OK) "Hold still…" else hint, hold = hold) }
        if (fit != Fit.OK) say(hint)
        if (hold >= 1f) { okSince = 0L; _shoot.trySend(Unit) }
    }

    private fun evaluate(step: ScanStep, f: FaceFrame): Pair<Fit, String> {
        f.light?.let { return (if (f.found) Fit.ADJUST else Fit.NONE) to it }
        if (!f.found) return Fit.NONE to if (step == ScanStep.FRONT) "Fit your face inside the outline" else "Turn slowly · keep your face in the outline"
        val side = step != ScanStep.FRONT
        val adjust: String? = when {
            f.widthFrac < (if (side) 0.24f else 0.32f) -> "Move closer"
            f.widthFrac > 0.62f -> "Move back a little"
            abs(f.cx - 0.5f) > (if (side) 0.18f else 0.13f) -> "Centre your face in the outline"
            f.cy < 0.32f -> "Lower the phone a little"
            f.cy > 0.58f -> "Raise the phone a little"
            abs(f.roll) > (if (side) 8f else 5f) -> "Keep your head level"
            !side && abs(f.yaw) > 8f -> "Look straight at the camera"
            !side && f.pitch > 10f -> "Chin down a little"
            !side && f.pitch < -10f -> "Chin up a little"
            step == ScanStep.SIDE_B && abs(f.yaw) > 12f && sign(f.yaw) == firstSideSign -> "Other side this time"
            side && abs(f.yaw) < 22f -> "Turn your head further"
            side && abs(f.yaw) > 60f -> "Turn back a little"
            else -> null
        }
        return if (adjust == null) Fit.OK to "" else Fit.ADJUST to adjust
    }

    private fun say(text: String) {
        if (!state.value.voiceGuide) return
        val now = SystemClock.elapsedRealtime()
        if (text == lastSpoken && now - lastSpokenAt < 6000) return
        if (now - lastSpokenAt < 2500) return
        lastSpoken = text; lastSpokenAt = now
        voice.speak(text)
    }

    fun captureStarted() = state.update { it.copy(busy = true, hold = 0f) }
    fun captureFailed() { state.update { it.copy(busy = false, hint = "Couldn't take the photo · try again") } }

    /** Upright + mirrored like the preview, quality-checked, measured (front), saved privately. */
    fun onPhoto(raw: Bitmap, rotation: Int, mirror: Boolean) {
        val step = state.value.step
        // Which way the first profile faced, in the live preview's frame of reference. The saved photo
        // is mirrored for the front lens, so its yaw has the opposite sign and would block the other side.
        val liveYaw = last?.yaw
        viewModelScope.launch {
            val problem = withContext(Dispatchers.Default) {
                val m = Matrix().apply { postRotate(rotation.toFloat()); if (mirror) postScale(-1f, 1f) }
                val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                val scale = MAX_SIDE.toFloat() / max(upright.width, upright.height)
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(upright, (upright.width * scale).toInt(), (upright.height * scale).toInt(), true) else upright
                val face = detect(bmp) ?: return@withContext "I couldn't find your face in that photo"
                PhotoQuality.check(bmp, face.boundingBox, checkShadow = step == ScanStep.FRONT)?.let { return@withContext it }
                if (step == ScanStep.FRONT) {
                    val pts = face.getContour(FaceContour.FACE)?.points.orEmpty().map { it.x to it.y }
                    frontFace = FaceShapeClassifier.classify(pts) ?: return@withContext "I couldn't trace your face outline · keep hair off your forehead"
                }
                if (step == ScanStep.SIDE_A) {
                    val y = liveYaw ?: (if (mirror) -face.headEulerAngleY else face.headEulerAngleY)
                    firstSideSign = sign(y).let { if (it == 0f) 1f else it }
                }
                folder.mkdirs()
                val out = File(folder, step.name.lowercase() + ".jpg")
                out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                photos[step] = out.absolutePath
                null
            }
            if (problem != null) {
                haptics.play(HapticEvent.WARNING)
                state.update { it.copy(busy = false, fit = Fit.ADJUST, hint = "$problem · retake") }
                voice.speak("$problem. Let's retake it.")
                return@launch
            }
            haptics.play(HapticEvent.SUCCESS)
            val next = ScanStep.entries.getOrNull(step.ordinal + 1)
            if (next != null) {
                state.update { it.copy(step = next, busy = false, fit = Fit.NONE, hint = next.instruction, done = it.done + step) }
                voice.speak(next.instruction)
            } else finish()
        }
    }

    private suspend fun finish() {
        val r = frontFace ?: return
        val scan = FaceScan(
            atMs = startedAt, shape = r.shape, measured = r.shape, runnerUp = r.runnerUp, metrics = r.metrics,
            photos = ScanStep.entries.mapNotNull { photos[it] },
        )
        store.update { it.copy(scans = it.scans + scan) }
        voice.speak("All done. Your face shape looks ${r.shape.label.lowercase()}.")
        _result.send(ScanResult.Saved(needQuiz = !store.data.value.profile.answered))
    }

    private suspend fun detect(bmp: Bitmap): Face? {
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .build(),
        )
        return try {
            suspendCancellableCoroutine { cont ->
                detector.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { faces -> cont.resume(faces.maxByOrNull { it.boundingBox.width() }) }
                    .addOnFailureListener { cont.resume(null) }
            }
        } finally { detector.close() }
    }

    override fun onCleared() {
        // An unfinished scan leaves no photos behind.
        if (photos.size < ScanStep.entries.size) folder.deleteRecursively()
    }

    private companion object { const val HOLD_MS = 1000; const val MAX_SIDE = 1600 }
}

/** Sharpness, exposure and shadow checks on the face area. */
object PhotoQuality {
    fun check(bmp: Bitmap, face: Rect, checkShadow: Boolean): String? {
        val r = Rect(face).apply { intersect(0, 0, bmp.width, bmp.height) }
        if (r.width() < 40 || r.height() < 40) return "Your face is too small in the photo"
        val n = 160
        val small = Bitmap.createScaledBitmap(Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height()), n, n, true)
        val g = IntArray(n * n)
        val px = IntArray(n * n)
        small.getPixels(px, 0, n, 0, 0, n, n)
        for (i in px.indices) { val c = px[i]; g[i] = ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000 }
        val mean = g.average()
        var sum = 0.0; var sq = 0.0; var cnt = 0
        for (y in 1 until n - 1) for (x in 1 until n - 1) {
            val i = y * n + x
            val lap = (4 * g[i] - g[i - 1] - g[i + 1] - g[i - n] - g[i + n]).toDouble()
            sum += lap; sq += lap * lap; cnt++
        }
        val variance = sq / cnt - (sum / cnt) * (sum / cnt)
        var left = 0L; var right = 0L
        for (y in 0 until n) for (x in 0 until n) if (x < n / 2) left += g[y * n + x] else right += g[y * n + x]
        val ratio = minOf(left, right).toDouble() / max(left, right).coerceAtLeast(1)
        return when {
            mean < 60 -> "Your face is too dark"
            mean > 225 -> "Your face is overexposed"
            variance < 18 -> "The photo is blurry · hold the phone steady"
            checkShadow && ratio < 0.6 -> "One side of your face is in shadow · face the light"
            else -> null
        }
    }
}
