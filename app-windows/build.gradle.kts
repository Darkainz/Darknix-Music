import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask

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

// Les icônes de la fenêtre ; le .ico, lui, ne sert qu'à jpackage.
sourceSets.main {
    resources.srcDir("icons")
    resources.exclude("*.ico")
}

val appName = "Darknix Music"
val appVersion = providers.gradleProperty("darknix.version").get()

// Le JDK d'Android Studio n'a pas jpackage. On prend un Temurin 17 installé, sans écrire de chemin :
// jamais un JDK d'Oracle dans l'application distribuée.
val temurinHome =
    runCatching {
        javaToolchains
            .launcherFor {
                languageVersion.set(JavaLanguageVersion.of(17))
                vendor.set(JvmVendorSpec.ADOPTIUM)
            }.get()
            .metadata
            .installationPath
            .asFile
            .absolutePath
    }.getOrNull()

// Sans Temurin, seul l'empaquetage échoue : le reste du projet se construit.
if (temurinHome == null) {
    tasks.withType<AbstractJPackageTask>().configureEach {
        doFirst { throw GradleException("L'empaquetage Windows demande un JDK Temurin (Adoptium) 17 installé.") }
    }
}

compose.desktop {
    application {
        mainClass = "org.darknix.music.MainKt"
        temurinHome?.let { javaHome = it }

        // Pas de réduction du code de la version bureau.
        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = appName
            packageVersion = appVersion
            vendor = "Darkainz"
            description = "Open source music streaming player"
            licenseFile.set(rootProject.file("LICENSE"))
            // S'ajoutent aux modules de base de Compose (dont jdk.crypto.ec, pour le HTTPS).
            modules("java.sql", "jdk.unsupported", "java.management", "java.instrument")

            windows {
                perUserInstall = true
                menu = true
                menuGroup = appName
                shortcut = true
                dirChooser = true
                // Ne jamais changer : c'est ce qui permet à une nouvelle version de remplacer l'ancienne.
                upgradeUuid = "66128ec2-cf28-4d1e-abc2-79af1a210f9d"
                iconFile.set(project.file("icons/darknix.ico"))
            }
        }
    }
}

// La même image d'application que les installateurs, en zip : à décompresser et lancer sans installation.
tasks.register<Zip>("packagePortableZip") {
    group = "compose desktop"
    description = "Zip portable de l'application Windows."
    dependsOn("createDistributable")
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    from(rootProject.file("LICENSE")) { into(appName) }
    archiveFileName.set("Darknix-Music-$appVersion-windows-x64-portable.zip")
    destinationDirectory.set(layout.buildDirectory.dir("compose/binaries/main/portable"))
}
