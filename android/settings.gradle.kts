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

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "PitWall"

include(":app")
include(":core:domain")
include(":core:data")
include(":core:ui")
include(":core:auth")
include(":feature:races")
include(":feature:leagues")
include(":feature:settings")

file("auth").listFiles().orEmpty()
    .filter { it.resolve("build.gradle.kts").isFile }
    .forEach { include(":auth:${it.name}") }
