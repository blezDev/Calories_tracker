package com.blez.caloriestracker.feature.voice.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.dialog
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.coach.api.CoachRoute
import com.blez.caloriestracker.feature.recipes.api.WhatCanICookRoute
import com.blez.caloriestracker.feature.settings.api.SettingsRoute
import com.blez.caloriestracker.feature.voice.api.VoiceRoute
import com.blez.caloriestracker.feature.workout.api.LoggerRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class VoiceEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.dialog<VoiceRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                VoiceSheet(hiltViewModel()) { nav ->
                    navController.popBackStack()
                    when (nav) {
                        is VoiceNav.Coach -> navController.navigate(CoachRoute(nav.question, send = true))
                        is VoiceNav.Cook -> navController.navigate(WhatCanICookRoute(nav.ingredients.joinToString(", ")))
                        VoiceNav.Logger -> navController.navigate(LoggerRoute) { launchSingleTop = true }
                        VoiceNav.Settings -> navController.navigate(SettingsRoute)
                        VoiceNav.Close -> Unit
                    }
                }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class VoiceModule {
    @Binds @IntoSet abstract fun entry(e: VoiceEntry): FeatureEntry
}
