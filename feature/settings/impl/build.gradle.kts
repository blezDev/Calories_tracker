plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:settings:api"))
    implementation(project(":feature:hydration:api"))
    implementation(project(":feature:updates:api"))
}
