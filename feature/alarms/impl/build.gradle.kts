plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:alarms:api"))
    implementation(project(":feature:hydration:api"))
    implementation(project(":core:voice"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
}
