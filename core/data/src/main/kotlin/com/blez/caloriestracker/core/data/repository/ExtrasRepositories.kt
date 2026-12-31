package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.ExtrasDao
import com.blez.caloriestracker.core.database.dao.MealDao
import com.blez.caloriestracker.core.database.entity.CaffeineEntity
import com.blez.caloriestracker.core.database.entity.FastSessionEntity
import com.blez.caloriestracker.core.database.entity.MealEntryEntity
import com.blez.caloriestracker.core.database.entity.MealPlanEntity
import com.blez.caloriestracker.core.database.entity.SupplementDoseEntity
import com.blez.caloriestracker.core.domain.repository.CaffeineRepository
import com.blez.caloriestracker.core.domain.repository.FastingRepository
import com.blez.caloriestracker.core.domain.repository.MealPlanRepository
import com.blez.caloriestracker.core.domain.repository.SupplementRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.CaffeineEntry
import com.blez.caloriestracker.core.model.FastSession
import com.blez.caloriestracker.core.model.MealPlanSlot
import com.blez.caloriestracker.core.model.MealType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

internal class FastingRepositoryImpl @Inject constructor(private val dao: ExtrasDao) : FastingRepository {
    override val sessions: Flow<List<FastSession>> = dao.fasts().map { l -> l.map { it.toModel() } }
    override suspend fun active(): FastSession? = dao.activeFast()?.toModel()
    override suspend fun start(targetHours: Int, plan: String, startMs: Long): Long {
        dao.activeFast()?.let { dao.endFast(it.id, startMs) }
        return dao.insertFast(FastSessionEntity(startMs = startMs, endMs = null, targetHours = targetHours, plan = plan))
    }
    override suspend fun end(id: Long, endMs: Long) = dao.endFast(id, endMs)
    override suspend fun delete(id: Long) = dao.deleteFast(id)
    private fun FastSessionEntity.toModel() = FastSession(id, startMs, endMs, targetHours, plan)
}

internal class SupplementRepositoryImpl @Inject constructor(
    private val dao: ExtrasDao,
    private val meals: MealDao,
    private val users: UserRepository,
    private val time: TimeProvider,
) : SupplementRepository {
    override fun taken(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Set<String>>> =
        dao.doses(from.toEpochDay(), to.toEpochDay()).map { l ->
            l.groupBy({ LocalDate.ofEpochDay(it.epochDay) }, { it.supplementId }).mapValues { it.value.toSet() }
        }

    override suspend fun toggle(supplementId: String, date: LocalDate) {
        val day = date.toEpochDay()
        val existing = dao.dose(supplementId, day)
        if (existing != null) {
            existing.mealEntryId?.let { meals.delete(it) }
            dao.deleteDose(existing.id)
            return
        }
        val s = users.settings.first().supplements.orEmpty().firstOrNull { it.id == supplementId } ?: return
        val now = time.nowMs()
        val mealId = if (s.kcal > 0 || s.proteinG > 0) meals.insertOne(
            MealEntryEntity(
                dateIso = date.toString(), mealType = MealType.SNACK.name,
                // Stable negative id per supplement, like logged recipes.
                foodId = -(("supp:" + s.id).hashCode().toLong() and 0x7fffffffL) - 1,
                foodName = s.name, portions = 1.0, kcal = s.kcal, proteinG = s.proteinG, carbsG = s.carbsG, fatG = s.fatG,
                loggedAtEpochMs = now,
            ),
        ) else null
        dao.insertDose(SupplementDoseEntity(supplementId = supplementId, epochDay = day, takenAtMs = now, mealEntryId = mealId))
    }
}

internal class CaffeineRepositoryImpl @Inject constructor(private val dao: ExtrasDao) : CaffeineRepository {
    override fun since(fromMs: Long): Flow<List<CaffeineEntry>> = dao.caffeineSince(fromMs).map { l -> l.map { CaffeineEntry(it.id, it.atMs, it.mg, it.label) } }
    override suspend fun add(mg: Int, label: String, atMs: Long) { dao.insertCaffeine(CaffeineEntity(atMs = atMs, mg = mg, label = label)) }
    override suspend fun remove(id: Long) = dao.deleteCaffeine(id)
}

internal class MealPlanRepositoryImpl @Inject constructor(private val dao: ExtrasDao) : MealPlanRepository {
    override fun week(start: LocalDate): Flow<List<MealPlanSlot>> =
        dao.plan(start.toEpochDay(), start.toEpochDay() + 6).map { l ->
            l.mapNotNull { e -> runCatching { MealPlanSlot(e.id, e.epochDay, MealType.valueOf(e.mealType), e.recipeId, e.servings) }.getOrNull() }
        }
    override suspend fun add(date: LocalDate, mealType: MealType, recipeId: String, servings: Double) {
        dao.insertPlan(MealPlanEntity(epochDay = date.toEpochDay(), mealType = mealType.name, recipeId = recipeId, servings = servings))
    }
    override suspend fun remove(id: Long) = dao.deletePlan(id)
    override suspend fun clearWeek(start: LocalDate) = dao.clearPlan(start.toEpochDay(), start.toEpochDay() + 6)
}

internal class DebriefRepositoryImpl @Inject constructor(private val dao: ExtrasDao, private val time: TimeProvider) :
    com.blez.caloriestracker.core.domain.repository.DebriefRepository {
    override val all: Flow<Map<Long, List<String>>> = dao.debriefs().map { l -> l.associate { it.sessionId to it.text.lines().filter(String::isNotBlank) } }
    override suspend fun get(sessionId: Long): List<String>? = dao.debrief(sessionId)?.text?.lines()?.filter(String::isNotBlank)
    override suspend fun save(sessionId: Long, lines: List<String>, smart: Boolean) =
        dao.upsertDebrief(com.blez.caloriestracker.core.database.entity.WorkoutDebriefEntity(sessionId, lines.joinToString("\n"), smart, time.nowMs()))
}

internal class LearnedDishRepositoryImpl @Inject constructor(private val dao: ExtrasDao, private val time: TimeProvider) :
    com.blez.caloriestracker.core.domain.repository.LearnedDishRepository {
    override val dishes = dao.learnedDishes().map { l ->
        l.map { com.blez.caloriestracker.core.domain.calc.RestaurantEstimator.Dish(it.name, listOf(it.key), it.portion, it.kcalLow, it.kcalHigh, it.proteinG, it.carbsG, it.fatG, learned = true) }
    }
    override suspend fun save(dish: com.blez.caloriestracker.core.domain.calc.RestaurantEstimator.Dish) = dao.upsertLearned(
        com.blez.caloriestracker.core.database.entity.LearnedDishEntity(
            dish.name.lowercase().trim(), dish.name, dish.portion, dish.kcalLow, dish.kcalHigh, dish.proteinG, dish.carbsG, dish.fatG, time.nowMs(),
        ),
    )
    override suspend fun delete(name: String) = dao.deleteLearned(name.lowercase().trim())
}
