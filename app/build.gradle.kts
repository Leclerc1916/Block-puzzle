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
    implementation("org.mozilla.geckoview:geckoview:140.0.20250707120347")
}
