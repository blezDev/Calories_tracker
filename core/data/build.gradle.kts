plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.hilt)
}

dependencies {
    api(project(":core:domain"))
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(libs.androidx.room.runtime)
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
}
