package com.blez.caloriestracker.feature.alarms.impl

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.blez.caloriestracker.feature.alarms.impl.ring.AlarmRingService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

private fun BroadcastReceiver.doAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { try { block() } finally { pending.finish() } }
}

/** An alarm went off: ring (wake-up) or notify (reminders), then plan its next time. */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var store: AlarmStore
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var reminders: ReminderNotifier

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, 0)
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        val known = store.data.value.alarms.firstOrNull { it.id == id }
        // Start ringing straight away (the service is allowed to start from an alarm).
        if (known?.type?.rings == true || (known == null && snooze)) {
            ContextCompat.startForegroundService(context, AlarmRingService.start(context, id))
        }
        doAsync {
            val alarm = store.current().alarms.firstOrNull { it.id == id } ?: return@doAsync
            if (!alarm.type.rings) reminders.show(alarm)
            else if (known == null) ContextCompat.startForegroundService(context, AlarmRingService.start(context, id))
            if (!snooze) {
                if (alarm.days.isEmpty()) store.update { d -> d.copy(alarms = d.alarms.map { if (it.id == id) it.copy(enabled = false) else it }) }
                else scheduler.schedule(alarm)
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.blez.caloriestracker.alarm.FIRE"
        const val EXTRA_ID = "id"
        const val EXTRA_SNOOZE = "snooze"
    }
}

/** Alarms are cleared on reboot, update and clock changes. */
@AndroidEntryPoint
class AlarmBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: AlarmScheduler
    override fun onReceive(context: Context, intent: Intent) = doAsync { scheduler.rescheduleAll() }
}
