plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.wabot.ai"
    compileSdk = 34

    val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
    val releaseSigningConfig = if (releaseKeystorePath == null) {
        null
    } else {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystorePath)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
                ?: error("KEYSTORE_PASSWORD is required when KEYSTORE_PATH is set")
            keyAlias = System.getenv("KEY_ALIAS") ?: "wabot"
            keyPassword = System.getenv("KEY_PASSWORD")
                ?: error("KEY_PASSWORD is required when KEYSTORE_PATH is set")
        }
    }

    defaultConfig {
        applicationId = "com.wabot.ai"
        minSdk = 24
        targetSdk = 34
        versionCode = 4
        versionName = "1.3"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = releaseSigningConfig ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.mozilla:rhino:1.7.14.1")
}
