plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:extras:api"))
    implementation(project(":feature:food:api"))
    implementation(project(":feature:recipes:api"))
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.activity.compose)
}
