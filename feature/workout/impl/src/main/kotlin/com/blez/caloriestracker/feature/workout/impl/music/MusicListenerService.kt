package com.blez.caloriestracker.feature.workout.impl.music

import android.service.notification.NotificationListenerService

/**
 * Android only lets apps see other apps' media sessions if they hold notification access.
 * This service exists for that grant; it never reads or stores notifications.
 */
class MusicListenerService : NotificationListenerService()
