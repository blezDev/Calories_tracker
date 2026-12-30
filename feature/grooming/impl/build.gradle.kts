plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:grooming:api"))
    implementation(project(":feature:coach:api"))
    implementation(project(":core:voice"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.face.detection)
}
