plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Aucune dépendance vers ui : le serveur et le QR se testent seuls, sur la JVM.
dependencies {
    implementation(libs.qrcodegen)
    testImplementation(libs.kotlin.test)
    // Relit le QR produit, pour les tests seulement.
    testImplementation(libs.zxing.core)
}
