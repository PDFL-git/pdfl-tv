plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
// notifications instantanées (Firebase) : seulement si la config Firebase est là
// (google-services.json écrit par la fabrication GitHub depuis le secret GOOGLE_SERVICES_JSON ; jamais dans le dépôt)
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

// Appli PDFL pour téléphone (Android) : même serveur, même code commun que la TV et le PC.
// numéro de version = numéro de la fabrication GitHub « Appli mobile » (étiquette mob-0.N)
val numero = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "fr.pdfl.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "fr.pdfl.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = numero
        versionName = "0.$numero"
    }
    // même clé de signature que l'appli TV (secrets GitHub)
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
    sourceSets["main"].java.srcDir("../commun")
    // le décodeur FFmpeg existe pour les téléphones 32 et 64 bits : on garde les deux
    packaging { jniLibs { useLegacyPackaging = false } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // son TrueHD / DTS (Blu-ray) décodé par le téléphone : décodeur FFmpeg de Jellyfin (même branche 1.5 de Media3)
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
}
