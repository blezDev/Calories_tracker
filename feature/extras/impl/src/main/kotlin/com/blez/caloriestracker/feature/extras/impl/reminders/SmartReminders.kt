package com.blez.caloriestracker.feature.extras.impl.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.FastingRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.NextSessionPreview
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Two small reminders:
 * - the evening before a training day: tomorrow's targets ("Bench Press: 62.5 kg × 8 (up 2.5 kg)");
 * - when a fast reaches its target: "Eating window open".
 * Meal reminders stay quiet during a fast (see the alarms' ReminderNotifier).
 */
@Singleton
class SmartReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val users: UserRepository,
    private val fasting: FastingRepository,
    private val time: TimeProvider,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    suspend fun rescheduleAll() { rescheduleOverload(); rescheduleFast() }

    suspend fun rescheduleOverload() {
        val s = users.settings.first()
        if (!s.overloadReminder || !users.onboardingComplete.first()) { alarms.cancel(pending(OVERLOAD)); return }
        val now = time.now()
        var at = now.toLocalDate().atTime(s.overloadReminderHour.coerceIn(0, 23), 0)
        if (!at.isAfter(now)) at = at.plusDays(1)
        set(at.atZone(time.zone()).toInstant().toEpochMilli(), pending(OVERLOAD))
    }

    suspend fun rescheduleFast() {
        val active = fasting.active()
        val s = users.settings.first()
        if (active == null || !s.fastWindowAlerts) { alarms.cancel(pending(FAST)); return }
        val endMs = active.startMs + active.targetHours * 3_600_000L
        if (endMs <= time.nowMs()) { alarms.cancel(pending(FAST)); return }
        set(endMs, pending(FAST))
    }

    private fun set(ms: Long, p: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
    }

    private fun pending(kind: String): PendingIntent = PendingIntent.getBroadcast(
        context, if (kind == OVERLOAD) 4400 else 4401,
        Intent(context, SmartReminderReceiver::class.java).setAction(kind),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val OVERLOAD = "com.blez.caloriestracker.OVERLOAD_REMINDER"
        const val FAST = "com.blez.caloriestracker.FAST_WINDOW"
    }
}

private fun BroadcastReceiver.doAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { try { block() } finally { pending.finish() } }
}

@AndroidEntryPoint
internal class SmartReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: SmartReminderScheduler
    @Inject lateinit var preview: NextSessionPreview
    @Inject lateinit var fasting: FastingRepository
    @Inject lateinit var time: TimeProvider

    override fun onReceive(context: Context, intent: Intent) = doAsync {
        when (intent.action) {
            SmartReminderScheduler.OVERLOAD -> {
                runCatching { preview.forDate(time.today().plusDays(1)) }.getOrNull()?.let { p ->
                    post(context, 4402, "Tomorrow: ${p.title}", p.body(), CHANNEL_TRAIN, "Training previews")
                }
                scheduler.rescheduleOverload()
            }
            SmartReminderScheduler.FAST -> {
                val f = fasting.active()
                // Still fasting and the target is reached (it may have been ended or restarted meanwhile).
                if (f != null && time.nowMs() >= f.startMs + f.targetHours * 3_600_000L - 60_000) {
                    post(context, 4403, "Eating window open", "Your ${f.targetHours}-hour fast is done. End it when you eat, or keep going.", CHANNEL_FAST, "Fasting")
                }
                scheduler.rescheduleFast()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(c: Context, id: Int, title: String, text: String, channel: String, channelName: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(channel) == null) {
            nm.createNotificationChannel(NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            PendingIntent.getActivity(c, id, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        NotificationManagerCompat.from(c).notify(
            id,
            NotificationCompat.Builder(c, channel)
                .setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle(title).setContentText(text.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    private companion object {
        const val CHANNEL_TRAIN = "training_preview"
        const val CHANNEL_FAST = "fasting"
    }
}

@AndroidEntryPoint
internal class SmartReminderBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: SmartReminderScheduler
    override fun onReceive(context: Context, intent: Intent) = doAsync { scheduler.rescheduleAll() }
}

internal class SmartReminderInit @Inject constructor(
    private val scheduler: SmartReminderScheduler,
    private val users: UserRepository,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    override fun onAppStart() {
        // Re-plan whenever the reminder settings change (and once at start).
        scope.launch {
            users.settings.map { Triple(it.overloadReminder, it.overloadReminderHour, it.fastWindowAlerts) }
                .distinctUntilChanged()
                .collect { runCatching { scheduler.rescheduleAll() } }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SmartReminderModule {
    @Binds @IntoSet abstract fun init(i: SmartReminderInit): AppInitializer
}
