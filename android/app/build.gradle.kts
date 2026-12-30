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
        versionCode = 53
        versionName = "0.21.0"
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
            // Notifications need the owner's file from the Firebase console, which stays out of Git. Without it they are off.
            // Google's own plugin would stop the build when the file is missing.
            file("google-services.json").takeIf { it.exists() }?.let { file ->
                @Suppress("UNCHECKED_CAST")
                fun Any?.part(key: String) = (this as Map<String, Any?>)[key]
                val services = groovy.json.JsonSlurper().parse(file)
                val client = (services.part("client") as List<*>).first {
                    it.part("client_info").part("android_client_info").part("package_name") == "io.github.homesmartmesh.homeconsole"
                }
                resValue("string", "google_app_id", client.part("client_info").part("mobilesdk_app_id") as String)
                resValue("string", "google_api_key", (client.part("api_key") as List<*>).first().part("current_key") as String)
                resValue("string", "gcm_defaultSenderId", services.part("project_info").part("project_number") as String)
                resValue("string", "project_id", services.part("project_info").part("project_id") as String)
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
        resValues = true
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517") // Android's own is empty in unit tests.
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.8.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
}
