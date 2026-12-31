package com.blez.caloriestracker.core.data.di

import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.common.Dispatcher
import com.blez.caloriestracker.core.common.GbDispatcher
import com.blez.caloriestracker.core.common.SystemTimeProvider
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.data.repository.FoodRepositoryImpl
import com.blez.caloriestracker.core.data.repository.MealRepositoryImpl
import com.blez.caloriestracker.core.data.repository.UpdateRepositoryImpl
import com.blez.caloriestracker.core.data.repository.UserRepositoryImpl
import com.blez.caloriestracker.core.data.repository.WaterRepositoryImpl
import com.blez.caloriestracker.core.data.repository.WeightRepositoryImpl
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UpdateRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds @Singleton abstract fun user(impl: UserRepositoryImpl): UserRepository
    @Binds @Singleton abstract fun backup(impl: com.blez.caloriestracker.core.data.repository.BackupRepositoryImpl): com.blez.caloriestracker.core.domain.repository.BackupRepository
    @Binds @Singleton abstract fun food(impl: FoodRepositoryImpl): FoodRepository
    @Binds @Singleton abstract fun meal(impl: MealRepositoryImpl): MealRepository
    @Binds @Singleton abstract fun water(impl: WaterRepositoryImpl): WaterRepository
    @Binds @Singleton abstract fun weight(impl: WeightRepositoryImpl): WeightRepository
    @Binds @Singleton abstract fun update(impl: UpdateRepositoryImpl): UpdateRepository
    @Binds @Singleton abstract fun exercises(impl: com.blez.caloriestracker.core.data.repository.ExerciseRepositoryImpl): com.blez.caloriestracker.core.domain.repository.ExerciseRepository
    @Binds @Singleton abstract fun workouts(impl: com.blez.caloriestracker.core.data.repository.WorkoutRepositoryImpl): com.blez.caloriestracker.core.domain.repository.WorkoutRepository

    @Binds @Singleton abstract fun recipes(impl: com.blez.caloriestracker.core.data.repository.RecipeRepositoryImpl): com.blez.caloriestracker.core.domain.repository.RecipeRepository
    @Binds @Singleton abstract fun pantry(impl: com.blez.caloriestracker.core.data.repository.PantryRepositoryImpl): com.blez.caloriestracker.core.domain.repository.PantryRepository
    @Binds @Singleton abstract fun injuries(impl: com.blez.caloriestracker.core.data.repository.InjuryRepositoryImpl): com.blez.caloriestracker.core.domain.repository.InjuryRepository
    @Binds @Singleton abstract fun bodyPhotos(impl: com.blez.caloriestracker.core.data.repository.BodyPhotoRepositoryImpl): com.blez.caloriestracker.core.domain.repository.BodyPhotoRepository

    @Binds @Singleton abstract fun fasting(impl: com.blez.caloriestracker.core.data.repository.FastingRepositoryImpl): com.blez.caloriestracker.core.domain.repository.FastingRepository
    @Binds @Singleton abstract fun supplements(impl: com.blez.caloriestracker.core.data.repository.SupplementRepositoryImpl): com.blez.caloriestracker.core.domain.repository.SupplementRepository
    @Binds @Singleton abstract fun caffeine(impl: com.blez.caloriestracker.core.data.repository.CaffeineRepositoryImpl): com.blez.caloriestracker.core.domain.repository.CaffeineRepository
    @Binds @Singleton abstract fun debriefs(impl: com.blez.caloriestracker.core.data.repository.DebriefRepositoryImpl): com.blez.caloriestracker.core.domain.repository.DebriefRepository
    @Binds @Singleton abstract fun learnedDishes(impl: com.blez.caloriestracker.core.data.repository.LearnedDishRepositoryImpl): com.blez.caloriestracker.core.domain.repository.LearnedDishRepository
    @Binds @Singleton abstract fun mealPlan(impl: com.blez.caloriestracker.core.data.repository.MealPlanRepositoryImpl): com.blez.caloriestracker.core.domain.repository.MealPlanRepository
    @Binds @Singleton abstract fun barcode(impl: com.blez.caloriestracker.core.data.remote.BarcodeLookupImpl): com.blez.caloriestracker.core.domain.repository.BarcodeLookup

    @Binds @dagger.multibindings.IntoSet
    abstract fun remoteRefresh(impl: com.blez.caloriestracker.core.data.remote.RemoteRefresh): com.blez.caloriestracker.core.common.AppInitializer

    companion object {
        @Provides @Singleton fun time(): TimeProvider = SystemTimeProvider()

        @Provides @Dispatcher(GbDispatcher.IO) fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
        @Provides @Dispatcher(GbDispatcher.DEFAULT) fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

        @Provides @Singleton @ApplicationScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
