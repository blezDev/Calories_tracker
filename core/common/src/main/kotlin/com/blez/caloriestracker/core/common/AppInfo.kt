package com.blez.caloriestracker.core.common

/** Build facts the app module provides, so lower modules don't need the app's BuildConfig. */
interface AppInfo {
    val versionName: String
    val versionCode: Int
    val githubRepo: String
    val isDebug: Boolean
}
