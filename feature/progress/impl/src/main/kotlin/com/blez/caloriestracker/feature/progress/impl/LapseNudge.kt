package com.blez.caloriestracker.feature.progress.impl

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.domain.calc.HabitRisk
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal fun HabitRisk.message(day: LocalDate = LocalDate.now()): String {
    val dow = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val pct = (probability * 100).toInt()
    return when (habit) {
        "workout" -> "You usually skip workouts on ${dow}s (${(weekdayRate * 100).toInt()}% done). Even 20 minutes keeps the streak alive."
        "meals" -> "Logging tends to slip today ($pct% likely). Log lunch now while you remember."
        else -> "Water often falls short on ${dow}s. A glass now puts you ahead."
    }
}

/** A midday check: if the model says a habit is likely to slip today and it isn't done, nudge once. */
@Singleton
internal class LapseScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)
    fun schedule() {
        val pi = PendingIntent.getBroadcast(context, 41_100, Intent(context, LapseReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(LocalTime.of(12, 30))
        if (!at.isAfter(now)) at = at.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }
}

internal class LapseInitializer @Inject constructor(private val scheduler: LapseScheduler) : AppInitializer {
    override fun onAppStart() = scheduler.schedule()
}

@AndroidEntryPoint
internal class LapseReceiver : BroadcastReceiver() {
    @Inject lateinit var game: ObserveGame
    @Inject lateinit var scheduler: LapseScheduler
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                val risk = withTimeoutOrNull(8_000) { game().first() }?.risks?.filter { it.atRisk }?.minByOrNull { it.probability } ?: return@launch
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Habit nudges", NotificationManager.IMPORTANCE_DEFAULT))
                val open = PendingIntent.getActivity(context, 41_101, context.packageManager.getLaunchIntentForPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
                runCatching {
                    nm.notify(41_102, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_report)
                        .setContentTitle("Heads-up from Buddy").setContentText(risk.message())
                        .setStyle(NotificationCompat.BigTextStyle().bigText(risk.message()))
                        .setContentIntent(open).setAutoCancel(true).build())
                }
            } finally {
                scheduler.schedule(); pending.finish()
            }
        }
    }

    private companion object { const val CHANNEL = "habit_nudges" }
}
