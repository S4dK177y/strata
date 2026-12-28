pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "Strata"

include(
    ":app",
    ":core:model",
    ":core:finance",
    ":core:designsystem",
    ":core:database",
    ":core:network",
    ":core:security",
    ":core:data",
    ":feature:auth",
    ":feature:operations",
    ":feature:capital",
    ":feature:plans",
    ":feature:push-capture",
    ":feature:widgets",
    ":feature:stories-wrapped",
    ":feature:admin"
)
