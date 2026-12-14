import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

compose.resources {
    packageOfResClass = "io.sonora.feature.tags.resources"
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "io.sonora.feature.tags"
        compileSdk { version = release(Versions.compileSdk) { minorApiLevel = Versions.compileSdkMinor } }
        minSdk = Versions.minSdk
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
    }

    withComposeIosTargets()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain.dependencies {
            api(project(":core-design"))
            implementation(project(":settings"))
            implementation(project(":projectCommon"))
            implementation(project(":kmpHttp:core"))
            implementation(project(":kmpCommon"))
            implementation(project(":kmpFfmpeg"))
            implementation(project(":media-store"))
            implementation(project(":media-scanner"))
            implementation(project(":download"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(Libs.Material3.material3)
            implementation(Libs.Kotlinx.coroutinesCore)
            implementation(Libs.Kotlinx.serializationJson)
        }
    }
}
