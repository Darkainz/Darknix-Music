plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":bibliotheque"))
    implementation(project(":lecteur"))
    implementation(project(":paroles"))
    implementation(project(":source"))
    // Dispatchers.Main sur le bureau.
    implementation(libs.coroutines.swing)
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "org.darknix.music.MainKt"
    }
}
