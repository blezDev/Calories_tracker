package com.blez.caloriestracker.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import com.blez.caloriestracker.core.database.dao.ApiCacheDao
import com.blez.caloriestracker.core.database.dao.BodyPhotoDao
import com.blez.caloriestracker.core.database.entity.BodyPhotoEntity
import com.blez.caloriestracker.core.database.entity.InjuryCheckInEntity
import com.blez.caloriestracker.core.database.entity.InjuryEntity
import com.blez.caloriestracker.core.database.dao.RecordDao
import com.blez.caloriestracker.core.database.dao.WorkoutDao
import com.blez.caloriestracker.core.database.entity.ApiCacheEntity
import com.blez.caloriestracker.core.database.entity.ImageLookupEntity
import com.blez.caloriestracker.core.database.entity.PersonalRecordEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSessionEntity
import com.blez.caloriestracker.core.database.entity.WorkoutSetEntity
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
 * 2 – workout_session, workout_set, personal_record, api_cache, image_lookup (auto-migration: new tables only)
 * 3 – body_photo (auto-migration: new table only)
 * 4 – injury, injury_checkin (auto-migration: new tables only)
 * 5 – workout_set.supersetGroup (auto-migration: nullable column)
 * 6 – pantry_item (auto-migration: new table only)
 * 7 – fast_session, supplement_dose, caffeine_log, meal_plan (auto-migration: new tables only)
 */
@Database(
    entities = [
        FoodEntity::class, MealEntryEntity::class, WaterLogEntity::class, WeighInEntity::class,
        WorkoutSessionEntity::class, WorkoutSetEntity::class, PersonalRecordEntity::class,
        ApiCacheEntity::class, ImageLookupEntity::class, BodyPhotoEntity::class,
        InjuryEntity::class, InjuryCheckInEntity::class, com.blez.caloriestracker.core.database.entity.PantryEntity::class,
        com.blez.caloriestracker.core.database.entity.FastSessionEntity::class, com.blez.caloriestracker.core.database.entity.SupplementDoseEntity::class,
        com.blez.caloriestracker.core.database.entity.CaffeineEntity::class, com.blez.caloriestracker.core.database.entity.MealPlanEntity::class,
        com.blez.caloriestracker.core.database.entity.WorkoutDebriefEntity::class, com.blez.caloriestracker.core.database.entity.LearnedDishEntity::class,
    ],
    version = 8,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8)],
)
abstract class GymBuddyDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao
    abstract fun mealDao(): MealDao
    abstract fun waterDao(): WaterDao
    abstract fun weighInDao(): WeighInDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun recordDao(): RecordDao
    abstract fun apiCacheDao(): ApiCacheDao
    abstract fun bodyPhotoDao(): BodyPhotoDao
    abstract fun injuryDao(): com.blez.caloriestracker.core.database.dao.InjuryDao
    abstract fun pantryDao(): com.blez.caloriestracker.core.database.dao.PantryDao
    abstract fun extrasDao(): com.blez.caloriestracker.core.database.dao.ExtrasDao
}
