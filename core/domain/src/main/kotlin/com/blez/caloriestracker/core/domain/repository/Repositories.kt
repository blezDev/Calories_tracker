package com.blez.caloriestracker.core.domain.repository

import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.ReleaseInfo
import com.blez.caloriestracker.core.model.UserProfile
import com.blez.caloriestracker.core.model.WeighIn
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

interface UserRepository {
    val profile: Flow<UserProfile?>
    val goal: Flow<Goal?>
    val settings: Flow<AppSettings>
    val onboardingComplete: Flow<Boolean>
    val onboardingStep: Flow<Int>

    suspend fun saveProfile(profile: UserProfile)
    suspend fun saveGoal(goal: Goal)
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun setOnboardingStep(step: Int)
    suspend fun setOnboardingComplete(complete: Boolean)
}

interface FoodRepository {
    val foods: Flow<List<Food>>
    /** How often each food was logged, for search ranking. */
    val usage: Flow<Map<Long, Int>>
    suspend fun addCustomFood(food: Food): Long
    suspend fun addAlias(foodId: Long, alias: String)
}

interface MealRepository {
    fun entriesFor(date: LocalDate): Flow<List<MealEntry>>
    /** Per-day meal totals in [from, to]. */
    fun dayLogs(from: LocalDate, to: LocalDate): Flow<List<com.blez.caloriestracker.core.model.DayLog>>
    suspend fun topFoods(from: LocalDate, to: LocalDate, limit: Int = 5): List<Pair<String, Int>>
    suspend fun add(entries: List<MealEntry>)
    suspend fun remove(entryId: Long)
}

interface WaterRepository {
    fun totalMlFor(date: LocalDate): Flow<Int>
    fun dayTotals(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Int>>
    fun glassesFor(date: LocalDate): Flow<Int>
    suspend fun add(ml: Int, at: LocalDateTime)
    suspend fun removeLast(date: LocalDate)
    suspend fun lastLogAt(): LocalDateTime?
    suspend fun totalMlOn(date: LocalDate): Int
}

interface WeightRepository {
    val weighIns: Flow<List<WeighIn>>
    suspend fun log(weighIn: WeighIn)
}

interface UpdateRepository {
    suspend fun latestRelease(): Result<ReleaseInfo>
    suspend fun lastCheckEpochMs(): Long
    suspend fun setLastCheck(epochMs: Long)
}

/** Today's morning briefing and the next alarm, for Home. Implemented by the alarms feature. */
interface MorningBriefingSource {
    /** Today's briefing text, if the wake-up alarm was dismissed today. */
    val today: kotlinx.coroutines.flow.Flow<String?>
    /** e.g. "6:30 AM · in 8 h 10 min", or null with no alarm set. */
    val nextAlarm: kotlinx.coroutines.flow.Flow<String?>
    /** Hours slept last night, when logged with "Going to bed" + the wake-up alarm. */
    val lastNightHours: kotlinx.coroutines.flow.Flow<Double?>
}

/** Local backup: one zip of the database, settings and app files (AI models excluded). */
interface BackupRepository {
    /** Writes the backup to [out]; returns the size in bytes. */
    suspend fun export(out: java.io.OutputStream): Long
    /** Checks and stages a backup from [input]; the app must restart to finish ([applyStagedAndRestart]). */
    suspend fun import(input: java.io.InputStream): Result<String>
}

/** A dish seen in a meal photo: [name] as described, how many [count] of [unit]. */
data class SeenDish(val name: String, val count: Double = 1.0, val unit: String? = null)

/** Reads meal photos on the phone. */
interface MealVision {
    /** "nano" when Gemini Nano can describe dishes, "labels" for the basic labeller only. */
    suspend fun mode(): String
    /** Dishes in a JPEG photo, or empty if nothing food-like was found. */
    suspend fun dishes(jpeg: ByteArray): List<SeenDish>
}
