plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:food:api"))
    implementation(project(":feature:voice:api"))
    implementation(project(":feature:recipes:api"))
    implementation(project(":feature:extras:api"))
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.devanagari)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.activity.compose)
}
