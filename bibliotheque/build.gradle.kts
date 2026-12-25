import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.sqldelight)
}

kotlin {
    android {
        namespace = "org.darknix.music.bibliotheque"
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
            // Flow fait partie de l'interface.
            api(libs.coroutines.core)
        }
        // Lecture de l'en-tête et mise de côté du fichier : Android et Windows tournent sur une JVM.
        val jvmShared = create("jvmShared") { dependsOn(commonMain.get()) }
        androidMain {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.sqldelight.android.driver)
            }
        }
        jvmMain {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.sqldelight.jvm.driver)
            }
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
        }
    }
}

sqldelight {
    databases {
        create("LibraryDatabase") {
            packageName.set("org.darknix.music.bibliotheque.db")
            // Instantané de chaque version du schéma : les migrations sont vérifiées contre lui.
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
