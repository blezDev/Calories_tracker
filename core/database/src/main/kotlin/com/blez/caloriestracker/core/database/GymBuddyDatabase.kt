package com.blez.caloriestracker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.blez.caloriestracker.core.database.dao.FoodDao
import com.blez.caloriestracker.core.database.dao.MealDao
import com.blez.caloriestracker.core.database.dao.WaterDao
import com.blez.caloriestracker.core.database.dao.WeighInDao
import com.blez.caloriestracker.core.database.entity.FoodEntity
import com.blez.caloriestracker.core.database.entity.MealEntryEntity
import com.blez.caloriestracker.core.database.entity.WaterLogEntity
import com.blez.caloriestracker.core.database.entity.WeighInEntity

/**
 * Version history (add a Migration in DatabaseModule for every bump; never use destructive migration):
 * 1 – food, meal_entry, water_log, weigh_in
 */
@Database(
    entities = [FoodEntity::class, MealEntryEntity::class, WaterLogEntity::class, WeighInEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class GymBuddyDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao
    abstract fun mealDao(): MealDao
    abstract fun waterDao(): WaterDao
    abstract fun weighInDao(): WeighInDao
}
