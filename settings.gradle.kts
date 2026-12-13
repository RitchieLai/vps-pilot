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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "VPS Pilot"

include(":app")

// Core
include(":core:common")
include(":core:model")
include(":core:design")
include(":core:ui")
include(":core:security")
include(":core:datastore")

// Domain
include(":domain")

// Data
include(":data:db")
include(":data:ssh")
include(":data:net")
include(":data:vpn")

// Features
include(":feature:dashboard")
include(":feature:servers")
include(":feature:nettest")
include(":feature:settings")
