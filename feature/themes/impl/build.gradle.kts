plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:themes:api"))
    implementation(libs.androidx.activity.compose)
}
