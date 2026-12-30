plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:voice:api"))
    implementation(project(":core:voice"))
    implementation(project(":feature:coach:api"))
    implementation(project(":feature:recipes:api"))
    implementation(project(":feature:workout:api"))
    implementation(project(":feature:settings:api"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}
