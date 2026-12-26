plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "org.darknix.music"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        applicationId = "org.darknix.music"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
        versionCode = 1
        versionName = providers.gradleProperty("darknix.version").get()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":bibliotheque"))
    implementation(project(":lecteur"))
    implementation(project(":paroles"))
    implementation(project(":saisie-tv"))
    implementation(project(":source"))
    implementation(libs.coroutines.android)
    implementation(libs.media3.session)
    implementation(libs.activity.compose)
}
