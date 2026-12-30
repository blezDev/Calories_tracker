package com.blez.caloriestracker.feature.alarms.impl

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.blez.caloriestracker.core.domain.calc.AlarmTimes
import com.blez.caloriestracker.core.model.Alarm
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wake-up alarms use setAlarmClock (exempt from Doze, shows the alarm icon); reminders use exact
 * while-idle alarms. One pending intent per alarm id, plus one for a snooze.
 */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AlarmStore,
) {
    private val am = context.getSystemService(AlarmManager::class.java)

    fun canExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    suspend fun rescheduleAll() {
        store.current().alarms.forEach { schedule(it) }
    }

    fun schedule(a: Alarm) {
        cancel(a.id)
        if (!a.enabled) return
        setAt(a, AlarmTimes.next(a, LocalDateTime.now()), snooze = false)
    }

    fun snooze(a: Alarm, minutes: Int) = setAt(a, LocalDateTime.now().plusMinutes(minutes.toLong()), snooze = true)

    fun cancel(id: Long) {
        am.cancel(fire(id, false))
        am.cancel(fire(id, true))
    }

    private fun setAt(a: Alarm, at: LocalDateTime, snooze: Boolean) {
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = fire(a.id, snooze)
        when {
            a.type.rings -> {
                val show = PendingIntent.getActivity(
                    context, 0, context.packageManager.getLaunchIntentForPackage(context.packageName),
                    PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, show), pi)
            }
            canExact() -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun fire(id: Long, snooze: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context, 20_000 + (id % 100_000).toInt() * 2 + (if (snooze) 1 else 0),
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE)
            .putExtra(AlarmReceiver.EXTRA_ID, id).putExtra(AlarmReceiver.EXTRA_SNOOZE, snooze),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
