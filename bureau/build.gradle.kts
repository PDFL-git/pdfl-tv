import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

// numéro de version = numéro de la fabrication GitHub
val numero = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// code commun avec l'appli TV : modèles, règle des pistes, connexion au serveur
sourceSets["main"].kotlin.srcDir("../commun")

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("net.java.dev.jna:jna:5.15.0")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
}

compose.desktop {
    application {
        mainClass = "fr.pdfl.bureau.MainKt"
        jvmArgs += listOf("-Djna.encoding=UTF-8", "-Dfile.encoding=UTF-8")
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "PDFL"
            packageVersion = "1.0.$numero"
            description = "PDFL TV"
            vendor = "PDFL"
            includeAllModules = true
            // libmpv-2.dll (lecteur) copiée ici par la fabrication
            appResourcesRootDir.set(project.layout.projectDirectory.dir("ressources"))
            windows {
                menu = true
                menuGroup = "PDFL"
                shortcut = true
                perUserInstall = true          // installation sans droits administrateur (mises à jour depuis l'appli)
                dirChooser = false
                upgradeUuid = "7c1f2d0e-5a4b-4e8c-9d3a-2b6f0c8e1a55"
                iconFile.set(project.layout.projectDirectory.file("icone.ico"))
            }
        }
    }
}
