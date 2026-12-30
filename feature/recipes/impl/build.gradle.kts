plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:recipes:api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(project(":core:voice"))
    implementation(libs.androidx.activity.compose)
}
