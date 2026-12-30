package com.blez.caloriestracker.core.common

/**
 * Work a feature needs at process start (re-plan alarms, start observers). Bound with `@IntoSet`;
 * the Application runs every one in `onCreate`, which also happens when only a receiver wakes the app.
 */
interface AppInitializer {
    fun onAppStart()
}
