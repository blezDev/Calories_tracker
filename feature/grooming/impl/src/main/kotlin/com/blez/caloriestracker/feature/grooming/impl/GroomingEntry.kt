package com.blez.caloriestracker.feature.grooming.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.coach.api.CoachRoute
import com.blez.caloriestracker.feature.grooming.api.GroomQuizRoute
import com.blez.caloriestracker.feature.grooming.api.GroomScanRoute
import com.blez.caloriestracker.feature.grooming.api.GroomingRoute
import com.blez.caloriestracker.feature.grooming.impl.scan.ScanScreen
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class GroomingEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<GroomingRoute> {
            GroomingScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onScan = { navController.navigate(GroomScanRoute) },
                onQuiz = { navController.navigate(GroomQuizRoute()) },
                onAsk = { navController.navigate(CoachRoute(it, send = true)) },
            )
        }
        builder.composable<GroomScanRoute> {
            ScanScreen(
                hiltViewModel(),
                onClose = { navController.popBackStack() },
                onSaved = { needQuiz ->
                    navController.popBackStack()
                    if (needQuiz) navController.navigate(GroomQuizRoute(afterScan = true))
                },
            )
        }
        builder.composable<GroomQuizRoute> {
            QuizScreen(hiltViewModel(), onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class GroomingModule {
    @Binds @IntoSet abstract fun entry(e: GroomingEntry): FeatureEntry
}
