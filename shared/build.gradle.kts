import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    // For the Android app.
    jvm()
    // For the web app.
    // MergeTest can take longer than the usual two seconds.
    js {
        useEsModules()
        nodejs { testTask { useMocha { timeout = "60s" } } }
    }
    for (target in listOf(iosArm64(), iosSimulatorArm64())) target.binaries.framework {
        baseName = "Shared"
        isStatic = true
    }
    // What Android and the web share, and iOS has its own way of.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate { common { group("ui") { withJvm(); withJs() } } }
    sourceSets {
        commonMain.dependencies {
            // The rows are Room entities on Android. iOS stores them in its own way.
            implementation(libs.room.common)
            implementation(libs.serialization.json)
            implementation(libs.coroutines)
            implementation(libs.ktor.websockets)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.okhttp)
            implementation(libs.secp256k1)
        }
        jsMain.dependencies {
            implementation(libs.ktor.js)
            implementation(npm("@noble/ciphers", "2.5.0"))
            implementation(npm("fflate", "0.8.4"))
            implementation(npm("@noble/curves", "2.5.2"))
            implementation(npm("@noble/hashes", "2.5.1"))
        }
        iosMain.dependencies {
            implementation(libs.ktor.darwin)
            implementation(libs.cryptography)
            implementation(libs.secp256k1)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotest.property)
            implementation(libs.coroutines.test)
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.secp256k1.jvm)
        }
    }
}
