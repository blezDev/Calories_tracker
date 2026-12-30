package com.blez.caloriestracker.core.data.remote

import android.util.Log
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.data.repository.ExerciseRepositoryImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shortly after start: the monthly ExerciseDB check and photos for exercises that have none. Offline is fine: it tries again next start. */
internal class RemoteRefresh @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    private val remote: ExerciseRemote,
    private val exercises: ExerciseRepositoryImpl,
) : AppInitializer {
    override fun onAppStart() {
        scope.launch {
            delay(5_000) // stay out of the way of the first screen
            runCatching { remote.refreshCatalogue() }
                .onSuccess { if ((it ?: 0) > 0) exercises.invalidate() }
                .onFailure { Log.i(TAG, "ExerciseDB check skipped: ${it.javaClass.simpleName}") }
            runCatching { exercises.fillMissingPhotos() }
                .onFailure { Log.i(TAG, "Photo lookup skipped: ${it.javaClass.simpleName}") }
        }
    }

    private companion object { const val TAG = "RemoteRefresh" }
}
