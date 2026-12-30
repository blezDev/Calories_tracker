package com.blez.caloriestracker.core.model

import java.time.LocalDate

/** Each series is compared only with itself, so poses and cameras line up. */
enum class PhotoSeries(val label: String, val frontCamera: Boolean, val isFace: Boolean, val hint: String) {
    FACE("Face", frontCamera = true, isFace = true, hint = "Head and shoulders, eyes on the line"),
    MIRROR("Mirror", frontCamera = false, isFace = false, hint = "Upper body in a mirror, same spot each time"),
    FRONT("Front", frontCamera = false, isFace = false, hint = "Full body, facing the camera, arms relaxed"),
    SIDE("Side", frontCamera = false, isFace = false, hint = "Full body, side on, standing tall"),
    BACK("Back", frontCamera = false, isFace = false, hint = "Full body, back to the camera"),
}

data class EyePair(val leftX: Float, val leftY: Float, val rightX: Float, val rightY: Float)

data class BodyPhoto(
    val id: Long,
    val series: PhotoSeries,
    val takenAtMs: Long,
    val date: LocalDate,
    /** Absolute path in private app storage. */
    val path: String,
    val width: Int,
    val height: Int,
    val weightKg: Double?,
    val eyes: EyePair?,
)
