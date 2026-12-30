plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    api(project(":feature:updates:api"))
    implementation(project(":core:network"))
}
