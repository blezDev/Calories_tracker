package com.blez.caloriestracker.feature.progress.impl

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.domain.calc.WeeklyReports
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

/** Deep link the report notification opens. */
internal const val REPORT_LINK = "gymbuddy://report"

/** Every Sunday at 19:00 (inexact is fine: it's a summary, not an alarm). */
@Singleton
internal class WeeklyReportScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)
    private fun pi() = PendingIntent.getBroadcast(
        context, 41_000, Intent(context, WeeklyReportReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(on: Boolean) {
        if (!on) { am.cancel(pi()); return }
        val now = LocalDateTime.now()
        var at = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(LocalTime.of(19, 0))
        if (!at.isAfter(now)) at = at.plusWeeks(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi())
    }
}

internal class WeeklyReportInitializer @Inject constructor(
    private val scheduler: WeeklyReportScheduler,
    private val users: UserRepository,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    override fun onAppStart() {
        scope.launch { users.settings.map { it.weeklyReport }.distinctUntilChanged().collect { scheduler.schedule(it) } }
    }
}

@AndroidEntryPoint
internal class WeeklyReportReceiver : BroadcastReceiver() {
    @Inject lateinit var game: ObserveGame
    @Inject lateinit var users: UserRepository
    @Inject lateinit var weights: WeightRepository
    @Inject lateinit var targets: ObserveDailyTargets
    @Inject lateinit var meals: MealRepository
    @Inject lateinit var scheduler: WeeklyReportScheduler
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                if (!users.settings.first().weeklyReport) return@launch
                val week = WeeklyReportViewModel.lastReportWeek(LocalDate.now())
                val report = withTimeoutOrNull(8_000) {
                    val g = game().first()
                    WeeklyReports.build(week, g.days, targets().first(), users.profile.first()?.trainingDaysPerWeek ?: 3, weights.weighIns.first(), emptyList(), g.streak)
                }
                notify(context, report?.let { "Grade ${it.grade} · ${it.workouts} workouts · ${it.daysLogged}/7 days logged" } ?: "Your week in review is ready")
            } finally {
                scheduler.schedule(runCatching { users.settings.first().weeklyReport }.getOrDefault(true))
                pending.finish()
            }
        }
    }

    private fun notify(context: Context, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Weekly report card", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .setAction(Intent.ACTION_VIEW).setData(Uri.parse(REPORT_LINK))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pi = PendingIntent.getActivity(context, 41_001, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            nm.notify(
                41_002,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_report)
                    .setContentTitle("Your weekly report card")
                    .setContentText(text)
                    .setContentIntent(pi).setAutoCancel(true).build(),
            )
        }
    }

    private companion object { const val CHANNEL = "weekly_report" }
}
