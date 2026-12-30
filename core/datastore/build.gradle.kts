plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.hilt)
}

dependencies {
    implementation(project(":core:model"))
    api(libs.androidx.datastore.preferences)
}
