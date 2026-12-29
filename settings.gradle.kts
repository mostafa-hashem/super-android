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
        maven {
            url = uri("https://jitpack.io")
            content {
                includeGroupByRegex("com\\.github\\.topjohnwu.*")
            }
        }
    }
}

rootProject.name = "super-android"

include(
    ":app",
    ":core:liquidglass",
    ":core:designsystem",
    ":core:domain",
    ":core:data",
    ":core:android-interop",
    ":core:privilege",
    ":feature:smartclean",
    ":feature:apps",
    ":feature:storage",
    ":feature:health",
    ":feature:settings",
    ":benchmark",
)
