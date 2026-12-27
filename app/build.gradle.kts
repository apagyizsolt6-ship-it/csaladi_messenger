plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Amíg nincs Firebase-fájl, az app akkor is lefordul, csak a beállítási képernyőt mutatja
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// A verziót a gradle.properties appVersion sora adja meg
val appVersion = providers.gradleProperty("appVersion").get().trim()
val (versionMajor, versionMinor, versionPatch) = appVersion.split(".").map { it.toInt() }

android {
    namespace = "hu.csalad.messenger"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.csalad.messenger"
        minSdk = 26
        targetSdk = 35
        versionCode = versionMajor * 10_000 + versionMinor * 100 + versionPatch
        versionName = appVersion
        // A telefonokon futó két processzortípus elég; így kisebb az APK
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
        // A beépített frissítő innen tudja, melyik repó kiadásait nézze
        buildConfigField(
            "String", "GITHUB_REPO", "\"${System.getenv("GITHUB_REPOSITORY").orEmpty()}\""
        )
    }

    // A kulcsot a CI adja át a GitHub Secretsből; a repóban nincs kulcs.
    val signingKeystore = System.getenv("SIGNING_KEYSTORE_FILE")
    if (signingKeystore != null) {
        signingConfigs.create("release") {
            storeFile = file(signingKeystore)
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "csaladi"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    // A Play-szolgáltatások régi fragment verziót hoznának magukkal
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val lifecycleVersion = "2.8.7"
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")

    // Csak az ingyenes Spark csomagban is elérhető Firebase-részek
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Papírszkennelés (a Google Play-szolgáltatások része)
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")

    // Hang- és videóhívás
    implementation("io.getstream:stream-webrtc-android:1.3.9")

    // Saját matrica: a háttér levágása a telefonon
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    // Videó tömörítése küldés előtt
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")

    // QR-kódos meghívás: rajzolás és beolvasás (kameraengedély nélkül)
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    testImplementation("junit:junit:4.13.2")
}
