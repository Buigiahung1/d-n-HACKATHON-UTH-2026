plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.uth.smsguard"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.uth.smsguard.zaloprotect.field"
        testInstrumentationRunner = "qa.uth.DeviceCheck"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.4.0"
    }
    buildTypes {
        getByName("debug") { applicationIdSuffix = ".debug" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
// Test-only input: never add this directory to Android asset source sets.
val testAssets = providers.gradleProperty("uth.testAssets")
tasks.withType<Test>().configureEach {
    if (testAssets.isPresent) {
        val assetsDirectory = rootProject.file(testAssets.get())
        inputs.dir(assetsDirectory)
        systemProperty("uth.assets", assetsDirectory.absolutePath)
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}
