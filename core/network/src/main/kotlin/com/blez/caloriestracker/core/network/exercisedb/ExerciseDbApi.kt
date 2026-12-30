package com.blez.caloriestracker.core.network.exercisedb

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** ExerciseDB (AscendAPI via RapidAPI). Max page size is 25; paging is cursor based. Images on the CDN need no key. */
interface ExerciseDbApi {
    @GET("exercises")
    suspend fun page(@Query("limit") limit: Int = 25, @Query("after") after: String? = null): Response<ExercisePageDto>

    @GET("exercises/{id}")
    suspend fun detail(@Path("id") id: String): Response<ExerciseDetailEnvelope>

    companion object {
        const val HOST = "edb-with-videos-and-images-by-ascendapi.p.rapidapi.com"
        const val BASE_URL = "https://$HOST/api/v1/"
    }
}

@Serializable
data class ExercisePageDto(val meta: PageMeta, val data: List<ExerciseSummaryDto> = emptyList())

@Serializable
data class PageMeta(val total: Int = 0, val hasNextPage: Boolean = false, val nextCursor: String? = null)

@Serializable
data class ExerciseSummaryDto(val exerciseId: String, val name: String = "")

@Serializable
data class ExerciseDetailEnvelope(val data: ExerciseDetailDto)

@Serializable
data class ExerciseDetailDto(
    val exerciseId: String,
    val name: String,
    val imageUrls: Map<String, String> = emptyMap(),
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    val bodyParts: List<String> = emptyList(),
    val equipments: List<String> = emptyList(),
    val exerciseType: String? = null,
    val targetMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val overview: String? = null,
    val instructions: List<String> = emptyList(),
    val exerciseTips: List<String> = emptyList(),
    val relatedExerciseIds: List<String> = emptyList(),
)
