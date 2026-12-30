package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.blez.caloriestracker.core.database.entity.BodyPhotoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyPhotoDao {
    @Query("SELECT * FROM body_photo WHERE series = :series ORDER BY takenAtMs DESC")
    fun observe(series: String): Flow<List<BodyPhotoEntity>>

    @Query("SELECT series, COUNT(*) AS count FROM body_photo GROUP BY series")
    fun observeCounts(): Flow<List<SeriesCount>>

    @Query("SELECT * FROM body_photo WHERE series = :series ORDER BY takenAtMs DESC LIMIT 1")
    suspend fun latest(series: String): BodyPhotoEntity?

    @Query("SELECT * FROM body_photo WHERE id = :id")
    suspend fun byId(id: Long): BodyPhotoEntity?

    @Query("SELECT * FROM body_photo WHERE series = :series ORDER BY takenAtMs ASC")
    suspend fun allOldestFirst(series: String): List<BodyPhotoEntity>

    @Insert suspend fun insert(photo: BodyPhotoEntity): Long

    @Query("DELETE FROM body_photo WHERE id = :id")
    suspend fun delete(id: Long)
}

data class SeriesCount(val series: String, val count: Int)
