package com.blez.caloriestracker.core.database

import android.content.Context
import com.blez.caloriestracker.core.database.dao.FoodDao
import com.blez.caloriestracker.core.database.entity.FoodEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Loads the bundled Indian food list (assets/foods.json) into Room the first time it's needed. */
@Singleton
class FoodSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val foodDao: FoodDao,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun ensureSeeded() = mutex.withLock {
        if (foodDao.count() > 0) return@withLock
        val text = context.assets.open("foods.json").bufferedReader().use { it.readText() }
        val seed = json.decodeFromString<List<SeedFood>>(text)
        foodDao.insertAll(seed.map { it.toEntity() })
    }

    @Serializable
    private data class SeedFood(
        val id: Long,
        val name: String,
        val aliases: List<String>,
        val portionLabel: String,
        val portionGrams: Double,
        val kcal: Double,
        val proteinG: Double,
        val carbsG: Double,
        val fatG: Double,
        val category: String,
        val plateSlot: String,
        val isVeg: Boolean,
    ) {
        fun toEntity() = FoodEntity(
            id = id, name = name, aliases = aliases.joinToString("|"), portionLabel = portionLabel,
            portionGrams = portionGrams, kcal = kcal, proteinG = proteinG, carbsG = carbsG, fatG = fatG,
            category = category, plateSlot = plateSlot, isVeg = isVeg,
        )
    }
}
