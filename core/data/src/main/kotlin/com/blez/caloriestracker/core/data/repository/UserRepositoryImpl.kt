package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.datastore.UserPreferencesDataSource
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.UserProfile
import javax.inject.Inject

internal class UserRepositoryImpl @Inject constructor(
    private val prefs: UserPreferencesDataSource,
) : UserRepository {
    override val profile = prefs.profile
    override val goal = prefs.goal
    override val settings = prefs.settings
    override val onboardingComplete = prefs.onboardingComplete
    override val onboardingStep = prefs.onboardingStep

    override suspend fun saveProfile(profile: UserProfile) { prefs.saveProfile(profile) }
    override suspend fun saveGoal(goal: Goal) { prefs.saveGoal(goal) }
    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = prefs.updateSettings(transform)
    override suspend fun setOnboardingStep(step: Int) { prefs.setOnboardingStep(step) }
    override suspend fun setOnboardingComplete(complete: Boolean) { prefs.setOnboardingComplete(complete) }
}
