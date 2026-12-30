package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.database.ExerciseAssets
import com.blez.caloriestracker.core.database.ExerciseJson
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.ExerciseCategory
import com.blez.caloriestracker.core.model.ExerciseSource
import com.blez.caloriestracker.core.data.remote.ExerciseRemote
import com.blez.caloriestracker.core.data.remote.ImageLookup
import com.blez.caloriestracker.core.model.ImageHit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ExerciseRepositoryImpl @Inject constructor(
    private val assets: ExerciseAssets,
    private val remote: ExerciseRemote,
    private val images: ImageLookup,
) : ExerciseRepository {
    @Volatile private var cache: List<Exercise>? = null

    override suspend fun all(): List<Exercise> = cache ?: run {
        val (synced, builtin) = assets.load()
        // Built-in staples first in name collisions; ExerciseDB names are often "Pull up"/"Pull-up" duplicates.
        // Exercises ExerciseDB added after this build was made come from the local API cache.
        val list = (builtin.map { it.toModel(ExerciseSource.BUILTIN) } + synced.map { it.toModel(ExerciseSource.EXERCISEDB) } +
            remote.cachedExtras().map { it.toModel(ExerciseSource.EXERCISEDB) })
            .distinctBy { it.id }
            .map { e -> if (e.imageUrl != null) e else withPhoto(e, images.cached(photoQuery(e))) }
            .sortedBy { it.name.lowercase() }
        cache = list
        list
    }

    /** Drops the in-memory list so the next read picks up newly cached exercises or photos. */
    fun invalidate() { cache = null }

    /** Finds photos for exercises without media (the built-in lifts). Returns how many were found. */
    suspend fun fillMissingPhotos(): Int {
        var found = 0
        all().filter { it.imageUrl == null }.forEach { e -> if (images.find(photoQuery(e)) != null) found++ }
        if (found > 0) invalidate()
        return found
    }

    private fun photoQuery(e: Exercise) = e.name.lowercase().replace("-", " ") + " workout"

    private fun withPhoto(e: Exercise, hit: ImageHit?) =
        if (hit == null) e else e.copy(imageUrl = hit.url, imageCredit = hit.credit, imageCreditUrl = hit.creditUrl)

    override suspend fun byId(id: String): Exercise? = all().firstOrNull { it.id == id }

    /**
     * The sync script guesses categories from muscle counts, which calls a barbell bench press "isolation".
     * Loaded multi-joint lifts are compound (bigger weight jumps, lower rep range).
     */
    private fun correctCategory(name: String, equipment: List<String>, guessed: ExerciseCategory): ExerciseCategory {
        if (guessed != ExerciseCategory.ISOLATION) return guessed
        val n = name.lowercase()
        val loaded = equipment.any { it != "BODY WEIGHT" }
        val multiJoint = listOf("bench press", "incline", "shoulder press", "overhead press", "squat", "deadlift", "row", "lunge", "clean", "hip thrust")
            .any { it in n } && listOf("calf", "neck", "wrist").none { it in n }
        return if (loaded && multiJoint) ExerciseCategory.COMPOUND else guessed
    }

    private fun ExerciseJson.toModel(source: ExerciseSource) = Exercise(
        id = id,
        name = name.replaceFirstChar { it.uppercase() },
        imageUrl = imageUrl,
        imageUrlHd = imageUrlHd,
        videoUrl = videoUrl,
        bodyParts = bodyParts,
        equipment = equipments,
        type = type,
        targetMuscles = targetMuscles,
        secondaryMuscles = secondaryMuscles,
        overview = overview,
        instructions = instructions,
        tips = tips,
        related = related,
        category = correctCategory(name, equipments, runCatching { ExerciseCategory.valueOf(category.uppercase()) }.getOrDefault(ExerciseCategory.ISOLATION)),
        source = source,
    )
}
