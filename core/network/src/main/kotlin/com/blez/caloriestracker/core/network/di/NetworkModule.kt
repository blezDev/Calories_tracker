package com.blez.caloriestracker.core.network.di

import com.blez.caloriestracker.core.common.ApiKeys
import com.blez.caloriestracker.core.common.AppInfo
import com.blez.caloriestracker.core.network.exercisedb.ExerciseDbApi
import com.blez.caloriestracker.core.network.images.PixabayApi
import com.blez.caloriestracker.core.network.images.UnsplashApi
import com.blez.caloriestracker.core.network.github.GitHubApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Provides
    @Singleton
    fun okHttp(appInfo: AppInfo): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            // Generic client name; no personal details in requests.
            chain.proceed(chain.request().newBuilder().header("User-Agent", "GymBuddy-Android/${appInfo.versionName}").build())
        }
        .apply {
            if (appInfo.isDebug) addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        }
        .build()

    @Provides
    @Singleton
    fun gitHubApi(client: OkHttpClient, json: Json): GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(GitHubApi::class.java)

    private fun retrofit(baseUrl: String, client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    /** RapidAPI headers go only on ExerciseDB calls, never to other hosts. */
    @Provides
    @Singleton
    fun exerciseDbApi(client: OkHttpClient, json: Json, keys: ApiKeys): ExerciseDbApi = retrofit(
        ExerciseDbApi.BASE_URL,
        client.newBuilder().addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("x-rapidapi-host", ExerciseDbApi.HOST)
                    .header("x-rapidapi-key", keys.exerciseDb)
                    .build(),
            )
        }.build(),
        json,
    ).create(ExerciseDbApi::class.java)

    /** The RecipeAPI key goes only to recipeapi.io. */
    @Provides
    @Singleton
    fun recipeApi(client: OkHttpClient, json: Json, keys: ApiKeys): com.blez.caloriestracker.core.network.recipeapi.RecipeApi = retrofit(
        com.blez.caloriestracker.core.network.recipeapi.RecipeApi.BASE_URL,
        client.newBuilder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer ${keys.recipeApi}").header("Accept", "application/json").build())
        }.build(),
        json,
    ).create(com.blez.caloriestracker.core.network.recipeapi.RecipeApi::class.java)

    @Provides
    @Singleton
    fun unsplashApi(client: OkHttpClient, json: Json): UnsplashApi =
        retrofit("https://api.unsplash.com/", client, json).create(UnsplashApi::class.java)

    @Provides
    @Singleton
    fun pixabayApi(client: OkHttpClient, json: Json): PixabayApi =
        retrofit("https://pixabay.com/", client, json).create(PixabayApi::class.java)
}
