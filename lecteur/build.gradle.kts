plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domaine"))
    // StateFlow fait partie de l'interface.
    api(libs.coroutines.core)
}
