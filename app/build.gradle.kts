import java.util.Properties

plugins {
    alias(libs.plugins.gb.android.application)
    alias(libs.plugins.gb.android.compose)
    alias(libs.plugins.gb.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Keys and the keystore live in the private repo blezDev/gymbuddy-secrets, cloned next to this project.
// local.properties: secretsDir=../gymbuddy-secrets  (CI checks it out with SECRETS_REPO_TOKEN).
// Missing secrets never break the build: keys default to "" and release falls back to debug signing.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val secretsDir = (localProps.getProperty("secretsDir") ?: System.getenv("GB_SECRETS_DIR"))
    ?.let { rootProject.file(it) }
val secrets = Properties().apply {
    secretsDir?.resolve("secrets.properties")?.takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(name: String): String = secrets.getProperty(name) ?: System.getenv(name) ?: ""

android {
    namespace = "com.blez.caloriestracker"

    defaultConfig {
        applicationId = "com.blez.caloriestracker"
        // CI passes these from the v* tag; local builds use the defaults.
        versionCode = providers.gradleProperty("gb.versionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("gb.versionName").orNull ?: "0.1.0"
        // Public repo used by the in-app updater (GitHub Releases).
        buildConfigField("String", "GITHUB_REPO", "\"blezDev/Calories_tracker\"")
        // Used from M2/M3 on; empty until the secrets repo is present.
        listOf("EXERCISEDB_API_KEY", "RECIPE_API_KEY", "UNSPLASH_ACCESS_KEY", "PIXABAY_API_KEY").forEach {
            buildConfigField("String", it, "\"${secret(it)}\"")
        }
    }

    signingConfigs {
        val keystore = secretsDir?.resolve("release.jks")
        if (keystore != null && keystore.exists()) {
            create("release") {
                storeFile = keystore
                storePassword = secret("KEYSTORE_PASSWORD")
                keyAlias = secret("KEY_ALIAS")
                keyPassword = secret("KEY_PASSWORD")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // Phones only: drop x86 native libs (emulators) to roughly halve the download.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
                keepRules { files.add(file("proguard-rules.pro")) }
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.profileinstaller)
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:navigation"))
    implementation(project(":core:haptics"))
    implementation(project(":core:llm"))
    implementation(project(":core:voice"))

    implementation(project(":feature:onboarding:impl"))
    implementation(project(":feature:home:impl"))
    implementation(project(":feature:food:impl"))
    implementation(project(":feature:hydration:impl"))
    implementation(project(":feature:settings:impl"))
    implementation(project(":feature:updates:impl"))
    implementation(project(":feature:workout:impl"))
    implementation(project(":feature:body:impl"))
    implementation(project(":feature:grooming:impl"))
    implementation(project(":feature:alarms:impl"))
    implementation(project(":feature:progress:impl"))
    implementation(project(":feature:widgets:impl"))
    implementation(project(":feature:themes:impl"))
    implementation(project(":feature:recipes:impl"))
    implementation(project(":feature:coach:impl"))
    implementation(project(":feature:voice:impl"))
    implementation(project(":feature:extras:impl"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(project(":core:network"))
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.serialization.json)
}
