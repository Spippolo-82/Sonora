import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

compose.resources {
    packageOfResClass = "io.sonora.feature.connect.resources"
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "io.sonora.feature.connect"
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
            implementation(project(":kmpCommon"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(Libs.Material3.material3)
            implementation(Libs.Kotlinx.coroutinesCore)
            implementation(Libs.Kotlinx.serializationJson)
        }

        // The transport: java.net sockets, JCA crypto and OkHttp for the relay, shared by desktop and Android.
        jvmMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies { implementation(project(":kmpHttp:core")) }
        }

        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies { implementation(project(":kmpHttp:core")) }
        }
    }
}
