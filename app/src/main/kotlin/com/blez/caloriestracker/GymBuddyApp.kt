package com.blez.caloriestracker

import android.app.Application
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GymBuddyApp : Application() {
    @Inject lateinit var waterReminder: WaterReminderScheduler
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Alarms can be lost (force-stop, OEM battery savers): re-plan the next water reminder on every start.
        appScope.launch { runCatching { waterReminder.reschedule() } }
    }
}
