import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "io.sonora.feature.waveform"
        compileSdk { version = release(Versions.compileSdk) { minorApiLevel = Versions.compileSdkMinor } }
        minSdk = Versions.minSdk
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    withIosTargets()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api(project(":core-spi"))
            implementation(project(":settings"))
            implementation(project(":projectCommon"))
            implementation(project(":kmpHttp:core"))
            implementation(project(":kmpCommon"))
            implementation(project(":kmpFfmpeg"))
            implementation(Libs.Kotlinx.coroutinesCore)
            implementation(Libs.Okio.core)
        }
    }
}
