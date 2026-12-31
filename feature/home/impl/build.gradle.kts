plugins {
    alias(libs.plugins.gb.android.feature)
}

dependencies {
    implementation(project(":feature:progress:api"))
    implementation(project(":feature:alarms:api"))
    api(project(":feature:home:api"))
    implementation(project(":feature:voice:api"))
    implementation(project(":feature:coach:api"))
    implementation(project(":feature:food:api"))
    implementation(project(":feature:hydration:api"))
    implementation(project(":feature:settings:api"))
    implementation(project(":feature:body:api"))
    implementation(project(":feature:workout:api"))
    implementation(project(":feature:recipes:api"))
    implementation(project(":feature:extras:api"))
}
