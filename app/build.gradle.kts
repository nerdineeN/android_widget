plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nerdineen.moonlitdragon"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nerdineen.moonlitdragon"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.12"
    }

    signingConfigs {
        // A fixed, non-secret debug key kept in the repo, so every new build
        // installs over the last one instead of failing with "App not installed".
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    androidResources {
        noCompress += "png"
    }
}
