package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.database.dao.RecordDao
import com.blez.caloriestracker.core.database.dao.WorkoutDao
import com.blez.caloriestracker.core.database.entity.PersonalRecordEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSessionEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSetEntity
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.model.WorkoutSession
import com.blez.caloriestracker.core.model.WorkoutWithSets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRepositoryImpl @Inject constructor(
    private val dao: WorkoutDao,
    private val recordDao: RecordDao,
) : WorkoutRepository {

    override val active: Flow<WorkoutWithSets?> = dao.observeActive().flatMapLatest { s ->
        if (s == null) flowOf(null) else dao.observeSets(s.id).map { sets -> WorkoutWithSets(s.toModel(), sets.map { it.toModel() }) }
    }

    override val history: Flow<List<WorkoutSession>> = dao.observeHistory().map { l -> l.map { it.toModel() } }

    override val records: Flow<List<PersonalRecord>> = recordDao.observeAll().map { l -> l.map { it.toModel() } }

    override fun completedSetsBetween(fromMs: Long, toMs: Long): Flow<List<LoggedSet>> =
        dao.observeCompletedSetsBetween(fromMs, toMs).map { l -> l.map { it.toModel() } }

    override fun kcalBurnedOn(date: java.time.LocalDate): Flow<Int> {
        val zone = java.time.ZoneId.systemDefault()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return dao.observeFinishedBetween(from, to).map { l -> l.sumOf { it.kcal ?: 0 } }
    }

    override suspend fun activeNow(): WorkoutWithSets? = dao.active()?.let { WorkoutWithSets(it.toModel(), dao.sets(it.id).map { s -> s.toModel() }) }

    override suspend fun session(id: Long): WorkoutWithSets? = dao.session(id)?.let { WorkoutWithSets(it.toModel(), dao.sets(id).map { s -> s.toModel() }) }

    override suspend fun start(name: String, nowMs: Long): Long {
        dao.active()?.let { return it.id }
        return dao.insertSession(WorkoutSessionEntity(0, name, nowMs, null, null, null, null, 90, null))
    }

    override suspend fun addExercise(sessionId: Long, exercise: Exercise, sets: Int, weightKg: Double?, reps: Int?, durationSec: Int?) {
        val order = (dao.sets(sessionId).maxOfOrNull { it.exerciseOrder } ?: -1) + 1
        repeat(sets.coerceAtLeast(1)) { i ->
            dao.insertSet(WorkoutSetEntity(0, sessionId, exercise.id, exercise.name, order, i, reps, weightKg, durationSec, null, null, false, false, null))
        }
    }

    override suspend fun addSet(sessionId: Long, exerciseOrder: Int) {
        val existing = dao.sets(sessionId).filter { it.exerciseOrder == exerciseOrder }
        val last = existing.maxByOrNull { it.setIndex } ?: return
        dao.insertSet(last.copy(id = 0, setIndex = last.setIndex + 1, completed = false, completedAtMs = null, rpe = null, rir = null, isWarmup = false))
    }

    override suspend fun updateSet(set: LoggedSet) = dao.updateSet(set.toEntity())
    override suspend fun deleteSet(setId: Long) = dao.deleteSet(setId)
    override suspend fun removeExercise(sessionId: Long, exerciseOrder: Int) = dao.deleteExercise(sessionId, exerciseOrder)

    override suspend fun swapExercise(sessionId: Long, exerciseOrder: Int, exercise: Exercise, weightKg: Double?, reps: Int?, durationSec: Int?) {
        val block = dao.sets(sessionId).filter { it.exerciseOrder == exerciseOrder }
        val open = block.filter { !it.completed }
        if (open.isEmpty()) return
        if (block.none { it.completed }) {
            // Nothing done yet: swap in place so the exercise keeps its position.
            open.forEach { dao.updateSet(it.copy(exerciseId = exercise.id, exerciseName = exercise.name, weightKg = weightKg, reps = reps, durationSec = durationSec, rir = null, rpe = null)) }
        } else {
            // Some sets done: those stay; the rest move to the alternative at the end.
            open.forEach { dao.deleteSet(it.id) }
            addExercise(sessionId, exercise, open.size, weightKg, reps, durationSec)
        }
    }

    override suspend fun setSuperset(sessionId: Long, exerciseOrders: List<Int>, group: Int?) = dao.setSuperset(sessionId, exerciseOrders, group)

    override suspend fun lastFinishedNamed(name: String, excludeId: Long): WorkoutWithSets? {
        val s = dao.lastFinishedNamed(name, excludeId) ?: return null
        return session(s.id)
    }

    override suspend fun setRest(sessionId: Long, restEndsAtMs: Long?, restSeconds: Int?) {
        val s = dao.session(sessionId) ?: return
        dao.updateSession(s.copy(restEndsAtMs = restEndsAtMs, restSeconds = restSeconds ?: s.restSeconds))
    }

    override suspend fun recentSetsFor(exerciseId: String, sessions: Int): List<List<LoggedSet>> =
        dao.recentSetsFor(exerciseId, sessions).groupBy { it.sessionId }.values.map { l -> l.map { it.toModel() } }

    override suspend fun recordsFor(exerciseId: String): List<PersonalRecord> = recordDao.forExercise(exerciseId).map { it.toModel() }

    override suspend fun saveRecords(records: List<PersonalRecord>) = recordDao.insertAll(records.map { it.toEntity() })

    override suspend fun finish(sessionId: Long, endedAtMs: Long, kcal: Int, volumeKg: Double) {
        val s = dao.session(sessionId) ?: return
        val empty = dao.sets(sessionId).filter { !it.completed }.map { it.id }
        dao.finish(s.copy(endedAtMs = endedAtMs, kcal = kcal, volumeKg = volumeKg, restEndsAtMs = null), empty)
    }

    override suspend fun discard(sessionId: Long) {
        recordDao.deleteForSession(sessionId)
        dao.deleteSession(sessionId)
    }

    override suspend fun logCardio(type: com.blez.caloriestracker.core.model.CardioType, minutes: Int, distanceKm: Double?, kcal: Int, endedAtMs: Long) {
        val start = endedAtMs - minutes * 60_000L
        val id = dao.insertSession(
            WorkoutSessionEntity(0, type.label, start, endedAtMs, distanceKm?.let { "%.2f km".format(it) }, kcal, 0.0, 0, null),
        )
        dao.insertSet(WorkoutSetEntity(0, id, "cardio_${type.name.lowercase()}", type.label, 0, 0, null, null, minutes * 60, null, null, false, true, endedAtMs))
    }

    override suspend fun deleteSession(sessionId: Long) {
        recordDao.deleteForSession(sessionId)
        dao.deleteSession(sessionId)
    }

    private fun WorkoutSessionEntity.toModel() = WorkoutSession(id, name, startedAtMs, endedAtMs, notes, kcal, volumeKg, restSeconds, restEndsAtMs)
    private fun WorkoutSetEntity.toModel() = LoggedSet(id, sessionId, exerciseId, exerciseName, exerciseOrder, setIndex, reps, weightKg, durationSec, rpe, rir, isWarmup, completed, completedAtMs, supersetGroup)
    private fun LoggedSet.toEntity() = WorkoutSetEntity(id, sessionId, exerciseId, exerciseName, exerciseOrder, setIndex, reps, weightKg, durationSec, rpe, rir, isWarmup, completed, completedAtMs, supersetGroup)
    private fun PersonalRecordEntity.toModel() = PersonalRecord(id, exerciseId, exerciseName, runCatching { PrType.valueOf(type) }.getOrDefault(PrType.WEIGHT), value, weightKg, reps, sessionId, achievedAtMs)
    private fun PersonalRecord.toEntity() = PersonalRecordEntity(0, exerciseId, exerciseName, type.name, value, weightKg, reps, sessionId, achievedAtMs)
}
