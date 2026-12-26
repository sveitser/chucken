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
    js { nodejs { testTask { useMocha { timeout = "60s" } } } }
    for (target in listOf(iosArm64(), iosSimulatorArm64())) target.binaries.framework {
        baseName = "Shared"
        isStatic = true
    }
    // What Android and the web share, and iOS has its own way of.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate { common { group("ui") { withJvm(); withJs() } } }
    sourceSets {
        named("uiMain") { dependencies { implementation(libs.coroutines) } }
        commonMain.dependencies {
            // The rows are Room entities on Android. iOS stores them in its own way.
            implementation(libs.room.common)
            implementation(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotest.property)
            implementation(libs.coroutines.test)
        }
        jvmTest.dependencies { implementation(kotlin("test-junit")) }
    }
}
