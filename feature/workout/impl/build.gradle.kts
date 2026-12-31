plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:workout:api"))
    implementation(project(":feature:coach:api"))
    implementation(project(":core:voice"))
    implementation(project(":feature:grooming:api"))
    implementation(project(":feature:body:api"))
    implementation(project(":feature:progress:api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui.compose)
}
