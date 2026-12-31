package com.blez.caloriestracker.feature.workout.impl.live

import android.Manifest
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
import com.blez.caloriestracker.core.domain.calc.Volume
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.WorkoutWithSets
import com.blez.caloriestracker.feature.workout.impl.R
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import com.blez.caloriestracker.feature.workout.impl.kg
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
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live workout notification: an ongoing, silent notification that mirrors the active workout from the database.
 * The rest countdown runs in the system Chronometer (keeps ticking with the app killed); an exact alarm fires when
 * rest is over. No foreground service needed, since nothing has to run between taps.
 */
@Singleton
class WorkoutLiveNotification @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workouts: WorkoutRepository,
    private val time: TimeProvider,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {

    override fun onAppStart() {
        scope.launch {
            workouts.active.distinctUntilChanged().collect { w ->
                runCatching { render(w) }
                runCatching { planRestAlarm(w) }
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission") // canPost() is checked first
    private fun render(w: WorkoutWithSets?) {
        val nm = NotificationManagerCompat.from(context)
        if (w == null) { nm.cancel(ID_LIVE); return }
        if (!canPost()) return
        ensureChannels()
        val s = w.session
        val next = com.blez.caloriestracker.core.domain.calc.Supersets.next(w.sets)
        val done = w.sets.count { it.completed }
        val restEnds = s.restEndsAtMs?.takeIf { it > time.nowMs() }

        val title = when {
            restEnds != null && next != null -> "Rest · next: ${next.exerciseName}"
            restEnds != null -> "Rest"
            next != null && next.supersetGroup != null -> "Superset · ${next.exerciseName} · set ${setNumber(w, next)}"
            next != null -> "${next.exerciseName} · set ${setNumber(w, next)}"
            else -> "All sets done · tap Finish in the app"
        }
        val b = NotificationCompat.Builder(context, CH_LIVE)
            .setSmallIcon(R.drawable.ic_stat_workout)
            .setContentTitle(title)
            .setContentText(next?.let(::planned) ?: s.name)
            .setSubText("$done ${if (done == 1) "set" else "sets"} · ${kg(Volume.of(w.sets))} kg")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setTimeoutAfter(3 * 60 * 60 * 1000L) // abandoned workouts don't pin a notification forever
            .setColor(0xFFC6F432.toInt())

        if (restEnds != null) {
            b.setWhen(restEnds).setChronometerCountDown(true)
        } else {
            b.setWhen(s.startedAtMs).setChronometerCountDown(false)
        }
        if (next != null) b.addAction(0, "Set done", action(WorkoutActionReceiver.SET_DONE))
        if (restEnds != null) {
            b.addAction(0, "+30 s", action(WorkoutActionReceiver.PLUS_30))
            b.addAction(0, "Skip rest", action(WorkoutActionReceiver.SKIP_REST))
        }
        nm.notify(ID_LIVE, b.build())
    }

    /** One alarm at the end of the current rest; replaced or cancelled whenever rest changes. */
    private fun planRestAlarm(w: WorkoutWithSets?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, ID_REST, Intent(context, RestDoneReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = w?.session?.restEndsAtMs?.takeIf { it > time.nowMs() }
        if (at == null) { am.cancel(pi); return }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    @android.annotation.SuppressLint("MissingPermission") // canPost() is checked first
    internal fun showRestOver(w: WorkoutWithSets) {
        if (!canPost()) return
        ensureChannels()
        val next = com.blez.caloriestracker.core.domain.calc.Supersets.next(w.sets)
        NotificationManagerCompat.from(context).notify(
            ID_REST,
            NotificationCompat.Builder(context, CH_REST)
                .setSmallIcon(R.drawable.ic_stat_workout)
                .setContentTitle("Rest's over 💪")
                .setContentText(next?.let { "${it.exerciseName}: ${planned(it)}" } ?: "Time for the next one")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVibrate(longArrayOf(0, 250, 120, 250))
                .setAutoCancel(true)
                .setTimeoutAfter(15_000)
                .setContentIntent(openApp())
                .build(),
        )
    }

    private fun setNumber(w: WorkoutWithSets, set: LoggedSet): String {
        val ofExercise = w.sets.filter { it.exerciseOrder == set.exerciseOrder }
        return "${ofExercise.indexOfFirst { it.id == set.id } + 1} of ${ofExercise.size}"
    }

    private fun planned(s: LoggedSet): String = when {
        s.durationSec != null -> "${s.durationSec} s"
        s.weightKg != null -> "${kg(s.weightKg!!)} kg × ${s.reps ?: 0}"
        else -> "${s.reps ?: 0} reps"
    }

    private fun canPost() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("workout_live") // v1 channel was LOW and got buried under "Silent"
        if (nm.getNotificationChannel(CH_LIVE) == null) {
            // DEFAULT keeps it in the main list; no sound/vibration so updates stay quiet.
            nm.createNotificationChannel(
                NotificationChannel(CH_LIVE, "Live workout", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Current set, rest timer and quick buttons while you train"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        }
        if (nm.getNotificationChannel(CH_REST) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CH_REST, "Rest timer done", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Buzzes when your rest is over"; enableVibration(true); vibrationPattern = longArrayOf(0, 250, 120, 250) },
            )
        }
    }

    private fun action(name: String): PendingIntent = PendingIntent.getBroadcast(
        context, name.hashCode(), Intent(context, WorkoutActionReceiver::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val CH_LIVE = "workout_live_v2"
        const val CH_REST = "workout_rest"
        const val ID_LIVE = 5101
        const val ID_REST = 5102
    }
}

private fun BroadcastReceiver.doAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try { block() } finally { pending.finish() }
    }
}

/** Notification buttons: Set done, +30 s, Skip rest. The notification redraws from the database change. */
@AndroidEntryPoint
internal class WorkoutActionReceiver : BroadcastReceiver() {
    @Inject lateinit var manager: WorkoutSessionManager

    override fun onReceive(context: Context, intent: Intent) = doAsync {
        when (intent.action) {
            SET_DONE -> manager.completeNextSet()
            PLUS_30 -> manager.addRest(30)
            SKIP_REST -> manager.skipRest()
        }
    }

    companion object {
        const val SET_DONE = "gb.workout.SET_DONE"
        const val PLUS_30 = "gb.workout.PLUS_30"
        const val SKIP_REST = "gb.workout.SKIP_REST"
    }
}

/** Rest alarm: buzz, then switch the live notification back to the workout clock. */
@AndroidEntryPoint
internal class RestDoneReceiver : BroadcastReceiver() {
    @Inject lateinit var workouts: WorkoutRepository
    @Inject lateinit var manager: WorkoutSessionManager
    @Inject lateinit var live: WorkoutLiveNotification
    @Inject lateinit var time: TimeProvider

    override fun onReceive(context: Context, intent: Intent) = doAsync {
        val w = workouts.activeNow() ?: return@doAsync
        val ends = w.session.restEndsAtMs ?: return@doAsync
        if (ends - time.nowMs() > 3_000) return@doAsync // rest was extended; the new alarm will fire
        live.showRestOver(w)
        manager.skipRest()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LiveNotificationModule {
    @Binds @IntoSet abstract fun init(n: WorkoutLiveNotification): AppInitializer
}
