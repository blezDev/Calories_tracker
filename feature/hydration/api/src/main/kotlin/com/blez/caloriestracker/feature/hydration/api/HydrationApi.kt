package com.blez.caloriestracker.feature.hydration.api

import kotlinx.serialization.Serializable

@Serializable
data object HydrationRoute

/** Re-plans the drink-water reminder alarm after settings change, app start or reboot. */
interface WaterReminderScheduler {
    suspend fun reschedule()
    fun canScheduleExact(): Boolean
}
