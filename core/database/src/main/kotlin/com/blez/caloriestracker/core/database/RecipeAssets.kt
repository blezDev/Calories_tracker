package com.blez.caloriestracker.core.database

import android.content.Context
import com.blez.caloriestracker.core.model.Recipe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Bundled air-fryer recipes (assets/recipes.json, built by scripts/build_recipes.py). */
@Singleton
class RecipeAssets @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cache: List<Recipe>? = null

    suspend fun load(): List<Recipe> = mutex.withLock {
        cache ?: withContext(Dispatchers.IO) {
            context.assets.open("recipes.json").bufferedReader().use { json.decodeFromString<List<Recipe>>(it.readText()) }
        }.also { cache = it }
    }
}
