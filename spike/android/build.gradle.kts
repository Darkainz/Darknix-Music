plugins {
    id("com.android.application")
}

android {
    namespace = "org.darknix.spike"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.darknix.spike"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets["main"].kotlin.srcDir("../shared")
}

dependencies {
    implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.14.0")
    implementation("io.ktor:ktor-client-okhttp:3.6.2")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
}
