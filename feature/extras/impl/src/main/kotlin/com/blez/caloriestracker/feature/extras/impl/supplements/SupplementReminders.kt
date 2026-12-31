package com.blez.caloriestracker.feature.extras.impl.supplements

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
import com.blez.caloriestracker.core.domain.repository.SupplementRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** One alarm for the next supplement reminder; the receiver posts it and plans the one after. */
@Singleton
class SupplementReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val users: UserRepository,
    private val time: TimeProvider,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    suspend fun reschedule() {
        val list = users.settings.first().supplements.orEmpty().filter { it.reminder }
        if (list.isEmpty() || !users.onboardingComplete.first()) { alarms.cancel(pending()); return }
        val now = time.now()
        val nowMin = now.hour * 60 + now.minute
        val minutes = list.map { it.minute }.distinct().sorted()
        val next = minutes.firstOrNull { it > nowMin }
        val at = if (next != null) now.toLocalDate().atTime(next / 60, next % 60) else now.toLocalDate().plusDays(1).atTime(minutes.first() / 60, minutes.first() % 60)
        val ms = at.atZone(time.zone()).toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending()) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending())
    }

    private fun pending(): PendingIntent = PendingIntent.getBroadcast(
        context, 4300, Intent(context, SupplementReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun BroadcastReceiver.doAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { try { block() } finally { pending.finish() } }
}

@AndroidEntryPoint
internal class SupplementReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var users: UserRepository
    @Inject lateinit var doses: SupplementRepository
    @Inject lateinit var time: TimeProvider
    @Inject lateinit var scheduler: SupplementReminderScheduler

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) = doAsync {
        val now = time.now()
        val nowMin = now.hour * 60 + now.minute
        val taken = doses.taken(time.today(), time.today()).first()[time.today()].orEmpty()
        // Due within the last 10 minutes and not ticked yet.
        val due = users.settings.first().supplements.orEmpty().filter { it.reminder && it.id !in taken && nowMin - it.minute in 0..10 }
        if (due.isNotEmpty() && canPost(context)) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Supplement reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Reminders for the supplements you set up" })
            }
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(context, 4301, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentTitle(if (due.size == 1) "Time for ${due[0].name}" else "Supplements due")
                .setContentText(due.joinToString(" · ") { "${it.name} (${it.dose})" })
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(4302, n)
        }
        scheduler.reschedule()
    }

    private fun canPost(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private companion object { const val CHANNEL = "supplements" }
}

@AndroidEntryPoint
internal class SupplementBootReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: SupplementReminderScheduler
    override fun onReceive(context: Context, intent: Intent) = doAsync { scheduler.reschedule() }
}

internal class SupplementReminderInit @Inject constructor(
    private val scheduler: SupplementReminderScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    override fun onAppStart() { scope.launch { runCatching { scheduler.reschedule() } } }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SupplementModule {
    @Binds @IntoSet abstract fun init(i: SupplementReminderInit): AppInitializer
}
