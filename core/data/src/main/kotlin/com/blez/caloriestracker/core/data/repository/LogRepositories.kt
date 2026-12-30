package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.database.dao.MealDao
import com.blez.caloriestracker.core.database.dao.WaterDao
import com.blez.caloriestracker.core.database.dao.WeighInDao
import com.blez.caloriestracker.core.database.entity.MealEntryEntity
import com.blez.caloriestracker.core.database.entity.WaterLogEntity
import com.blez.caloriestracker.core.database.entity.WeighInEntity
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.WeighIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

internal class MealRepositoryImpl @Inject constructor(private val dao: MealDao) : MealRepository {
    override fun entriesFor(date: LocalDate): Flow<List<MealEntry>> =
        dao.observeFor(date.toString()).map { rows -> rows.map { it.toModel() } }

    override suspend fun add(entries: List<MealEntry>) = dao.insertAll(entries.map { it.toEntity() })

    override suspend fun remove(entryId: Long) = dao.delete(entryId)

    override fun dayLogs(from: LocalDate, to: LocalDate): Flow<List<com.blez.caloriestracker.core.model.DayLog>> =
        dao.dayStats(from.toString(), to.toString()).map { rows ->
            rows.map { com.blez.caloriestracker.core.model.DayLog(LocalDate.parse(it.dateIso), it.meals, it.kcal, it.protein, it.firstMs) }
        }

    override suspend fun topFoods(from: LocalDate, to: LocalDate, limit: Int): List<Pair<String, Int>> =
        dao.topFoods(from.toString(), to.toString(), limit).map { it.name to it.n }

    private fun MealEntryEntity.toModel() = MealEntry(
        id, LocalDate.parse(dateIso), MealType.valueOf(mealType), foodId, foodName, portions, kcal, proteinG, carbsG, fatG, loggedAtEpochMs,
    )

    private fun MealEntry.toEntity() = MealEntryEntity(
        0, date.toString(), mealType.name, foodId, foodName, portions, kcal, proteinG, carbsG, fatG, loggedAtEpochMs,
    )
}

internal class WaterRepositoryImpl @Inject constructor(private val dao: WaterDao) : WaterRepository {
    override fun totalMlFor(date: LocalDate) = dao.observeTotal(date.toString())
    override fun glassesFor(date: LocalDate) = dao.observeCount(date.toString())
    override suspend fun add(ml: Int, at: LocalDateTime) =
        dao.insert(WaterLogEntity(dateIso = at.toLocalDate().toString(), loggedAtIso = at.toString(), ml = ml))
    override suspend fun removeLast(date: LocalDate) = dao.deleteLast(date.toString())
    override suspend fun lastLogAt(): LocalDateTime? = dao.lastLoggedAt()?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    override suspend fun totalMlOn(date: LocalDate): Int = dao.total(date.toString())
    override fun dayTotals(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Int>> =
        dao.dayTotals(from.toString(), to.toString()).map { rows -> rows.associate { LocalDate.parse(it.dateIso) to it.ml } }
}

internal class WeightRepositoryImpl @Inject constructor(private val dao: WeighInDao) : WeightRepository {
    override val weighIns: Flow<List<WeighIn>> =
        dao.observeAll().map { rows -> rows.map { WeighIn(LocalDate.parse(it.dateIso), it.weightKg) } }
    override suspend fun log(weighIn: WeighIn) = dao.upsert(WeighInEntity(weighIn.date.toString(), weighIn.weightKg))
}
