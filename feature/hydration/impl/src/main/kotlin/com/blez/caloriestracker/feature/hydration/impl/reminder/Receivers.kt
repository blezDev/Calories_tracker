package com.blez.caloriestracker.feature.hydration.impl.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.WaterReminderPolicy
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Runs [block] off the main thread while keeping the broadcast alive. */
private fun BroadcastReceiver.doAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try { block() } finally { pending.finish() }
    }
}

/** Fires on the reminder alarm: decides whether to nudge (smart skip), then plans the next check. */
@AndroidEntryPoint
internal class WaterReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var users: UserRepository
    @Inject lateinit var water: WaterRepository
    @Inject lateinit var targets: ObserveDailyTargets
    @Inject lateinit var time: TimeProvider
    @Inject lateinit var notifier: WaterNotifier
    @Inject lateinit var scheduler: WaterReminderSchedulerImpl
    @Inject lateinit var workouts: com.blez.caloriestracker.core.domain.repository.WorkoutRepository

    override fun onReceive(context: Context, intent: Intent) = doAsync {
        // Paused during a live workout: the coach handles water between sets.
        if (workouts.activeNow() != null) { scheduler.scheduleNext(behind = false); return@doAsync }
        val settings = users.settings.first().waterReminder
        val target = targets().first().waterMl
        val consumed = water.totalMlOn(time.today())
        val decision = WaterReminderPolicy.decide(time.now(), settings, consumed, target, water.lastLogAt())
        if (decision is WaterReminderPolicy.Decision.Remind) {
            notifier.ensureChannel()
            notifier.showReminder(consumed, target, decision.glassesBehind)
        }
        scheduler.scheduleNext(behind = decision is WaterReminderPolicy.Decision.Remind && decision.glassesBehind >= 2)
    }
}

/** Handles the notification buttons: +1, +2 and Snooze 15 min. */
@AndroidEntryPoint
internal class WaterActionReceiver : BroadcastReceiver() {
    @Inject lateinit var users: UserRepository
    @Inject lateinit var water: WaterRepository
    @Inject lateinit var targets: ObserveDailyTargets
    @Inject lateinit var time: TimeProvider
    @Inject lateinit var notifier: WaterNotifier
    @Inject lateinit var scheduler: WaterReminderSchedulerImpl

    override fun onReceive(context: Context, intent: Intent) = doAsync {
        when (intent.action) {
            ACTION_ADD -> {
                val glassMl = users.settings.first().waterReminder.glassMl
                val glasses = intent.getIntExtra(EXTRA_GLASSES, 1).coerceIn(1, 4)
                repeat(glasses) { water.add(glassMl, time.now()) }
                notifier.showLogged(water.totalMlOn(time.today()), targets().first().waterMl)
                scheduler.scheduleNext(behind = false)
            }
            ACTION_SNOOZE -> {
                notifier.dismiss()
                scheduler.snooze(15)
            }
        }
    }

    companion object {
        const val ACTION_ADD = "com.blez.caloriestracker.water.ADD"
        const val ACTION_SNOOZE = "com.blez.caloriestracker.water.SNOOZE"
        const val EXTRA_GLASSES = "glasses"
    }
}

/** Alarms are cleared on reboot, app update and clock changes: plan the next one again. */
@AndroidEntryPoint
internal class WaterBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: WaterReminderSchedulerImpl

    override fun onReceive(context: Context, intent: Intent) = doAsync { scheduler.reschedule() }
}
