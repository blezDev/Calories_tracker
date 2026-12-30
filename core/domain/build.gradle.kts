plugins {
    alias(libs.plugins.gb.jvm.library)
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
}
