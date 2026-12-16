plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

android {
    namespace = "io.github.homesmartmesh.homeconsole.wear"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        applicationId = "io.github.homesmartmesh.homeconsole"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        debug {
            applicationIdSuffix = providers.gradleProperty("homeConsoleDebugIdSuffix").getOrElse(".debug")
        }
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation("androidx.wear.compose:compose-material3:1.5.6")
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
}
