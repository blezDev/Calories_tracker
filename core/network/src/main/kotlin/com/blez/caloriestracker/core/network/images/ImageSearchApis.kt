package com.blez.caloriestracker.core.network.images

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

/** Unsplash search; demo apps get 50 requests/hour, so every result is cached for good. */
interface UnsplashApi {
    @GET("search/photos")
    suspend fun search(
        @Query("query") query: String,
        @Header("Authorization") auth: String,
        @Query("per_page") perPage: Int = 3,
        @Query("orientation") orientation: String = "landscape",
        @Query("content_filter") filter: String = "high",
    ): UnsplashSearch
}

@Serializable data class UnsplashSearch(val results: List<UnsplashPhoto> = emptyList())
@Serializable data class UnsplashPhoto(val urls: UnsplashUrls, val user: UnsplashUser, val links: UnsplashLinks)
@Serializable data class UnsplashUrls(val small: String, val regular: String)
@Serializable data class UnsplashUser(val name: String, val links: UnsplashLinks)
@Serializable data class UnsplashLinks(val html: String)

interface PixabayApi {
    @GET("api/")
    suspend fun search(
        @Query("key") key: String,
        @Query("q") query: String,
        @Query("image_type") type: String = "photo",
        @Query("safesearch") safe: Boolean = true,
        @Query("per_page") perPage: Int = 3,
    ): PixabaySearch
}

@Serializable data class PixabaySearch(val hits: List<PixabayHit> = emptyList())
@Serializable data class PixabayHit(@SerialName("webformatURL") val webformatUrl: String, val user: String, val pageURL: String)
