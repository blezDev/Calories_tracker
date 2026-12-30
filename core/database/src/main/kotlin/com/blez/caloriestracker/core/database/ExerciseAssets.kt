package com.blez.caloriestracker.core.database

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Raw exercise record as stored in assets/exercises*.json (synced by scripts/sync_exercises.py). */
@Serializable
data class ExerciseJson(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val imageUrlHd: String? = null,
    val videoUrl: String? = null,
    val bodyParts: List<String> = emptyList(),
    val equipments: List<String> = emptyList(),
    val type: String? = null,
    val targetMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val overview: String? = null,
    val instructions: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    val related: List<String> = emptyList(),
    val category: String = "isolation",
)

/** Reads the bundled exercise library once and keeps it in memory (~220 items). */
@Singleton
class ExerciseAssets @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cache: Pair<List<ExerciseJson>, List<ExerciseJson>>? = null

    /** (ExerciseDB-synced, built-in core lifts). */
    suspend fun load(): Pair<List<ExerciseJson>, List<ExerciseJson>> = mutex.withLock {
        cache ?: withContext(Dispatchers.IO) {
            fun read(name: String) = context.assets.open(name).bufferedReader().use { json.decodeFromString<List<ExerciseJson>>(it.readText()) }
            (read("exercises.json") to read("exercises_builtin.json")).also { cache = it }
        }
    }
}
