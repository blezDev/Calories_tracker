package com.blez.caloriestracker.core.network.recipeapi

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** RecipeAPI (https://recipeapi.io). Free plan: 500 calls a month, 10 per page, personal use only. */
interface RecipeApi {
    @GET("recipes")
    suspend fun search(
        @Query("search") search: String? = null,
        @Query("search_in") searchIn: String? = null,
        @Query("cuisine") cuisine: String? = null,
        @Query("dietary_tags") dietaryTag: String? = null,
        @Query("ingredients") ingredients: String? = null,
        @Query("calories_per_serving_max") kcalMax: Int? = null,
        @Query("protein_min") proteinMin: Int? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 10,
    ): Response<RecipePageDto>

    @GET("recipes/{id}")
    suspend fun detail(@Path("id") id: Long): Response<RecipeDetailDto>

    companion object { const val BASE_URL = "https://recipeapi.io/api/v1/" }
}

@Serializable
data class RecipePageDto(val data: List<RecipeDto> = emptyList(), val meta: PageMetaDto? = null)

@Serializable
data class PageMetaDto(@SerialName("current_page") val currentPage: Int = 1, @SerialName("last_page") val lastPage: Int = 1, val total: Int = 0)

@Serializable
data class RecipeDetailDto(val data: RecipeDto)

@Serializable
data class RecipeDto(
    val id: Long,
    val name: String,
    val description: String = "",
    val difficulty: String? = null,
    @SerialName("meal_type") val mealType: String? = null,
    val cuisine: String? = null,
    @SerialName("dietary_tags") val dietaryTags: List<String> = emptyList(),
    val servings: Int = 2,
    @SerialName("prep_time") val prepTime: Int = 0,
    @SerialName("cook_time") val cookTime: Int = 0,
    @SerialName("calories_per_serving") val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val instructions: List<String> = emptyList(),
    val ingredients: List<RecipeIngredientDto> = emptyList(),
)

@Serializable
data class RecipeIngredientDto(
    val name: String,
    val category: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val optional: Boolean = false,
)
