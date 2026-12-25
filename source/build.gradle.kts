plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domaine"))
    // La source fournit aussi des paroles (LyricsProvider).
    api(project(":paroles"))
}
