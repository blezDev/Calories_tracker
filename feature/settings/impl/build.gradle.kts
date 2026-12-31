plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    implementation(project(":feature:themes:api"))
    implementation(project(":feature:extras:api"))
    implementation(project(":feature:progress:api"))
    implementation(project(":feature:alarms:api"))
    api(project(":feature:settings:api"))
    implementation(project(":feature:hydration:api"))
    implementation(project(":feature:updates:api"))
    implementation(libs.androidx.activity.compose)
    implementation(project(":core:voice"))
}
