import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "org.darknix.music.lecteur"
        compileSdk =
            libs.versions.compileSdk
                .get()
                .toInt()
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    // À déclarer explicitement quand des liens dependsOn s'ajoutent au modèle par défaut.
    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api(project(":domaine"))
            // La source est un paramètre du contrôleur.
            api(project(":source"))
            // StateFlow fait partie de l'interface.
            api(libs.coroutines.core)
        }
        // Code partagé par les deux moteurs : Android et Windows tournent sur une JVM.
        val jvmShared = create("jvmShared") { dependsOn(commonMain.get()) }
        androidMain {
            dependsOn(jvmShared)
            dependencies {
                // Dispatchers.Main, et les types Media3 utilisés par le service.
                implementation(libs.coroutines.android)
                api(libs.media3.common)
                implementation(libs.media3.datasource)
                implementation(libs.media3.exoplayer)
            }
        }
        jvmMain {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.vlcj)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
        }
    }
}
