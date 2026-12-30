plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:coach:api"))
    implementation(project(":feature:settings:api"))
    implementation(project(":core:voice"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}
