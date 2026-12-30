plugins {
    alias(libs.plugins.gb.android.library)
    alias(libs.plugins.gb.android.compose)
}

dependencies {
    api(libs.androidx.compose.material3)
    api(libs.kotlinx.coroutines.core)
}
