package com.blez.caloriestracker.feature.alarms.impl

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.model.Alarm
import com.blez.caloriestracker.core.model.AlarmType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Workout and meal reminders: a heads-up notification that opens the app. */
@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AlarmStore,
    private val summary: ObserveDaySummary,
    private val fasting: com.blez.caloriestracker.core.domain.repository.FastingRepository,
    private val users: com.blez.caloriestracker.core.domain.repository.UserRepository,
) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    private fun channel() {
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Workout and meal reminders", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Reminders you set in Alarms" },
        )
    }

    suspend fun show(a: Alarm) {
        // During a fast, meal reminders stay quiet until the eating window opens (fasting sends its own alert then).
        if (a.type == AlarmType.MEAL && users.settings.first().fastWindowAlerts) {
            val f = runCatching { fasting.active() }.getOrNull()
            if (f != null && System.currentTimeMillis() < f.startMs + f.targetHours * 3_600_000L) return
        }
        channel()
        val (title, text) = when (a.type) {
            AlarmType.WORKOUT -> {
                val bag = store.current().bag
                (a.label.ifBlank { "Time to train" }) to
                    ("Gym bag: " + bag.joinToString(", ").ifBlank { "nothing listed" } + ". Tap to tick it off.")
            }
            else -> {
                val left = runCatching { summary(LocalDate.now()).first().kcalLeft }.getOrNull()
                (a.label.ifBlank { "Meal time" }) to (left?.let { "$it kcal left today. Log it in a tap." } ?: "Log your meal in a tap.")
            }
        }
        val open = PendingIntent.getActivity(
            context, a.id.toInt(), context.packageManager.getLaunchIntentForPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            30_000 + (a.id % 10_000).toInt(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    private companion object { const val CHANNEL = "reminders" }
}
