package com.blez.caloriestracker.feature.updates.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.AppOverlay
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.updates.api.UpdatesRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class UpdatesEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<UpdatesRoute> { UpdatesScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class UpdatesModule {
    @Binds @IntoSet abstract fun entry(e: UpdatesEntry): FeatureEntry
    @Binds @IntoSet abstract fun overlay(o: UpdateOverlay): AppOverlay
}
