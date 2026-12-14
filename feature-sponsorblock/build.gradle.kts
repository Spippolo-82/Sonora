import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

compose.resources {
    packageOfResClass = "io.sonora.feature.sponsorblock.resources"
}

/**
 * The upstream SponsorBlock sources stay where upstream keeps them, so its changes merge in place; this
 * module compiles them. Their coordinator reads the app graph, so it is left out for [SkipSegmentsCoordinator].
 */
val upstreamSponsorBlock = "io/ymusic/ui/sponsorblock"

fun upstream(sourceSet: String) = rootProject.file("commonUi/src/$sourceSet/kotlin/$upstreamSponsorBlock")

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "io.sonora.feature.sponsorblock"
        compileSdk { version = release(Versions.compileSdk) { minorApiLevel = Versions.compileSdkMinor } }
        minSdk = Versions.minSdk
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
    }

    withComposeIosTargets()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            kotlin.srcDir(upstream("commonMain"))
            kotlin.exclude("**/SponsorBlockCoordinator.kt")
            dependencies {
                api(project(":core-design"))
                implementation(project(":settings"))
                implementation(project(":remote-config"))
                implementation(project(":kmpCommon"))
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation(Libs.Material3.material3)
                implementation(Libs.Kotlinx.coroutinesCore)
                api(Libs.SqlDelight.runtime)
            }
        }

        jvmMain {
            kotlin.srcDir(upstream("jvmMain"))
            dependencies { implementation(Libs.SqlDelight.sqliteDriver) }
        }

        androidMain {
            kotlin.srcDir(upstream("androidMain"))
            dependencies { implementation(Libs.SqlDelight.androidDriver) }
        }

        sourceSets.matching { it.name == "iosMain" }.configureEach {
            kotlin.srcDir(upstream("iosMain"))
            dependencies { api(Libs.SqlDelight.nativeDriver) }
        }
    }
}
