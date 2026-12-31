package com.blez.caloriestracker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.navigation.FeatureEntry

@Composable
fun GymBuddyNavHost(startDestination: Any, entries: Set<FeatureEntry>, showBottomBar: Boolean, openTab: String? = null, onTabOpened: () -> Unit = {}) {
    val navController = rememberNavController()
    val tabs = remember(entries) { entries.mapNotNull { it.tab }.sortedBy { it.order } }
    // Launcher shortcuts: jump to a tab by its label.
    androidx.compose.runtime.LaunchedEffect(openTab) {
        val want = openTab ?: return@LaunchedEffect
        tabs.firstOrNull { it.label.equals(want, ignoreCase = true) }?.let { tab ->
            runCatching {
                navController.navigate(tab.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        onTabOpened()
    }
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onTab = tabs.any { t -> destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            // Quick, light transitions: the default is a slow 700 ms cross-fade.
            fun isTab(d: androidx.navigation.NavDestination) = tabs.any { t -> d.hierarchy.any { it.hasRoute(t.route::class) } }
            NavHost(
                navController, startDestination = startDestination,
                enterTransition = {
                    if (isTab(initialState.destination) && isTab(targetState.destination)) fadeIn(tween(150))
                    else slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 10 } + fadeIn(tween(200))
                },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = {
                    if (isTab(initialState.destination) && isTab(targetState.destination)) fadeOut(tween(120))
                    else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 10 } + fadeOut(tween(160))
                },
            ) {
                entries.forEach { it.register(this, navController) }
            }
        }
        if (showBottomBar && onTab) {
            NavigationBar(containerColor = Gb.spec.navBar) {
                tabs.forEach { tab ->
                    val selected = destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label, style = Gb.type.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Gb.spec.onAccent,
                            selectedTextColor = Gb.spec.accent,
                            indicatorColor = Gb.spec.accent,
                            unselectedIconColor = Gb.spec.textMuted,
                            unselectedTextColor = Gb.spec.textMuted,
                        ),
                    )
                }
            }
        }
    }
}

