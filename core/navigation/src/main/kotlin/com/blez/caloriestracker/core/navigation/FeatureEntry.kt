package com.blez.caloriestracker.core.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/** A bottom-bar tab a feature contributes. Lower [order] comes first. */
data class TopLevelTab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val order: Int,
)

/**
 * Each feature's :impl module adds one FeatureEntry via Hilt `@IntoSet`.
 * The app collects the set and builds the nav graph, so adding or removing a feature never touches the app's code.
 */
interface FeatureEntry {
    val tab: TopLevelTab? get() = null
    fun register(builder: NavGraphBuilder, navController: NavHostController)
}


/**
 * Something a feature draws above every screen (e.g. the "update available" dialog).
 * Added via Hilt `@IntoSet`; the app renders all of them.
 */
interface AppOverlay {
    @androidx.compose.runtime.Composable
    fun Content()
}
