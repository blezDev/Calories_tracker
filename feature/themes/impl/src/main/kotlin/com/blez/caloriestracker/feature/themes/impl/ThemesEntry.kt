package com.blez.caloriestracker.feature.themes.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.designsystem.ThemeSource
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.themes.api.ThemeStudioRoute
import com.blez.caloriestracker.feature.themes.api.ThemesRoute
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class ThemesEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<ThemesRoute> {
            ThemesScreen(hiltViewModel(), onBack = { navController.popBackStack() }, onStudio = { navController.navigate(ThemeStudioRoute(it)) })
        }
        builder.composable<ThemeStudioRoute> { ThemeStudioScreen(hiltViewModel(), onBack = { navController.popBackStack() }) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ThemesModule {
    @Binds @IntoSet abstract fun entry(e: ThemesEntry): FeatureEntry
    @Binds abstract fun source(r: ThemeRegistry): ThemeSource
}
