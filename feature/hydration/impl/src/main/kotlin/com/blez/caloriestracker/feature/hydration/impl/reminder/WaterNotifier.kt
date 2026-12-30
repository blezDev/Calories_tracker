package com.blez.caloriestracker.feature.hydration.impl.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.blez.caloriestracker.feature.hydration.impl.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WaterNotifier @Inject constructor(@ApplicationContext private val context: Context) {

    fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.water_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.water_channel_desc) },
        )
    }

    fun showReminder(consumedMl: Int, targetMl: Int, glassesBehind: Int) {
        val text = context.getString(R.string.water_text, liters(consumedMl), liters(targetMl), glassesBehind)
        post(
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentTitle(context.getString(R.string.water_title))
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openApp())
                .addAction(0, context.getString(R.string.water_action_one), action(WaterActionReceiver.ACTION_ADD, 1))
                .addAction(0, context.getString(R.string.water_action_two), action(WaterActionReceiver.ACTION_ADD, 2))
                .addAction(0, context.getString(R.string.water_action_snooze), action(WaterActionReceiver.ACTION_SNOOZE, 0))
                .build(),
        )
    }

    fun showLogged(consumedMl: Int, targetMl: Int) {
        post(
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentTitle(context.getString(R.string.water_logged, liters(consumedMl), liters(targetMl)))
                .setTimeoutAfter(4_000)
                .setSilent(true)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun dismiss() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun post(n: android.app.Notification) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
    }

    private fun action(action: String, glasses: Int): PendingIntent = PendingIntent.getBroadcast(
        context, action.hashCode() + glasses,
        Intent(context, WaterActionReceiver::class.java).setAction(action).putExtra(WaterActionReceiver.EXTRA_GLASSES, glasses),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun liters(ml: Int) = "%.2f".format(ml / 1000.0).trimEnd('0').trimEnd('.')

    companion object {
        const val CHANNEL_ID = "water_reminders"
        const val NOTIFICATION_ID = 4101
    }
}
