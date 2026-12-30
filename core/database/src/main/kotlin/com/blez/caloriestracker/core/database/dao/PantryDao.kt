package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.blez.caloriestracker.core.database.entity.PantryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PantryDao {
    @Query("SELECT * FROM pantry_item ORDER BY expiresEpochDay IS NULL, expiresEpochDay, name")
    fun observe(): Flow<List<PantryEntity>>

    @Insert suspend fun insert(e: PantryEntity): Long
    @Update suspend fun update(e: PantryEntity)

    @Query("DELETE FROM pantry_item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM pantry_item WHERE `key` IN (:keys)")
    suspend fun deleteKeys(keys: List<String>)
}
