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
    }
}

rootProject.name = "darknix-music"

include(
    ":domaine",
    ":source",
    ":lecteur",
    ":bibliotheque",
    ":paroles",
    ":ui",
    ":app-android",
    ":app-windows",
)
