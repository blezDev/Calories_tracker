package com.blez.caloriestracker.core.domain.repository

import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.WorkoutSession
import com.blez.caloriestracker.core.model.WorkoutWithSets
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    suspend fun all(): List<Exercise>
    suspend fun byId(id: String): Exercise?
}

interface WorkoutRepository {
    val active: Flow<WorkoutWithSets?>
    val history: Flow<List<WorkoutSession>>
    val records: Flow<List<PersonalRecord>>

    /** Completed working sets in [fromMs, toMs] (heatmap, weekly stats). */
    fun completedSetsBetween(fromMs: Long, toMs: Long): Flow<List<LoggedSet>>

    /** Estimated kcal of workouts finished on [date] (local time). */
    fun kcalBurnedOn(date: java.time.LocalDate): Flow<Int>

    suspend fun activeNow(): WorkoutWithSets?
    suspend fun session(id: Long): WorkoutWithSets?
    suspend fun start(name: String, nowMs: Long): Long
    suspend fun addExercise(sessionId: Long, exercise: Exercise, sets: Int, weightKg: Double?, reps: Int?, durationSec: Int?)
    suspend fun addSet(sessionId: Long, exerciseOrder: Int)
    suspend fun updateSet(set: LoggedSet)
    suspend fun deleteSet(setId: Long)
    suspend fun removeExercise(sessionId: Long, exerciseOrder: Int)
    suspend fun setRest(sessionId: Long, restEndsAtMs: Long?, restSeconds: Int? = null)
    /** Last [sessions] finished sessions' sets for an exercise, newest session first. */
    suspend fun recentSetsFor(exerciseId: String, sessions: Int = 3): List<List<LoggedSet>>
    suspend fun recordsFor(exerciseId: String): List<PersonalRecord>
    suspend fun saveRecords(records: List<PersonalRecord>)
    suspend fun finish(sessionId: Long, endedAtMs: Long, kcal: Int, volumeKg: Double)
    suspend fun discard(sessionId: Long)
    /** Saves a finished cardio activity as its own session (shows in history, counts as burned). */
    suspend fun logCardio(type: com.blez.caloriestracker.core.model.CardioType, minutes: Int, distanceKm: Double?, kcal: Int, endedAtMs: Long)
    suspend fun deleteSession(sessionId: Long)
    /** Replaces an exercise's not-yet-done sets with [exercise]; done sets stay as they were. */
    suspend fun swapExercise(sessionId: Long, exerciseOrder: Int, exercise: Exercise, weightKg: Double?, reps: Int?, durationSec: Int?)
    /** The most recent finished session with this name (the ghost to race), other than [excludeId]. */
    suspend fun lastFinishedNamed(name: String, excludeId: Long): WorkoutWithSets?
    /** Puts these exercises in one superset group (null ungroups them). */
    suspend fun setSuperset(sessionId: Long, exerciseOrders: List<Int>, group: Int?)
}

interface BodyPhotoRepository {
    fun photos(series: com.blez.caloriestracker.core.model.PhotoSeries): Flow<List<com.blez.caloriestracker.core.model.BodyPhoto>>
    val counts: Flow<Map<com.blez.caloriestracker.core.model.PhotoSeries, Int>>
    suspend fun latest(series: com.blez.caloriestracker.core.model.PhotoSeries): com.blez.caloriestracker.core.model.BodyPhoto?
    suspend fun byId(id: Long): com.blez.caloriestracker.core.model.BodyPhoto?
    suspend fun oldestFirst(series: com.blez.caloriestracker.core.model.PhotoSeries): List<com.blez.caloriestracker.core.model.BodyPhoto>
    /** Saves JPEG bytes privately, tags the photo with the latest weigh-in, and returns it. */
    suspend fun save(
        series: com.blez.caloriestracker.core.model.PhotoSeries,
        jpeg: ByteArray,
        width: Int,
        height: Int,
        eyes: com.blez.caloriestracker.core.model.EyePair?,
    ): com.blez.caloriestracker.core.model.BodyPhoto
    suspend fun delete(photo: com.blez.caloriestracker.core.model.BodyPhoto)
}

interface InjuryRepository {
    /** Open injuries first, then history. */
    val injuries: kotlinx.coroutines.flow.Flow<List<com.blez.caloriestracker.core.model.Injury>>
    suspend fun open(): List<com.blez.caloriestracker.core.model.Injury>
    suspend fun add(area: com.blez.caloriestracker.core.model.BodyArea, pain: Int, expectedDays: Int, notes: String): Long
    /** Today's pain; 0 closes it. */
    suspend fun checkIn(id: Long, pain: Int)
    suspend fun close(id: Long)
    suspend fun reopen(id: Long)
    suspend fun delete(id: Long)
    /** Closes injuries whose expected recovery time has passed. */
    suspend fun autoClose()
}
