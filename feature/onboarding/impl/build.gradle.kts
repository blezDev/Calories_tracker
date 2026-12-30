plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:onboarding:api"))
    implementation(project(":feature:hydration:api"))
    implementation(libs.androidx.activity.compose)
}
