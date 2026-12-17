plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.uth.smsguard"
    compileSdk = 35

    val apiOrigin = providers.gradleProperty("UTH_API_ORIGIN").orElse("").get()
    require(apiOrigin.isEmpty() || Regex("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?").matches(apiOrigin))
    val botPage = providers.gradleProperty("UTH_ZALO_PAGE").orElse("").get()
    require(botPage.isEmpty() || Regex("https://zalo[.]me/[a-zA-Z0-9_-]+").matches(botPage))
    defaultConfig {
        buildConfigField("String", "API_ORIGIN", "\"$apiOrigin\"")
        buildConfigField("String", "ZALO_PAGE", "\"$botPage\"")
        // Separate install id so this debug APK can coexist with older builds
        // signed by a different key on the test device.
        applicationId = "com.uth.smsguard.uth2026"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "3.0.11"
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

    buildFeatures { compose = true; buildConfig = true }

    sourceSets.getByName("main").java.srcDir("../kim-preview/src/main/kotlin")

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("com.google.zxing:core:3.5.3")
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
    implementation("androidx.work:work-runtime-ktx:2.12.0")
}
