@file:Suppress("UnstableApiUsage")

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform")
    // AGP KMP plugin (same as :media-store / :kmpFfmpeg) — supplies the `android {}` KMP target.
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    // LocalPlayerContext is expect/actual: each UI platform may carry its shared video container.
    targets.all {
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
            }
        }
    }
    sourceSets.all { languageSettings.optIn("kotlin.ExperimentalMultiplatform") }

    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    android {
        namespace = "io.ymusic.player"
        compileSdk { version = release(Versions.compileSdk) { minorApiLevel = Versions.compileSdkMinor } }
        minSdk = Versions.minSdk
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Media3's FFmpeg audio extension (androidx/media libraries/decoder_ffmpeg, Apache-2.0) at Versions.media3,
        // vendored in src/androidMain/java + cpp: Google publishes no artifact for it.
        withJava()
    }

    // Apple (iOS device + simulator, macOS) share ONE AVPlayer backend (appleMain). Both macOS and
    // iOS export a `Player.framework` so the native SwiftUI player-lab apps (spikes/macos-player-lab,
    // spikes/ios-player-lab) can drive the AVFoundation local engine.
    withIosTargets {
        binaries.framework {
            baseName = "Player"
            isStatic = false
            // sqliter's Apple cinterop klib carries no -lsqlite3; SQLDelight's linkSqlite adds it only to
            // binaries of modules applying its plugin, so a framework of a consumer states it.
            linkerOpts("-lsqlite3")
        }
    }
    withMacosTargets {
        binaries.framework {
            baseName = "Player"
            isStatic = false
            // sqliter's Apple cinterop klib carries no -lsqlite3; SQLDelight's linkSqlite adds it only to
            // binaries of modules applying its plugin, so a framework of a consumer states it.
            linkerOpts("-lsqlite3")
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        /**
         * commonMain — the LocalPlayer interface + model + the expect factory. One responsibility:
         * play a SINGLE local file (load / play / pause / seek / stop). No queue, no gapless.
         * ├── appleMain   → AVPlayer          (iOS + macOS)   [reference]
         * ├── androidMain → Media3 ExoPlayer                  [reference]
         * └── jvmMain     → in-process libav + Java Sound      [same packed libav as MSE]
         */
        val commonMain by getting {
            dependencies {
                api(project(":kmpCommon"))
                api(Libs.Kotlinx.coroutinesCore)
                // JsonElement runtime only (no @Serializable/codegen) — MsePlayer catalog/status JSON.
                api(project(":projectCommon")) // PlayerError implements projectcommon.error.CodedError
                // `api` so KmpHttpClient (a public param of MsePlayer.create) exports through the
                // Apple Player.framework.
                api(project(":kmpHttp:core"))
                // LocalMediaProxy is a public param of MsePlayer.create, so consumers (the app
                // shells) must see the type to build one.
                api(project(":yt-media"))
                api(project(":dynamic-engine"))
                api(project(":mse"))
                // MsePlayer.create owns a QuickJS dispatcher; not re-exported (shells never touch it).
                implementation(project(":quickjs"))
            }
        }

        androidMain.dependencies {
            implementation(Libs.Media3.exoplayer)
            implementation(Libs.Media3.decoder)
            implementation(Libs.AndroidX.annotation)
            compileOnly(Libs.checkerQual)
            // api: Media3PlayerAdapter IS a media3 Player — consumers (the app's MediaSession) need the type.
            api(Libs.Media3.common)
            implementation(Libs.Media3.ui)
            implementation(Libs.Kotlinx.coroutinesAndroid)
        }

        jvmMain.dependencies {
            implementation(project(":kmpFfmpeg"))
            // Provides Dispatchers.Main on JVM desktop (Swing EDT) — MSE blit marshals to the UI
            // thread. Android/iOS supply Main natively.
            implementation(Libs.Kotlinx.coroutinesSwing)
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(Libs.Kotlinx.coroutinesTest)
            }
        }
    }
}

// ffmpegJNI (Media3's FFmpeg audio renderer) linked against the same ffmpeg-build shared libav* that :mse
// stages into the apk; only libffmpegJNI.so is staged here, the libav* come from :mse.
val ffmpegBuildDir = rootProject.projectDir.parentFile.resolve("ffmpeg-build").takeIf { it.isDirectory }
val ffmpegJniSrc = projectDir.resolve("src/androidMain/cpp")
val ndkDir: File? = System.getenv("ANDROID_NDK_ROOT")?.let(::File)?.takeIf { it.isDirectory } ?: run {
    val sdk = System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
        ?: File(System.getProperty("user.home"), "Library/Android/sdk").takeIf { it.exists() }?.path
    sdk?.let { File(it, "ndk").listFiles()?.filter { d -> d.isDirectory }?.maxByOrNull { d -> d.name } }
}
val stageFfmpegJni by tasks.registering {
    val jniLibsDir = projectDir.resolve("src/androidMain/jniLibs")
    inputs.dir(ffmpegJniSrc)
    outputs.dir(jniLibsDir)
    onlyIf {
        ffmpegBuildDir != null && FfmpegBuild.ANDROID_ABIS.any { File(ffmpegBuildDir, "out/android-$it/lib/libavcodec.so").isFile }
    }
    doLast {
        val ndk = ndkDir ?: error("Android NDK not found (set ANDROID_NDK_ROOT or ANDROID_HOME with an installed NDK)")
        val toolchain = File(ndk, "build/cmake/android.toolchain.cmake")
        val root = ffmpegBuildDir ?: error("ffmpeg-build not found next to the checkout")
        fun sh(vararg args: String) {
            val p = ProcessBuilder(*args).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            if (p.waitFor() != 0) throw GradleException("command failed: ${args.joinToString(" ")}\n$out")
        }
        FfmpegBuild.ANDROID_ABIS.forEach { abi ->
            val prefix = File(root, "out/android-$abi")
            if (!File(prefix, "lib/libavcodec.so").isFile) return@forEach
            val buildDir = layout.buildDirectory.dir("ffmpeg-jni/$abi").get().asFile
            buildDir.mkdirs()
            sh(
                "cmake", "-S", ffmpegJniSrc.absolutePath, "-B", buildDir.absolutePath,
                "-DCMAKE_TOOLCHAIN_FILE=${toolchain.absolutePath}",
                "-DANDROID_ABI=$abi", "-DANDROID_PLATFORM=android-${Versions.minSdk}",
                "-DCMAKE_BUILD_TYPE=Release",
                "-DFFMPEG_ROOT=${prefix.absolutePath}",
            )
            sh("cmake", "--build", buildDir.absolutePath, "-j", "4")
            val destDir = File(jniLibsDir, abi)
            destDir.mkdirs()
            File(buildDir, "libffmpegJNI.so").copyTo(File(destDir, "libffmpegJNI.so"), overwrite = true)
        }
    }
}
tasks.matching { it.name.matches(Regex("merge.*JniLibFolders")) }.configureEach { dependsOn(stageFfmpegJni) }
