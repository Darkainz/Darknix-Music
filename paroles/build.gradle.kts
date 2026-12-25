plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domaine"))
    implementation(libs.coroutines.core)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}
