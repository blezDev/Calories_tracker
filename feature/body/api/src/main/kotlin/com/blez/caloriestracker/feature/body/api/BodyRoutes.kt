package com.blez.caloriestracker.feature.body.api

import kotlinx.serialization.Serializable

/** Progress photos and selfies; [series] is a PhotoSeries name. */
@Serializable data class PhotosRoute(val series: String = "FACE")
@Serializable data class PhotoCameraRoute(val series: String)
/** 0 ids mean "oldest" / "newest". */
@Serializable data class PhotoCompareRoute(val series: String, val beforeId: Long = 0, val afterId: Long = 0)
@Serializable data class TimelapseRoute(val series: String)
/** Injury log: body diagram, daily check-in, history. */
@Serializable data object InjuriesRoute
