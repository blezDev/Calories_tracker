package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.ApiKeys
import com.blez.caloriestracker.core.database.ExerciseAssets
import com.blez.caloriestracker.core.database.ExerciseJson
import com.blez.caloriestracker.core.network.exercisedb.ExerciseDbApi
import com.blez.caloriestracker.core.network.exercisedb.ExerciseDetailDto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live ExerciseDB access, used sparingly. The whole free catalogue ships in the APK, so the app only
 * checks the list once a month (~8 calls) and downloads details for ids it has never seen. Every
 * response is kept in api_cache; details never expire.
 */
@Singleton
class ExerciseRemote @Inject constructor(
    private val api: ExerciseDbApi,
    private val cache: ApiCache,
    private val quota: QuotaGuard,
    private val keys: ApiKeys,
    private val assets: ExerciseAssets,
) {
    private val idList = ListSerializer(String.serializer())

    /** Exercises downloaded at runtime that the APK doesn't have. */
    suspend fun cachedExtras(): List<ExerciseJson> =
        (cache.get(EXTRA_IDS, idList) ?: emptyList()).mapNotNull { cache.get(detailKey(it), ExerciseJson.serializer()) }

    /** Monthly catalogue check. Returns how many new exercises were cached, or null when it didn't run. */
    suspend fun refreshCatalogue(): Int? {
        if (keys.exerciseDb.isBlank()) return null
        if (cache.get(INDEX, idList) != null) return null // checked within the last 30 days
        val ids = mutableListOf<String>()
        var cursor: String? = null
        do {
            if (!quota.canCall()) return null
            val page = quota.record(api.page(after = cursor)) ?: return null
            ids += page.data.map { it.exerciseId }
            cursor = page.meta.nextCursor.takeIf { page.meta.hasNextPage }
        } while (cursor != null)
        cache.put(INDEX, ids.distinct(), idList, ApiCache.SEARCH_TTL_MS)

        val (synced, builtin) = assets.load()
        val known = (synced + builtin).map { it.id }.toSet() + (cache.get(EXTRA_IDS, idList) ?: emptyList())
        val fresh = ids.distinct().filter { it !in known }
        val added = fresh.mapNotNull { detail(it)?.id }
        if (added.isNotEmpty()) cache.put(EXTRA_IDS, (cache.get(EXTRA_IDS, idList) ?: emptyList()) + added, idList, null)
        return added.size
    }

    /** One exercise by id: cached forever after the first call. */
    suspend fun detail(id: String): ExerciseJson? = cache.getOrFetch(detailKey(id), ExerciseJson.serializer(), null) {
        if (keys.exerciseDb.isBlank() || !quota.canCall()) null
        else quota.record(api.detail(id))?.data?.toJson()
    }

    private fun detailKey(id: String) = "exercisedb:detail:$id"

    private fun ExerciseDetailDto.toJson() = ExerciseJson(
        id = exerciseId,
        name = name.trim(),
        imageUrl = imageUrls["480p"] ?: imageUrl,
        imageUrlHd = imageUrls["720p"],
        videoUrl = videoUrl,
        bodyParts = bodyParts,
        equipments = equipments,
        type = exerciseType,
        targetMuscles = targetMuscles,
        secondaryMuscles = secondaryMuscles,
        overview = overview,
        instructions = instructions,
        tips = exerciseTips,
        related = relatedExerciseIds,
        category = category(),
    )

    /** Same rule as scripts/sync_exercises.py. */
    private fun ExerciseDetailDto.category(): String {
        val t = exerciseType?.uppercase().orEmpty()
        val eq = equipments.map { it.uppercase() }.toSet()
        return when {
            t == "CARDIO" || t == "PLYOMETRICS" -> "cardio"
            t in setOf("STRETCHING", "MOBILITY", "YOGA") -> "mobility"
            eq.all { it == "BODY WEIGHT" } -> "bodyweight"
            targetMuscles.size + secondaryMuscles.size >= 5 -> "compound"
            else -> "isolation"
        }
    }

    private companion object {
        const val INDEX = "exercisedb:index"
        const val EXTRA_IDS = "exercisedb:extras"
    }
}
