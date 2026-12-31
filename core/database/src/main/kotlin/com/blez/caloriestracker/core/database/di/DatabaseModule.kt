package com.blez.caloriestracker.core.database.di

import android.content.Context
import androidx.room.Room
import com.blez.caloriestracker.core.database.GymBuddyDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): GymBuddyDatabase =
        Room.databaseBuilder(context, GymBuddyDatabase::class.java, "gym-buddy.db")
            // .addMigrations(MIGRATION_1_2, …) — add one per version bump.
            .build()

    @Provides fun foodDao(db: GymBuddyDatabase) = db.foodDao()
    @Provides fun mealDao(db: GymBuddyDatabase) = db.mealDao()
    @Provides fun waterDao(db: GymBuddyDatabase) = db.waterDao()
    @Provides fun weighInDao(db: GymBuddyDatabase) = db.weighInDao()
    @Provides fun workoutDao(db: GymBuddyDatabase) = db.workoutDao()
    @Provides fun recordDao(db: GymBuddyDatabase) = db.recordDao()
    @Provides fun apiCacheDao(db: GymBuddyDatabase) = db.apiCacheDao()
    @Provides fun bodyPhotoDao(db: GymBuddyDatabase) = db.bodyPhotoDao()
    @Provides fun injuryDao(db: GymBuddyDatabase) = db.injuryDao()
    @Provides fun pantryDao(db: GymBuddyDatabase) = db.pantryDao()
    @Provides fun extrasDao(db: GymBuddyDatabase) = db.extrasDao()
}
