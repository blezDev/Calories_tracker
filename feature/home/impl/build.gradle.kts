plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    api(project(":feature:home:api"))
    implementation(project(":feature:food:api"))
    implementation(project(":feature:hydration:api"))
    implementation(project(":feature:settings:api"))
    implementation(project(":feature:body:api"))
    implementation(project(":feature:workout:api"))
}
