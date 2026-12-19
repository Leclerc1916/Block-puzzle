plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.tuneshelf.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.tuneshelf.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "2.0.0"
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
    // Secure external OAuth browser tabs for Spotify / Google sign-in.
    implementation("androidx.browser:browser:1.10.0")
}
