package com.blez.caloriestracker.feature.body.impl.camera

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.abs

/** A short tip shown over the camera; [ok] when nothing needs fixing. */
data class FrameHint(val text: String, val ok: Boolean = false)

/**
 * Looks at ~3 preview frames a second, all on the phone: a light check for every series and,
 * for face selfies, ML Kit face detection for "move closer / centre / straighten" tips.
 */
class FrameAnalyzer(private val faceMode: Boolean, private val onHint: (FrameHint?) -> Unit) : ImageAnalysis.Analyzer {
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.15f)
            .build(),
    )
    private var lastMs = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastMs < 330) { image.close(); return }
        lastMs = now
        val light = lightHint(image)
        val media = image.image
        if (!faceMode || media == null) {
            onHint(light ?: if (faceMode) null else FrameHint("Light looks good", ok = true))
            image.close()
            return
        }
        val rotation = image.imageInfo.rotationDegrees
        val (w, h) = if (rotation % 180 == 0) image.width to image.height else image.height to image.width
        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener { faces -> onHint(light ?: faceHint(faces, w.toFloat(), h.toFloat())) }
            .addOnFailureListener { onHint(light) }
            .addOnCompleteListener { image.close() }
    }

    fun close() = detector.close()

    private fun faceHint(faces: List<Face>, w: Float, h: Float): FrameHint {
        val f = faces.maxByOrNull { it.boundingBox.width() } ?: return FrameHint("Look at the camera")
        val box = f.boundingBox
        val widthFrac = box.width() / w
        return when {
            widthFrac < 0.30f -> FrameHint("Move closer")
            widthFrac > 0.62f -> FrameHint("Move back a little")
            abs(box.exactCenterX() / w - 0.5f) > 0.12f -> FrameHint("Centre your face")
            abs(box.exactCenterY() / h - 0.45f) > 0.14f -> FrameHint(if (box.exactCenterY() / h < 0.45f) "Lower the phone a bit" else "Raise the phone a bit")
            abs(f.headEulerAngleZ) > 8f -> FrameHint("Straighten your head")
            abs(f.headEulerAngleY) > 12f -> FrameHint("Look straight at the camera")
            else -> FrameHint("Looks good · hold still", ok = true)
        }
    }

    /** Samples the luma plane. The centre box is the same whatever the rotation, so no mapping needed. */
    private fun lightHint(image: ImageProxy): FrameHint? {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        var all = 0L; var allN = 0; var centre = 0L; var centreN = 0
        val step = 12
        for (y in 0 until image.height step step) {
            for (x in 0 until image.width step step) {
                val i = y * rowStride + x * pixelStride
                if (i >= buf.limit()) continue
                val v = buf.get(i).toInt() and 0xFF
                all += v; allN++
                if (x in image.width / 3 until image.width * 2 / 3 && y in image.height / 3 until image.height * 2 / 3) { centre += v; centreN++ }
            }
        }
        if (allN == 0 || centreN == 0) return null
        val mean = all / allN
        val centreMean = centre / centreN
        val edgeMean = (all - centre) / (allN - centreN).coerceAtLeast(1)
        return when {
            mean < 50 -> FrameHint("Too dark · face a window or turn a light on")
            edgeMean > 150 && centreMean < edgeMean * 0.6 -> FrameHint("Light is behind you · turn to face it")
            else -> null
        }
    }
}
