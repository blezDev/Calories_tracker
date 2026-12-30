plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:workout:api"))
    implementation(project(":feature:body:api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui.compose)
}
