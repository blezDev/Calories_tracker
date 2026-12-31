package com.blez.caloriestracker.core.domain.repository

import com.blez.caloriestracker.core.model.BarcodeProduct
import com.blez.caloriestracker.core.model.CaffeineEntry
import com.blez.caloriestracker.core.model.FastSession
import com.blez.caloriestracker.core.model.HealthSnapshot
import com.blez.caloriestracker.core.model.MealPlanSlot
import com.blez.caloriestracker.core.model.MealType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface FastingRepository {
    /** Newest first, at most 60. */
    val sessions: Flow<List<FastSession>>
    suspend fun active(): FastSession?
    suspend fun start(targetHours: Int, plan: String, startMs: Long): Long
    suspend fun end(id: Long, endMs: Long)
    suspend fun delete(id: Long)
}

interface SupplementRepository {
    /** Supplement ids taken per day in [from, to]. */
    fun taken(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Set<String>>>
    /** Ticks or unticks today's dose; whey-style supplements log/unlog their macros as a snack. */
    suspend fun toggle(supplementId: String, date: LocalDate)
}

interface CaffeineRepository {
    fun since(fromMs: Long): Flow<List<CaffeineEntry>>
    suspend fun add(mg: Int, label: String, atMs: Long)
    suspend fun remove(id: Long)
}

interface MealPlanRepository {
    fun week(start: LocalDate): Flow<List<MealPlanSlot>>
    suspend fun add(date: LocalDate, mealType: MealType, recipeId: String, servings: Double = 1.0)
    suspend fun remove(id: Long)
    suspend fun clearWeek(start: LocalDate)
}

/** Packaged foods by barcode (Open Food Facts, cached on the phone). */
interface BarcodeLookup {
    /** The product, null if it isn't in the database; failure on network errors. */
    suspend fun find(code: String): Result<BarcodeProduct?>
}

/** Health Connect: reads steps, sleep, weight, heart rate and workouts; writes meals, water and workouts. */
interface HealthSync {
    /** Health Connect is installed and usable on this phone. */
    fun available(): Boolean
    /** Permission names Gym Buddy asks for. */
    val permissions: Set<String>
    suspend fun granted(): Set<String>
    /** Latest values read (today), refreshed by [sync]. */
    val snapshot: Flow<HealthSnapshot>
    /** Reads today's data and writes the last week's meals, water and workouts. Returns an error message or null. */
    suspend fun sync(): String?
}

/** Saved post-workout debriefs (M8). */
interface DebriefRepository {
    /** Session id → debrief lines. */
    val all: Flow<Map<Long, List<String>>>
    suspend fun get(sessionId: Long): List<String>?
    suspend fun save(sessionId: Long, lines: List<String>, smart: Boolean)
}

/** Restaurant dishes the on-device model estimated and you logged (M8). */
interface LearnedDishRepository {
    val dishes: Flow<List<com.blez.caloriestracker.core.domain.calc.RestaurantEstimator.Dish>>
    suspend fun save(dish: com.blez.caloriestracker.core.domain.calc.RestaurantEstimator.Dish)
    suspend fun delete(name: String)
}
