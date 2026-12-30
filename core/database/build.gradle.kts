plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.hilt)
    alias(libs.plugins.gb.room)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.kotlinx.serialization.json)
}
