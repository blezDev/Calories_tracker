package com.blez.caloriestracker

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymBuddyApp : Application(), SingletonImageLoader.Factory {
    @Inject lateinit var waterReminder: WaterReminderScheduler
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var okHttp: OkHttpClient
    @Inject lateinit var initializers: Set<@JvmSuppressWildcards AppInitializer>

    /** Exercise images/GIFs download once and are served from disk afterwards. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttp })) }
        .diskCache {
            DiskCache.Builder().directory(context.cacheDir.resolve("images").toOkioPath()).maxSizeBytes(250L * 1024 * 1024).build()
        }
        .crossfade(true)
        .build()

    override fun onCreate() {
        // A restore staged by "Import backup" is swapped in before Room/DataStore open anything.
        com.blez.caloriestracker.core.data.repository.BackupStaging.applyStaged(this)
        super.onCreate()
        // Alarms can be lost (force-stop, OEM battery savers): re-plan the next water reminder on every start.
        appScope.launch { runCatching { waterReminder.reschedule() } }
        initializers.forEach { runCatching { it.onAppStart() } }
    }
}
