package com.blez.caloriestracker.feature.alarms.api

import kotlinx.serialization.Serializable

/** Alarms, reminders, sleep log and gym bag. */
@Serializable data object AlarmsRoute
/** Add (id 0) or edit an alarm. */
@Serializable data class AlarmEditRoute(val id: Long = 0, val type: String = "WAKE")
