package com.blez.caloriestracker.feature.alarms.impl.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.blez.caloriestracker.core.domain.calc.AlarmTimes
import com.blez.caloriestracker.core.model.Alarm
import com.blez.caloriestracker.feature.alarms.impl.AlarmScheduler
import com.blez.caloriestracker.feature.alarms.impl.AlarmStore
import com.blez.caloriestracker.feature.alarms.impl.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * Plays the alarm: looping tone on the alarm stream (gentle rise), vibration, and a full-screen
 * notification that opens [RingActivity] over the lock screen. Stops itself after 10 minutes and snoozes.
 */
@AndroidEntryPoint
class AlarmRingService : Service() {
    @Inject lateinit var store: AlarmStore
    @Inject lateinit var scheduler: AlarmScheduler

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private val main = Handler(Looper.getMainLooper())
    private var alarm: Alarm? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SNOOZE -> { snooze(); return START_NOT_STICKY }
            ACTION_DISMISS -> { stop(); return START_NOT_STICKY }
        }
        val id = intent?.getLongExtra(EXTRA_ID, 0) ?: 0
        val a = store.data.value.alarms.firstOrNull { it.id == id } ?: Alarm(id = id, label = "Alarm")
        alarm = a
        channel()
        val notification = notification(a)
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        _ringing.value = a
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GymBuddy:alarm").apply { acquire(11 * 60_000L) }
        play(a)
        // Also try to open the ringing screen directly (works when the app may start activities).
        runCatching { startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        main.postDelayed({ snooze() }, 10 * 60_000L)
        return START_NOT_STICKY
    }

    private fun play(a: Alarm) {
        val uri = a.sound?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@AlarmRingService, uri)
                isLooping = true
                prepare()
                setVolume(if (a.gentle) 0.1f else 1f, if (a.gentle) 0.1f else 1f)
                start()
            }
        }.getOrNull()
        if (a.gentle) {
            // 0.1 → 1.0 over 30 s.
            for (i in 1..10) main.postDelayed({ val v = 0.1f + i * 0.09f; runCatching { player?.setVolume(v, v) } }, i * 3_000L)
        }
        if (a.vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            vibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
    }

    private fun snooze() {
        alarm?.let { scheduler.snooze(it, it.snoozeMinutes) }
        _snoozedUntil.value = alarm?.let { System.currentTimeMillis() + it.snoozeMinutes * 60_000L }
        stop()
    }

    private fun stop() {
        main.removeCallbacksAndMessages(null)
        runCatching { player?.stop(); player?.release() }
        player = null
        vibrator?.cancel()
        wake?.let { if (it.isHeld) it.release() }
        _ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (_ringing.value != null) stop()
        super.onDestroy()
    }

    private fun channel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Wake-up alarms (the app plays the sound)"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun notification(a: Alarm): Notification {
        val full = PendingIntent.getActivity(this, 1, Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun action(act: String, code: Int) = PendingIntent.getService(this, code, Intent(this, AlarmRingService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(a.label.ifBlank { "Wake up" })
            .setContentText(AlarmTimes.clock(a.hour, a.minute, true))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "Snooze ${a.snoozeMinutes} min", action(ACTION_SNOOZE, 2))
            .apply { if (a.challenge == com.blez.caloriestracker.core.model.DismissChallenge.NONE) addAction(0, "Dismiss", action(ACTION_DISMISS, 3)) }
            .build()
    }

    companion object {
        private const val CHANNEL = "alarm_ring"
        private const val NOTIFICATION_ID = 7001
        private const val EXTRA_ID = "id"
        const val ACTION_SNOOZE = "com.blez.caloriestracker.alarm.SNOOZE"
        const val ACTION_DISMISS = "com.blez.caloriestracker.alarm.DISMISS"

        private val _ringing = MutableStateFlow<Alarm?>(null)
        /** The alarm ringing now, for the ringing screen. */
        val ringing: StateFlow<Alarm?> = _ringing.asStateFlow()
        private val _snoozedUntil = MutableStateFlow<Long?>(null)
        val snoozedUntil: StateFlow<Long?> = _snoozedUntil.asStateFlow()

        fun start(context: Context, id: Long): Intent = Intent(context, AlarmRingService::class.java).putExtra(EXTRA_ID, id)
        fun command(context: Context, action: String): Intent = Intent(context, AlarmRingService::class.java).setAction(action)
    }
}
