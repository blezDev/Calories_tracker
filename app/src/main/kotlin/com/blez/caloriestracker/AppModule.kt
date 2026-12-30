package com.blez.caloriestracker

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
}
