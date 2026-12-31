package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.blez.caloriestracker.core.database.entity.CaffeineEntity
import com.blez.caloriestracker.core.database.entity.FastSessionEntity
import com.blez.caloriestracker.core.database.entity.LearnedDishEntity
import com.blez.caloriestracker.core.database.entity.WorkoutDebriefEntity
import com.blez.caloriestracker.core.database.entity.MealPlanEntity
import com.blez.caloriestracker.core.database.entity.SupplementDoseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtrasDao {
    // Fasting
    @Query("SELECT * FROM fast_session ORDER BY startMs DESC LIMIT 60")
    fun fasts(): Flow<List<FastSessionEntity>>

    @Query("SELECT * FROM fast_session WHERE endMs IS NULL ORDER BY startMs DESC LIMIT 1")
    suspend fun activeFast(): FastSessionEntity?

    @Insert suspend fun insertFast(e: FastSessionEntity): Long

    @Query("UPDATE fast_session SET endMs = :endMs WHERE id = :id")
    suspend fun endFast(id: Long, endMs: Long)

    @Query("DELETE FROM fast_session WHERE id = :id")
    suspend fun deleteFast(id: Long)

    // Supplements
    @Query("SELECT * FROM supplement_dose WHERE epochDay BETWEEN :from AND :to")
    fun doses(from: Long, to: Long): Flow<List<SupplementDoseEntity>>

    @Query("SELECT * FROM supplement_dose WHERE supplementId = :supplementId AND epochDay = :day LIMIT 1")
    suspend fun dose(supplementId: String, day: Long): SupplementDoseEntity?

    @Insert suspend fun insertDose(e: SupplementDoseEntity): Long

    @Query("DELETE FROM supplement_dose WHERE id = :id")
    suspend fun deleteDose(id: Long)

    // Caffeine
    @Query("SELECT * FROM caffeine_log WHERE atMs >= :fromMs ORDER BY atMs DESC")
    fun caffeineSince(fromMs: Long): Flow<List<CaffeineEntity>>

    @Insert suspend fun insertCaffeine(e: CaffeineEntity): Long

    @Query("DELETE FROM caffeine_log WHERE id = :id")
    suspend fun deleteCaffeine(id: Long)

    // Meal plan
    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, mealType")
    fun plan(from: Long, to: Long): Flow<List<MealPlanEntity>>

    @Insert suspend fun insertPlan(e: MealPlanEntity): Long

    @Query("DELETE FROM meal_plan WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("DELETE FROM meal_plan WHERE epochDay BETWEEN :from AND :to")
    suspend fun clearPlan(from: Long, to: Long)

    // Workout debrief
    @Query("SELECT * FROM workout_debrief")
    fun debriefs(): Flow<List<WorkoutDebriefEntity>>

    @Query("SELECT * FROM workout_debrief WHERE sessionId = :id")
    suspend fun debrief(id: Long): WorkoutDebriefEntity?

    @androidx.room.Upsert suspend fun upsertDebrief(e: WorkoutDebriefEntity)

    // Learned dishes
    @Query("SELECT * FROM learned_dish ORDER BY name")
    fun learnedDishes(): Flow<List<LearnedDishEntity>>

    @androidx.room.Upsert suspend fun upsertLearned(e: LearnedDishEntity)

    @Query("DELETE FROM learned_dish WHERE `key` = :key")
    suspend fun deleteLearned(key: String)
}
