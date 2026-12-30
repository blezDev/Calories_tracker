package com.blez.caloriestracker.feature.hydration.impl.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.WaterReminderPolicy
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.feature.hydration.api.WaterReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WaterReminderSchedulerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val users: UserRepository,
    private val time: TimeProvider,
) : WaterReminderScheduler {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    override suspend fun reschedule() {
        val settings = users.settings.first().waterReminder
        if (!settings.enabled || !users.onboardingComplete.first()) {
            cancel(); return
        }
        scheduleAt(WaterReminderPolicy.nextTrigger(time.now(), settings))
    }

    /** Used by the receiver: next check comes sooner when the user is behind. */
    suspend fun scheduleNext(behind: Boolean) {
        val settings = users.settings.first().waterReminder
        if (!settings.enabled) return
        scheduleAt(WaterReminderPolicy.nextTrigger(time.now(), settings, behind))
    }

    fun snooze(minutes: Long) = scheduleAt(time.now().plusMinutes(minutes))

    override fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    private fun scheduleAt(at: LocalDateTime) {
        val ms = at.atZone(time.zone()).toInstant().toEpochMilli()
        val pi = pending()
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun cancel() = alarms.cancel(pending())

    private fun pending(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, WaterReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object { const val REQUEST_CODE = 4100 }
}
