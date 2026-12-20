plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tecladoia.ime"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tecladoia.ime"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0-beta"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets {
        getByName("main") {
            // Los diccionarios viven en la raíz del repo (compartidos con iOS).
            assets.srcDirs("src/main/assets", "../../dicts")
        }
    }
}
