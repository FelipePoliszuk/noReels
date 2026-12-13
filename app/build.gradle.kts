plugins {
    id("com.android.application")
}

// La versión sale de la cantidad de commits: así cada APK nuevo, armado acá o en GitHub,
// tiene un número más alto y se instala encima del anterior.
val commits = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)

android {
    namespace = "io.github.felipepoliszuk.sinreels"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.felipepoliszuk.sinreels"
        minSdk = 30
        targetSdk = 36
        versionCode = commits
        versionName = "0.$commits"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Se firma con la clave de depuración de esta computadora. En GitHub se usa la misma,
            // guardada como secreto, para que el APK de los releases se instale encima del de acá.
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

dependencies {
    testImplementation("junit:junit:4.13.2")
}
