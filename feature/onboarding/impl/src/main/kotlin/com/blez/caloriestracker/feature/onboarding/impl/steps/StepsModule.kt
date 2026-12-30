package com.blez.caloriestracker.feature.onboarding.impl.steps

import com.blez.caloriestracker.feature.onboarding.impl.OnboardingStep
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Steps register here; order comes from each step's `order` (gaps leave room, e.g. 100 = on-device model check in M3). */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class StepsModule {
    @Binds @IntoSet abstract fun welcome(s: WelcomeStep): OnboardingStep
    @Binds @IntoSet abstract fun about(s: AboutYouStep): OnboardingStep
    @Binds @IntoSet abstract fun goal(s: GoalStep): OnboardingStep
    @Binds @IntoSet abstract fun activity(s: ActivityStep): OnboardingStep
    @Binds @IntoSet abstract fun training(s: TrainingStep): OnboardingStep
    @Binds @IntoSet abstract fun food(s: FoodPrefsStep): OnboardingStep
    @Binds @IntoSet abstract fun health(s: HealthStep): OnboardingStep
    @Binds @IntoSet abstract fun sleep(s: SleepStep): OnboardingStep
    @Binds @IntoSet abstract fun permissions(s: PermissionsStep): OnboardingStep
    @Binds @IntoSet abstract fun summary(s: SummaryStep): OnboardingStep
}
