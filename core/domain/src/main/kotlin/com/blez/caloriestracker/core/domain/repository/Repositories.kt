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
    suspend fun add(entries: List<MealEntry>)
    suspend fun remove(entryId: Long)
}

interface WaterRepository {
    fun totalMlFor(date: LocalDate): Flow<Int>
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
