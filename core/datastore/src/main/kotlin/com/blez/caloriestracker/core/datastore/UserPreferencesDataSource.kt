package com.blez.caloriestracker.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefs: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

/** Profile, goal and settings stored as JSON in Preferences DataStore. */
@Singleton
class UserPreferencesDataSource @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.userPrefs
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val profile = stringPreferencesKey("profile")
        val goal = stringPreferencesKey("goal")
        val settings = stringPreferencesKey("settings")
        val onboardingComplete = booleanPreferencesKey("onboarding_complete")
        val onboardingStep = intPreferencesKey("onboarding_step")
        val lastUpdateCheck = longPreferencesKey("last_update_check")
    }

    val profile: Flow<UserProfile?> = store.data.map { p ->
        p[Keys.profile]?.let { runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull() }
    }
    val goal: Flow<Goal?> = store.data.map { p ->
        p[Keys.goal]?.let { runCatching { json.decodeFromString<Goal>(it) }.getOrNull() }
    }
    val settings: Flow<AppSettings> = store.data.map { p ->
        p[Keys.settings]?.let { runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings()
    }
    val onboardingComplete: Flow<Boolean> = store.data.map { it[Keys.onboardingComplete] ?: false }
    val onboardingStep: Flow<Int> = store.data.map { it[Keys.onboardingStep] ?: 0 }

    suspend fun saveProfile(profile: UserProfile) = store.edit { it[Keys.profile] = json.encodeToString(profile) }
    suspend fun saveGoal(goal: Goal) = store.edit { it[Keys.goal] = json.encodeToString(goal) }
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(settings.first())
        store.edit { it[Keys.settings] = json.encodeToString(next) }
    }
    suspend fun setOnboardingComplete(v: Boolean) = store.edit { it[Keys.onboardingComplete] = v }
    suspend fun setOnboardingStep(v: Int) = store.edit { it[Keys.onboardingStep] = v }
    suspend fun lastUpdateCheck(): Long = store.data.first()[Keys.lastUpdateCheck] ?: 0L
    suspend fun setLastUpdateCheck(ms: Long) = store.edit { it[Keys.lastUpdateCheck] = ms }
}
