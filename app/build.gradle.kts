plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// numéro de version = numéro de la fabrication GitHub (chaque version s'installe par-dessus la précédente)
val numero = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "fr.pdfl.tv"
    compileSdk = 35
    defaultConfig {
        applicationId = "fr.pdfl.tv"
        minSdk = 26
        targetSdk = 35
        versionCode = numero
        versionName = "0.$numero"
    }
    // clé de signature : secrets GitHub (ANDROID_KEYSTORE_B64 décodé dans pdfl.jks, ANDROID_KEYSTORE_PASS) ;
    // sans eux, clé de débogage (chaque version devra alors être désinstallée avant d'installer la suivante)
    val cle = file("../pdfl.jks")
    signingConfigs {
        create("pdfl") {
            if (cle.exists()) {
                storeFile = cle
                storePassword = System.getenv("ANDROID_KEYSTORE_PASS")?.trim()
                keyAlias = "pdfl"
                keyPassword = System.getenv("ANDROID_KEYSTORE_PASS")?.trim()
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (cle.exists()) signingConfigs.getByName("pdfl") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // code commun avec l'appli PC (modèles, règle des pistes, connexion au serveur)
    sourceSets["main"].java.srcDir("../commun")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // son décodé par l'appli quand l'appareil ne sait pas (DTS, DTS-HD, TrueHD sur Fire TV Stick sans ampli…)
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
}
