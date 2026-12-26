plugins {
    alias(libs.plugins.kotlin.jvm)
}

// APP_VERSION, écrite d'après gradle.properties : le code et l'APK ne peuvent pas diverger.
val generateVersion by tasks.registering {
    val version = providers.gradleProperty("darknix.version")
    val output = layout.buildDirectory.dir("generated/version")
    inputs.property("version", version)
    outputs.dir(output)
    doLast {
        val file = output.get().file("org/darknix/music/domaine/Version.kt").asFile
        file.parentFile.mkdirs()
        file.writeText("package org.darknix.music.domaine\n\nconst val APP_VERSION = \"${version.get()}\"\n")
    }
}

kotlin.sourceSets.main {
    kotlin.srcDir(generateVersion)
}

dependencies {
    testImplementation(libs.kotlin.test)
}
