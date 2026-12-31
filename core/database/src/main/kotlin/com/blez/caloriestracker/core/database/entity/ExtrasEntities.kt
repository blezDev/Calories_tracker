package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "fast_session")
data class FastSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long?,
    val targetHours: Int,
    val plan: String,
)

@Entity(tableName = "supplement_dose", indices = [Index("epochDay")])
data class SupplementDoseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplementId: String,
    val epochDay: Long,
    val takenAtMs: Long,
    /** Meal entry logged with it (whey), removed again if the dose is unticked. */
    val mealEntryId: Long?,
)

@Entity(tableName = "caffeine_log", indices = [Index("atMs")])
data class CaffeineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long,
    val mg: Int,
    val label: String,
)

@Entity(tableName = "meal_plan", indices = [Index("epochDay")])
data class MealPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val mealType: String,
    val recipeId: String,
    val servings: Double,
)

/** The finished-workout debrief (M8), kept with the session for history. */
@Entity(tableName = "workout_debrief")
data class WorkoutDebriefEntity(
    @PrimaryKey val sessionId: Long,
    /** Lines separated by newlines. */
    val text: String,
    /** Worded by the on-device model (true) or the templates. */
    val smart: Boolean,
    val createdAtMs: Long,
)

/** A restaurant dish the on-device model estimated and you logged, reused offline (M8). */
@Entity(tableName = "learned_dish")
data class LearnedDishEntity(
    /** Normalised name (lowercase, trimmed). */
    @PrimaryKey val key: String,
    val name: String,
    val portion: String,
    val kcalLow: Int,
    val kcalHigh: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val createdAtMs: Long,
)
