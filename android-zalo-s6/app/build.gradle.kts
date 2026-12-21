plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.uth.smsguard"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.uth.smsguard.zalorealtime.step6"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0-zalo"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
}

// Use the dependency versions already resolved by the original Android project.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "androidx.lifecycle" && requested.name.startsWith("lifecycle-")) {
            useVersion("2.8.6")
        } else if (requested.group == "androidx.arch.core" && requested.name == "core-common") {
            useVersion("2.2.0")
        }
    }
}
