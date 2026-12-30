package com.blez.caloriestracker

import com.blez.caloriestracker.core.common.ApiKeys
import com.blez.caloriestracker.core.common.AppInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun appInfo(): AppInfo = object : AppInfo {
        override val versionName = BuildConfig.VERSION_NAME
        override val versionCode = BuildConfig.VERSION_CODE
        override val githubRepo = BuildConfig.GITHUB_REPO
        override val isDebug = BuildConfig.DEBUG
    }

    @Provides
    @Singleton
    fun apiKeys(): ApiKeys = object : ApiKeys {
        override val exerciseDb = BuildConfig.EXERCISEDB_API_KEY
        override val unsplash = BuildConfig.UNSPLASH_ACCESS_KEY
        override val pixabay = BuildConfig.PIXABAY_API_KEY
        override val recipeApi = BuildConfig.RECIPE_API_KEY
    }
}
