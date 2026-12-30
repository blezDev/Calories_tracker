plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.android.compose)
    alias(libs.plugins.gb.hilt)
}


dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}
