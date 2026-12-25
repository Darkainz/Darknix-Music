plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domaine"))
    // Flow fait partie de l'interface.
    api(libs.coroutines.core)
}
