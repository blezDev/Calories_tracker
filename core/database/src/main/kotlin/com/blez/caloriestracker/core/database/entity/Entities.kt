package com.blez.caloriestracker.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "food")
data class FoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Pipe-separated aliases, e.g. "chapati|phulka". */
    val aliases: String,
    val portionLabel: String,
    val portionGrams: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val category: String,
    val plateSlot: String,
    val isVeg: Boolean,
    val isCustom: Boolean = false,
)

@Entity(tableName = "meal_entry", indices = [Index("dateIso"), Index("foodId")])
data class MealEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val mealType: String,
    val foodId: Long,
    val foodName: String,
    val portions: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val loggedAtEpochMs: Long,
)

@Entity(tableName = "water_log", indices = [Index("dateIso")])
data class WaterLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val loggedAtIso: String,
    val ml: Int,
)

@Entity(tableName = "weigh_in")
data class WeighInEntity(
    @PrimaryKey val dateIso: String,
    val weightKg: Double,
)

data class FoodUsage(val foodId: Long, val count: Int)
