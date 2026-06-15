pluginManagement {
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

rootProject.name = "Mnemosyne"

include(":app")

include(":core:common")
include(":core:domain")
include(":core:database")
include(":core:data")
include(":core:security")
include(":core:designsystem")
include(":core:ui")

include(":navigation")
include(":sync")

include(":feature:capture")
include(":feature:chat")
include(":feature:timeline")
include(":feature:entry")
include(":feature:dashboard")
include(":feature:graph")
include(":feature:insights")
include(":feature:search")
include(":feature:settings")
include(":feature:auth")
