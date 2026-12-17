plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}

android {
    namespace = "io.github.homesmartmesh.homeconsole"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        applicationId = "io.github.homesmartmesh.homeconsole"
        minSdk = 33
        targetSdk = 37
        versionCode = 35
        versionName = "0.8.22"
        val origin = providers.gradleProperty("homeConsoleOrigin").getOrElse("https://10.0.0.91:8443")
        require(origin.matches(Regex("https?://[A-Za-z0-9.:-]+/?"))) { "Invalid Home Console origin" }
        buildConfigField("String", "HOME_API_ORIGIN", '"' + origin + '"')
    }
    buildTypes {
        debug {
            applicationIdSuffix = providers.gradleProperty("homeConsoleDebugIdSuffix").getOrElse(".debug")
        }
        release {
            if (providers.gradleProperty("homeConsoleSignLocalRelease").orNull == "true") {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }
    providers.gradleProperty("homeConsoleDebugResDir").orNull?.let {
        sourceSets.getByName("debug").res.setSrcDirs(listOf(it))
    }
    providers.gradleProperty("homeConsoleReleaseResDir").orNull?.let {
        sourceSets.getByName("release").res.setSrcDirs(listOf(it))
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
}
