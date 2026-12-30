package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.InjuryDao
import com.blez.caloriestracker.core.database.entity.InjuryCheckInEntity
import com.blez.caloriestracker.core.database.entity.InjuryEntity
import com.blez.caloriestracker.core.domain.repository.InjuryRepository
import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.Injury
import com.blez.caloriestracker.core.model.InjuryCheckIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class InjuryRepositoryImpl @Inject constructor(
    private val dao: InjuryDao,
    private val time: TimeProvider,
) : InjuryRepository {
    override val injuries: Flow<List<Injury>> = combine(dao.observe(), dao.observeCheckIns()) { list, checks ->
        val byInjury = checks.groupBy { it.injuryId }
        list.mapNotNull { it.toModel(byInjury[it.id].orEmpty()) }
    }

    override suspend fun open(): List<Injury> = injuries.first().filter { it.isOpen }

    override suspend fun add(area: BodyArea, pain: Int, expectedDays: Int, notes: String): Long =
        dao.insert(InjuryEntity(0, area.key, pain.coerceIn(1, 5), today(), expectedDays.coerceAtLeast(1), notes.trim(), null))

    override suspend fun checkIn(id: Long, pain: Int) {
        val day = today()
        dao.upsertCheckIn(InjuryCheckInEntity(0, id, day, pain.coerceIn(0, 5)))
        if (pain <= 0) dao.close(id, day)
    }

    override suspend fun close(id: Long) = dao.close(id, today())
    override suspend fun reopen(id: Long) = dao.close(id, null)
    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun autoClose() {
        val day = today()
        dao.open().filter { day >= it.startEpochDay + it.expectedDays }.forEach { dao.close(it.id, it.startEpochDay + it.expectedDays) }
    }

    private fun today() = time.today().toEpochDay()

    private fun InjuryEntity.toModel(checks: List<InjuryCheckInEntity>): Injury? {
        val a = BodyArea.fromKey(area) ?: return null
        return Injury(id, a, pain, startEpochDay, expectedDays, notes, closedEpochDay, checks.map { InjuryCheckIn(it.epochDay, it.pain) })
    }
}
