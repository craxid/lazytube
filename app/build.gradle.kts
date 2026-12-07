import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ytwebPass: String = File("/home/hatch/workspace/signing/ytweb-pass.txt").readText().trim()

android {
    namespace = "id.my.hxa.ytweb"
    compileSdk = 35
    buildToolsVersion = "35.0.1"

    defaultConfig {
        applicationId = "id.my.hxa.magerin"
        minSdk = 21
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("ytweb") {
            storeFile = File("/home/hatch/workspace/signing/ytweb.keystore")
            storePassword = ytwebPass
            keyAlias = "ytweb"
            keyPassword = ytwebPass
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("ytweb")
            isMinifyEnabled = false
        }
        debug {
            signingConfig = signingConfigs.getByName("ytweb")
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
}
