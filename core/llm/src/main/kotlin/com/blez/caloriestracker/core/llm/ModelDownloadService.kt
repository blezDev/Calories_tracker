package com.blez.caloriestracker.core.llm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.blez.caloriestracker.core.model.ModelDownload
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps a model download alive with a progress notification; stops itself when nothing is downloading. */
@AndroidEntryPoint
class ModelDownloadService : Service() {
    @Inject lateinit var downloader: ModelDownloader
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        channel(this)
        ServiceCompat.startForeground(
            this, NOTIF_ID, notification("Preparing download", 0, 0),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        scope.launch {
            downloader.state.collectLatest { map ->
                val running = map.values.filterIsInstance<ModelDownload.Running>()
                val nm = getSystemService(NotificationManager::class.java)
                when {
                    running.isNotEmpty() -> {
                        val bytes = running.sumOf { it.bytes }; val total = running.sumOf { it.total }
                        nm.notify(NOTIF_ID, notification("Downloading AI model · ${bytes / 1_000_000} / ${total / 1_000_000} MB", bytes, total))
                    }
                    map.values.any { it is ModelDownload.Verifying } -> nm.notify(NOTIF_ID, notification("Checking the file", 0, 0))
                    !downloader.active -> stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun notification(text: String, done: Long, total: Long) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("Gym Buddy smart suggestions")
        .setContentText(text)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setProgress(if (total > 0) 1000 else 0, if (total > 0) (done * 1000 / total).toInt() else 0, total <= 0)
        .build()

    companion object {
        private const val CHANNEL = "model_download"
        private const val NOTIF_ID = 4107

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, ModelDownloadService::class.java))

        private fun channel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "AI model downloads", NotificationManager.IMPORTANCE_LOW))
            }
        }
    }
}
