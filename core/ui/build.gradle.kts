plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.android.compose)
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(libs.androidx.core.ktx)
}
