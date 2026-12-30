package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.blez.caloriestracker.core.database.entity.InjuryCheckInEntity
import com.blez.caloriestracker.core.database.entity.InjuryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InjuryDao {
    @Query("SELECT * FROM injury ORDER BY closedEpochDay IS NOT NULL, startEpochDay DESC")
    fun observe(): Flow<List<InjuryEntity>>

    @Query("SELECT * FROM injury_checkin ORDER BY epochDay")
    fun observeCheckIns(): Flow<List<InjuryCheckInEntity>>

    @Query("SELECT * FROM injury WHERE closedEpochDay IS NULL")
    suspend fun open(): List<InjuryEntity>

    @Insert suspend fun insert(e: InjuryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckIn(c: InjuryCheckInEntity)

    @Query("UPDATE injury SET closedEpochDay = :day WHERE id = :id")
    suspend fun close(id: Long, day: Long?)

    @Query("DELETE FROM injury WHERE id = :id")
    suspend fun delete(id: Long)
}
