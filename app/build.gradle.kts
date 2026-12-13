plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val zaloDashboardOrigin = providers.gradleProperty("uthZaloDashboardOrigin").orElse("").get()
require(zaloDashboardOrigin.isEmpty() ||
    Regex("""https://[A-Za-z0-9.-]+(?::[0-9]{1,5})?""").matches(zaloDashboardOrigin)) {
    "uthZaloDashboardOrigin must be an HTTPS origin without a path."
}

android {
    namespace = "com.uth.smsguard"
    compileSdk = 35

    defaultConfig {
        // Separate install id so this debug APK can coexist with older builds
        // signed by a different key on the test device.
        applicationId = "com.uth.smsguard.uth2026"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
        buildConfigField("String", "ZALO_DASHBOARD_ORIGIN", "\"$zaloDashboardOrigin\"")
        testInstrumentationRunner = "com.uth.smsguard.analysis.ModelParityInstrumentation"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        create("syncTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".synctest"
            versionNameSuffix = "-test"
            matchingFallbacks += "debug"
        }

        create("demo") {
            initWith(getByName("release"))
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo-sync"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.getByName("main").java.srcDir("../kim-preview/src/main/kotlin")

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("com.google.zxing:core:3.5.4")
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
