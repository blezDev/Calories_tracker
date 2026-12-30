plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:progress:api"))
    implementation(libs.androidx.core.ktx)
}
