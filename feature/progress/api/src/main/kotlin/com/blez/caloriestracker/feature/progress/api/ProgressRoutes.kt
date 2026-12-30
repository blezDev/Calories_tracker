package com.blez.caloriestracker.feature.progress.api

import kotlinx.serialization.Serializable

/** Level, streak, quests, badges, exercise cards and the year heat-strip. */
@Serializable data object ProgressRoute
/** Story-style weekly report card; weekStartEpochDay -1 = last finished week. */
@Serializable data class WeeklyReportRoute(val weekStartEpochDay: Long = -1)
/** Weigh-ins, the smoothed trend, measured maintenance kcal and the goal forecast. */
@Serializable data object WeightRoute
