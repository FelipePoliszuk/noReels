plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.felipepoliszuk.sinreels"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.felipepoliszuk.sinreels"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Por ahora se firma con la clave de depuración de esta computadora.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}
