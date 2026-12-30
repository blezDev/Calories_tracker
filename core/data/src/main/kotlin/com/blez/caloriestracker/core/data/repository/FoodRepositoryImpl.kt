package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.database.FoodSeeder
import com.blez.caloriestracker.core.database.dao.FoodDao
import com.blez.caloriestracker.core.database.entity.FoodEntity
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.FoodCategory
import com.blez.caloriestracker.core.model.PlateSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

internal class FoodRepositoryImpl @Inject constructor(
    private val dao: FoodDao,
    private val seeder: FoodSeeder,
) : FoodRepository {
    override val foods: Flow<List<Food>> = dao.observeAll()
        .onStart { seeder.ensureSeeded() }
        .map { list -> list.map { it.toModel() } }

    override val usage: Flow<Map<Long, Int>> = dao.observeUsage().map { rows -> rows.associate { it.foodId to it.count } }

    override suspend fun addCustomFood(food: Food): Long = dao.insert(food.toEntity().copy(id = 0, isCustom = true))

    override suspend fun addAlias(foodId: Long, alias: String) {
        val entity = dao.byId(foodId) ?: return
        val aliases = (entity.aliases.split('|').filter { it.isNotBlank() } + alias.trim()).distinct()
        dao.updateAliases(foodId, aliases.joinToString("|"))
    }
}

internal fun FoodEntity.toModel() = Food(
    id = id,
    name = name,
    aliases = aliases.split('|').filter { it.isNotBlank() },
    portionLabel = portionLabel,
    portionGrams = portionGrams,
    kcal = kcal,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    category = runCatching { FoodCategory.valueOf(category) }.getOrDefault(FoodCategory.OTHER),
    plateSlot = runCatching { PlateSlot.valueOf(plateSlot) }.getOrDefault(PlateSlot.SIDE),
    isVeg = isVeg,
    isCustom = isCustom,
)

internal fun Food.toEntity() = FoodEntity(
    id = id, name = name, aliases = aliases.joinToString("|"), portionLabel = portionLabel, portionGrams = portionGrams,
    kcal = kcal, proteinG = proteinG, carbsG = carbsG, fatG = fatG, category = category.name,
    plateSlot = plateSlot.name, isVeg = isVeg, isCustom = isCustom,
)
