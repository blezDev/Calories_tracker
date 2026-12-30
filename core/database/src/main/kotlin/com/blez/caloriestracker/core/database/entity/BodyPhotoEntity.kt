package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A progress photo or selfie. The image lives in private app files ([fileName] under filesDir/body_photos),
 * never in the gallery. Eye positions (pixels in the saved image) are kept only to line photos up.
 */
@Entity(tableName = "body_photo", indices = [Index("series", "takenAtMs")])
data class BodyPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val series: String,
    val takenAtMs: Long,
    val epochDay: Long,
    val fileName: String,
    val width: Int,
    val height: Int,
    val weightKg: Double?,
    val leftEyeX: Float?,
    val leftEyeY: Float?,
    val rightEyeX: Float?,
    val rightEyeY: Float?,
)
