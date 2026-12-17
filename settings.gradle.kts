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
        // 本地 maven 仓库：存放 Xray 内核 AAR
        // AGP 不允许 Library 直接依赖本地 .aar 文件，
        // 通过标准 maven 坐标引入即可规避该限制
        maven { url = uri("$rootDir/maven") }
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
include(":feature:vpn")
include(":feature:nettest")
include(":feature:terminal")
include(":feature:history")
include(":feature:settings")
