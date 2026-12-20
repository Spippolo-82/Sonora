import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    android {
        namespace = "io.sonora.player"
        compileSdk { version = release(Versions.compileSdk) { minorApiLevel = Versions.compileSdkMinor } }
        minSdk = Versions.minSdk
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        androidMain.dependencies {
            api(project(":player"))
            api(project(":core-spi"))
            implementation(project(":mse"))
            implementation(project(":projectCommon"))
            implementation(Libs.Media3.exoplayer)
            implementation(Libs.Media3.decoder)
            implementation(Libs.Media3.common)
            implementation(Libs.Media3.ui)
            implementation(Libs.AndroidX.annotation)
            implementation(Libs.Kotlinx.coroutinesAndroid)
        }
    }
}
