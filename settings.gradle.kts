pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Uniquement pour innertubex et ses briques.
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.MetrolistGroup.*") }
        }
    }
}

rootProject.name = "darknix-music"

include(
    ":domaine",
    ":source",
    ":lecteur",
    ":bibliotheque",
    ":paroles",
    ":saisie-tv",
    ":ui",
    ":app-android",
    ":app-windows",
)
