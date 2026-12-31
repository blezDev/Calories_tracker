package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.blez.caloriestracker.core.database.entity.FoodEntity
import com.blez.caloriestracker.core.database.entity.FoodUsage
import com.blez.caloriestracker.core.database.entity.MealEntryEntity
import com.blez.caloriestracker.core.database.entity.WaterLogEntity
import com.blez.caloriestracker.core.database.entity.WeighInEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodDao {
    @Query("SELECT * FROM food ORDER BY name")
    fun observeAll(): Flow<List<FoodEntity>>

    @Query("SELECT COUNT(*) FROM food")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(foods: List<FoodEntity>)

    @Insert
    suspend fun insert(food: FoodEntity): Long

    @Query("SELECT * FROM food WHERE id = :id")
    suspend fun byId(id: Long): FoodEntity?

    @Query("UPDATE food SET aliases = :aliases WHERE id = :id")
    suspend fun updateAliases(id: Long, aliases: String)

    @Query("SELECT foodId, COUNT(*) AS count FROM meal_entry GROUP BY foodId")
    fun observeUsage(): Flow<List<FoodUsage>>
}

@Dao
interface MealDao {
    @Query("SELECT * FROM meal_entry WHERE dateIso = :dateIso ORDER BY loggedAtEpochMs")
    fun observeFor(dateIso: String): Flow<List<MealEntryEntity>>

    @Insert
    suspend fun insertAll(entries: List<MealEntryEntity>)

    @Insert
    suspend fun insertOne(entry: MealEntryEntity): Long

    @Query("DELETE FROM meal_entry WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        "SELECT dateIso, COUNT(*) AS meals, SUM(kcal) AS kcal, SUM(proteinG) AS protein, MIN(loggedAtEpochMs) AS firstMs " +
            "FROM meal_entry WHERE dateIso BETWEEN :fromIso AND :toIso GROUP BY dateIso",
    )
    fun dayStats(fromIso: String, toIso: String): Flow<List<MealDayRow>>

    @Query("SELECT foodName AS name, COUNT(*) AS n FROM meal_entry WHERE dateIso BETWEEN :fromIso AND :toIso GROUP BY foodName ORDER BY n DESC LIMIT :limit")
    suspend fun topFoods(fromIso: String, toIso: String, limit: Int): List<FoodCountRow>
}

data class MealDayRow(val dateIso: String, val meals: Int, val kcal: Double, val protein: Double, val firstMs: Long?)
data class FoodCountRow(val name: String, val n: Int)
data class WaterDayRow(val dateIso: String, val ml: Int)

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(ml), 0) FROM water_log WHERE dateIso = :dateIso")
    fun observeTotal(dateIso: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM water_log WHERE dateIso = :dateIso")
    fun observeCount(dateIso: String): Flow<Int>

    @Query("SELECT COALESCE(SUM(ml), 0) FROM water_log WHERE dateIso = :dateIso")
    suspend fun total(dateIso: String): Int

    @Query("SELECT dateIso, SUM(ml) AS ml FROM water_log WHERE dateIso BETWEEN :fromIso AND :toIso GROUP BY dateIso")
    fun dayTotals(fromIso: String, toIso: String): Flow<List<WaterDayRow>>

    @Insert
    suspend fun insert(log: WaterLogEntity)

    @Query("DELETE FROM water_log WHERE id = (SELECT id FROM water_log WHERE dateIso = :dateIso ORDER BY loggedAtIso DESC LIMIT 1)")
    suspend fun deleteLast(dateIso: String)

    @Query("SELECT loggedAtIso FROM water_log ORDER BY loggedAtIso DESC LIMIT 1")
    suspend fun lastLoggedAt(): String?
}

@Dao
interface WeighInDao {
    @Query("SELECT * FROM weigh_in ORDER BY dateIso")
    fun observeAll(): Flow<List<WeighInEntity>>

    @Upsert
    suspend fun upsert(entry: WeighInEntity)
}
