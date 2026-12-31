pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Calories tracker"

include(":app")

// Core
include(":core:model")
include(":core:common")
include(":core:domain")
include(":core:database")
include(":core:datastore")
include(":core:data")
include(":core:network")
include(":core:designsystem")
include(":core:ui")
include(":core:navigation")
include(":core:haptics")
include(":core:llm")
include(":core:voice")

include(":feature:widgets:impl")

// Features (api + impl)
listOf("onboarding", "home", "food", "hydration", "settings", "updates", "workout", "body", "recipes", "coach", "voice", "grooming", "alarms", "progress", "themes", "extras").forEach { feature ->
    include(":feature:$feature:api")
    include(":feature:$feature:impl")
}
