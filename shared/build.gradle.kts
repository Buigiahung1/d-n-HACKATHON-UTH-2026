plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization") apply false
}

val iosBuild = providers.gradleProperty("iosBuild").orNull == "true"
if (iosBuild) pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

kotlin {
    jvmToolchain(17)
    jvm()
    if (iosBuild) {
        listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
            target.binaries.framework {
                baseName = "Shared"
                isStatic = true
            }
        }
        sourceSets {
            iosMain.dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            }
        }
    }
}
