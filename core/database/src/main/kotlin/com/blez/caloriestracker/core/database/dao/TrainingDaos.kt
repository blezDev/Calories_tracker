package com.blez.caloriestracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.blez.caloriestracker.core.database.entity.ApiCacheEntity
import com.blez.caloriestracker.core.database.entity.ImageLookupEntity
import com.blez.caloriestracker.core.database.entity.PersonalRecordEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSessionEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_session WHERE name = :name AND endedAtMs IS NOT NULL AND id != :excludeId ORDER BY startedAtMs DESC LIMIT 1")
    suspend fun lastFinishedNamed(name: String, excludeId: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_session WHERE endedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_session WHERE endedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
    suspend fun active(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_session WHERE id = :id")
    suspend fun session(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_session WHERE endedAtMs IS NOT NULL ORDER BY startedAtMs DESC")
    fun observeHistory(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_session WHERE endedAtMs IS NOT NULL AND startedAtMs BETWEEN :fromMs AND :toMs")
    fun observeFinishedBetween(fromMs: Long, toMs: Long): Flow<List<WorkoutSessionEntity>>

    @Insert suspend fun insertSession(s: WorkoutSessionEntity): Long
    @Update suspend fun updateSession(s: WorkoutSessionEntity)

    @Query("DELETE FROM workout_session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM workout_set WHERE sessionId = :sessionId ORDER BY exerciseOrder, setIndex")
    fun observeSets(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_set WHERE sessionId = :sessionId ORDER BY exerciseOrder, setIndex")
    suspend fun sets(sessionId: Long): List<WorkoutSetEntity>

    @Query("UPDATE workout_set SET supersetGroup = :group WHERE sessionId = :sessionId AND exerciseOrder IN (:orders)")
    suspend fun setSuperset(sessionId: Long, orders: List<Int>, group: Int?)

    @Insert suspend fun insertSet(s: WorkoutSetEntity): Long
    @Update suspend fun updateSet(s: WorkoutSetEntity)

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("DELETE FROM workout_set WHERE sessionId = :sessionId AND exerciseOrder = :order")
    suspend fun deleteExercise(sessionId: Long, order: Int)

    /** Completed sets of [exerciseId] from the most recent finished sessions, newest first. */
    @Query(
        """SELECT ws.* FROM workout_set ws JOIN workout_session s ON s.id = ws.sessionId
           WHERE ws.exerciseId = :exerciseId AND ws.completed = 1 AND s.endedAtMs IS NOT NULL
           AND s.id IN (SELECT DISTINCT s2.id FROM workout_set w2 JOIN workout_session s2 ON s2.id = w2.sessionId
                        WHERE w2.exerciseId = :exerciseId AND s2.endedAtMs IS NOT NULL ORDER BY s2.startedAtMs DESC LIMIT :sessions)
           ORDER BY s.startedAtMs DESC, ws.setIndex""",
    )
    suspend fun recentSetsFor(exerciseId: String, sessions: Int): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_set WHERE completed = 1 AND completedAtMs BETWEEN :fromMs AND :toMs")
    fun observeCompletedSetsBetween(fromMs: Long, toMs: Long): Flow<List<WorkoutSetEntity>>

    @Transaction
    suspend fun finish(session: WorkoutSessionEntity, emptySetIds: List<Long>) {
        emptySetIds.forEach { deleteSet(it) }
        updateSession(session)
    }
}

@Dao
interface RecordDao {
    @Query("SELECT * FROM personal_record WHERE exerciseId = :exerciseId")
    suspend fun forExercise(exerciseId: String): List<PersonalRecordEntity>

    @Query("SELECT * FROM personal_record ORDER BY achievedAtMs DESC")
    fun observeAll(): Flow<List<PersonalRecordEntity>>

    @Insert suspend fun insertAll(records: List<PersonalRecordEntity>)

    @Query("DELETE FROM personal_record WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: Long)
}

@Dao
interface ApiCacheDao {
    @Query("SELECT * FROM api_cache WHERE `key` = :key")
    suspend fun get(key: String): ApiCacheEntity?

    @Upsert suspend fun put(entry: ApiCacheEntity)

    @Query("SELECT * FROM image_lookup WHERE `query` = :query")
    suspend fun image(query: String): ImageLookupEntity?

    @Upsert suspend fun putImage(entry: ImageLookupEntity)
}
