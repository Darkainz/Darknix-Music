plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// 0.1.0 donne 100 : deux chiffres pour le mineur et pour le correctif, donc 99 au plus.
val appVersion = providers.gradleProperty("darknix.version").get()
val appVersionCode =
    Regex("""(\d{1,4})\.(\d{1,2})\.(\d{1,2})""")
        .matchEntire(appVersion)
        ?.destructured
        ?.let { (major, minor, patch) -> major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt() }
        ?.takeIf { it > 0 }
        ?: throw GradleException(
            "darknix.version doit s'écrire majeur.mineur.correctif, au-dessus de 0.0.0, " +
                "mineur et correctif de 0 à 99. Valeur lue : '$appVersion'.",
        )

// La clé de signature reste hors du dépôt : propriétés Gradle ou variables d'environnement.
val signingNames =
    listOf("DARKNIX_KEYSTORE", "DARKNIX_KEYSTORE_PASSWORD", "DARKNIX_KEY_ALIAS", "DARKNIX_KEY_PASSWORD")
val signingValues =
    signingNames.associateWith { name ->
        providers
            .gradleProperty(name)
            .orElse(providers.environmentVariable(name))
            .orNull
            ?.takeIf { it.isNotBlank() }
    }
val missingSigningNames = signingNames.filter { signingValues[it] == null }

// Un réglage incomplet n'arrête que la version release : la version debug n'en a pas besoin.
if (missingSigningNames.isNotEmpty() && missingSigningNames.size < signingNames.size) {
    val message =
        "Signature release incomplète, il manque : ${missingSigningNames.joinToString()}. " +
            "Définir les quatre valeurs, ou aucune pour un APK non signé."
    tasks.matching { it.name == "preReleaseBuild" }.configureEach {
        doFirst { throw GradleException(message) }
    }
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
        versionCode = appVersionCode
        versionName = appVersion
    }
    // Sans les quatre valeurs, l'APK release reste non signé : jamais de repli sur la clé de debug.
    val releaseSigning =
        if (missingSigningNames.isEmpty()) {
            signingConfigs.create("release") {
                storeFile = file(signingValues.getValue("DARKNIX_KEYSTORE")!!)
                storePassword = signingValues.getValue("DARKNIX_KEYSTORE_PASSWORD")
                keyAlias = signingValues.getValue("DARKNIX_KEY_ALIAS")
                keyPassword = signingValues.getValue("DARKNIX_KEY_PASSWORD")
            }
        } else {
            null
        }
    buildTypes {
        release {
            signingConfig = releaseSigning
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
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
