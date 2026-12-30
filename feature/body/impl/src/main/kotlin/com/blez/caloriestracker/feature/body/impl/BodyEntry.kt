package com.blez.caloriestracker.feature.body.impl

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.body.api.InjuriesRoute
import com.blez.caloriestracker.feature.body.api.PhotoCameraRoute
import com.blez.caloriestracker.feature.body.api.PhotoCompareRoute
import com.blez.caloriestracker.feature.body.api.PhotosRoute
import com.blez.caloriestracker.feature.body.api.TimelapseRoute
import com.blez.caloriestracker.feature.body.impl.camera.CameraScreen
import com.blez.caloriestracker.feature.body.impl.compare.CompareScreen
import com.blez.caloriestracker.feature.body.impl.gallery.PhotosScreen
import com.blez.caloriestracker.feature.body.impl.timelapse.TimelapseScreen
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class BodyEntry @Inject constructor() : FeatureEntry {
    override fun register(builder: NavGraphBuilder, navController: NavHostController) {
        builder.composable<PhotosRoute> {
            PhotosScreen(
                hiltViewModel(),
                onBack = { navController.popBackStack() },
                onCamera = { navController.navigate(PhotoCameraRoute(it.name)) },
                onCompare = { s, before, after -> navController.navigate(PhotoCompareRoute(s.name, before, after)) },
                onTimelapse = { navController.navigate(TimelapseRoute(it.name)) },
            )
        }
        builder.composable<PhotoCameraRoute> {
            CameraScreen(hiltViewModel(), onDone = { navController.popBackStack() })
        }
        builder.composable<PhotoCompareRoute> {
            CompareScreen(hiltViewModel(), onBack = { navController.popBackStack() })
        }
        builder.composable<InjuriesRoute> {
            com.blez.caloriestracker.feature.body.impl.injury.InjuryScreen(hiltViewModel(), onBack = { navController.popBackStack() })
        }
        builder.composable<TimelapseRoute> {
            TimelapseScreen(hiltViewModel(), onBack = { navController.popBackStack() })
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BodyModule {
    @Binds @IntoSet abstract fun entry(e: BodyEntry): FeatureEntry
}
