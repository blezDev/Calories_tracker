package com.blez.caloriestracker.feature.grooming.impl.scan

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/** One preview frame, reduced to what the guide needs. Positions are fractions of the upright frame. */
data class FaceFrame(
    val found: Boolean,
    val widthFrac: Float = 0f,
    val cx: Float = 0f,
    val cy: Float = 0f,
    val yaw: Float = 0f,
    val roll: Float = 0f,
    val pitch: Float = 0f,
    /** A lighting problem, if any. */
    val light: String? = null,
)

/** ~4 frames a second through ML Kit face detection (fast mode, on the phone). */
class FaceFrameAnalyzer(private val onFrame: (FaceFrame) -> Unit) : ImageAnalysis.Analyzer {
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
        val media = image.image
        if (now - lastMs < 250 || media == null) { image.close(); return }
        lastMs = now
        val light = lightProblem(image)
        val rotation = image.imageInfo.rotationDegrees
        val (w, h) = if (rotation % 180 == 0) image.width.toFloat() to image.height.toFloat() else image.height.toFloat() to image.width.toFloat()
        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener { faces ->
                val f = faces.maxByOrNull { it.boundingBox.width() }
                onFrame(
                    if (f == null) FaceFrame(false, light = light)
                    else FaceFrame(
                        found = true,
                        widthFrac = f.boundingBox.width() / w,
                        cx = f.boundingBox.exactCenterX() / w,
                        cy = f.boundingBox.exactCenterY() / h,
                        yaw = f.headEulerAngleY, roll = f.headEulerAngleZ, pitch = f.headEulerAngleX,
                        light = light,
                    ),
                )
            }
            .addOnFailureListener { onFrame(FaceFrame(false, light = light)) }
            .addOnCompleteListener { image.close() }
    }

    fun close() = detector.close()

    private fun lightProblem(image: ImageProxy): String? {
        val plane = image.planes[0]
        val buf = plane.buffer
        var all = 0L; var n = 0; var centre = 0L; var cn = 0
        for (y in 0 until image.height step 12) for (x in 0 until image.width step 12) {
            val i = y * plane.rowStride + x * plane.pixelStride
            if (i >= buf.limit()) continue
            val v = buf.get(i).toInt() and 0xFF
            all += v; n++
            if (x in image.width / 3 until image.width * 2 / 3 && y in image.height / 3 until image.height * 2 / 3) { centre += v; cn++ }
        }
        if (n == 0 || cn == 0) return null
        val mean = all / n
        val c = centre / cn
        val edge = (all - centre) / (n - cn).coerceAtLeast(1)
        return when {
            mean < 55 -> "Too dark · face a window or turn a light on"
            edge > 150 && c < edge * 0.6 -> "Light is behind you · turn to face it"
            mean > 215 -> "Too bright · step out of direct sun"
            else -> null
        }
    }
}
