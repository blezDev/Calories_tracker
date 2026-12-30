package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.PantryDao
import com.blez.caloriestracker.core.database.entity.PantryEntity
import com.blez.caloriestracker.core.domain.calc.PantryVocab
import com.blez.caloriestracker.core.domain.repository.PantryRepository
import com.blez.caloriestracker.core.model.PantryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class PantryRepositoryImpl @Inject constructor(
    private val dao: PantryDao,
    private val time: TimeProvider,
) : PantryRepository {
    override val items: Flow<List<PantryItem>> = dao.observe().map { l -> l.map { PantryItem(it.id, it.name, it.key, it.quantity, it.expiresEpochDay, it.addedEpochDay) } }

    override suspend fun add(name: String, quantity: String?, expiresEpochDay: Long?): Long =
        dao.insert(PantryEntity(0, name.trim().replaceFirstChar { it.uppercase() }, PantryVocab.keyFor(name), quantity?.takeIf { it.isNotBlank() }, expiresEpochDay, time.today().toEpochDay()))

    override suspend fun update(item: PantryItem) =
        dao.update(PantryEntity(item.id, item.name, PantryVocab.keyFor(item.name), item.quantity, item.expiresEpochDay, item.addedEpochDay))

    override suspend fun remove(id: Long) = dao.delete(id)
    override suspend fun useUp(keys: Collection<String>) = dao.deleteKeys(keys.toList())
}
