package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workout_session", indices = [Index("startedAtMs"), Index("endedAtMs")])
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val notes: String?,
    val kcal: Int?,
    val volumeKg: Double?,
    val restSeconds: Int,
    val restEndsAtMs: Long?,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [ForeignKey(WorkoutSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String,
    val exerciseName: String,
    val exerciseOrder: Int,
    val setIndex: Int,
    val reps: Int?,
    val weightKg: Double?,
    val durationSec: Int?,
    val rpe: Double?,
    val rir: Int?,
    val isWarmup: Boolean,
    val completed: Boolean,
    val completedAtMs: Long?,
    val supersetGroup: Int? = null,
)

@Entity(tableName = "personal_record", indices = [Index("exerciseId"), Index("achievedAtMs")])
data class PersonalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val exerciseName: String,
    val type: String,
    val value: Double,
    val weightKg: Double?,
    val reps: Int?,
    val sessionId: Long,
    val achievedAtMs: Long,
)

/** Local API cache (plan §8b): raw JSON per request key. Details never expire; searches use [expiresAtMs]. */
@Entity(tableName = "api_cache")
data class ApiCacheEntity(
    @PrimaryKey val key: String,
    val json: String,
    val fetchedAtMs: Long,
    val expiresAtMs: Long?,
)

/** Image lookups (Unsplash/Pixabay/ExerciseDB search) — kept forever; failures retried after 7 days. */
@Entity(tableName = "image_lookup")
data class ImageLookupEntity(
    @PrimaryKey val query: String,
    val url: String?,
    val source: String?,
    val credit: String?,
    val fetchedAtMs: Long,
)
