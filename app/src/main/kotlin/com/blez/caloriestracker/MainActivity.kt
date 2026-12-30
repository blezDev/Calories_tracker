package com.blez.caloriestracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GymBuddyTheme
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.navigation.AppOverlay
import com.blez.caloriestracker.core.navigation.FeatureEntry
import com.blez.caloriestracker.feature.home.api.HomeRoute
import com.blez.caloriestracker.feature.onboarding.api.OnboardingRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var entries: Set<@JvmSuppressWildcards FeatureEntry>
    @Inject lateinit var overlays: Set<@JvmSuppressWildcards AppOverlay>
    @Inject lateinit var users: UserRepository
    @Inject lateinit var haptics: HapticEngine
    @Inject lateinit var themes: com.blez.caloriestracker.core.designsystem.ThemeSource

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark UI everywhere, so always light system-bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                users.settings.collect { haptics.intensity = it.hapticIntensity }
            }
        }
        setContent {
            val spec by themes.current.collectAsStateWithLifecycle(initialValue = (themes.current as? kotlinx.coroutines.flow.StateFlow)?.value ?: com.blez.caloriestracker.core.designsystem.Themes.Buddy)
            androidx.compose.runtime.LaunchedEffect(spec.hapticScale) { haptics.themeScale = spec.hapticScale }
            GymBuddyTheme(spec) {
                val complete by users.onboardingComplete.collectAsStateWithLifecycle(initialValue = null)
                Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
                    val done = complete ?: return@Box
                    // Finishing or redoing onboarding flips this flag; a fresh nav graph starts at the right place.
                    key(done) {
                        GymBuddyNavHost(
                            startDestination = if (done) HomeRoute else OnboardingRoute,
                            entries = entries,
                            showBottomBar = done,
                        )
                    }
                    if (done) overlays.forEach { it.Content() }
                }
            }
        }
    }
}
