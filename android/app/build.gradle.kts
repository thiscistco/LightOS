import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Keystore tetap (dibuat sekali oleh workflow) agar update APK bisa menimpa versi lama
// tanpa uninstall. Bila belum ada, jatuh ke debug keystore.
val keystorePropsFile = rootProject.file("keystore.properties")
val hasFixedKeystore = keystorePropsFile.exists()
val keystoreProps = Properties().apply {
    if (hasFixedKeystore) keystorePropsFile.inputStream().use { load(it) }
}

// versionCode naik otomatis dari nomor build CI agar update selalu diterima sistem
val buildNumber = (project.findProperty("appVersionCode") as String?)?.toIntOrNull()

android {
    namespace = "id.lightos.launcher"
    compileSdk = 35
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "id.lightos.launcher"
        minSdk = 28
        targetSdk = 35
        versionCode = buildNumber ?: 20
        versionName = "0.3.0"
        // Mesin AI (llama.cpp) hanya dibangun untuk arm64 agar APK tetap ringan.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (hasFixedKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasFixedKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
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
    }

    // Pustaka native (liblightosai.so) ikut dipaketkan tanpa kompresi tambahan.
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
}
