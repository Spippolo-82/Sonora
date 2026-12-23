package io.ymusic.desktop.update

import io.ymusic.remoteconfig.AppUpdate
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.update_blocked_folder_read_only
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The AppImage [launcher] runs from. A program started by another AppImage inherits that one's variables. */
internal fun runningAppImage(launcher: File?, environment: Map<String, String> = System.getenv()): File? {
    val mount = environment["APPDIR"]?.let(::File) ?: return null
    if (launcher == null || !launcher.startsWith(mount)) return null
    return environment["APPIMAGE"]?.let(::File)?.takeIf { it.isFile }
}

/**
 * Puts the new AppImage in the place of the running one, under the same file name so menu entries and
 * shortcuts keep working, and starts it. The running copy keeps the replaced file until it exits.
 */
internal class LinuxAppImageInstaller(private val appImage: File) : Installer {
    override val extension = "AppImage"
    override val variant = "-appimage"

    override val blockedReason: StringResource?
        get() = if (appImage.parentFile?.canWrite() == true) null else Res.string.update_blocked_folder_read_only

    override suspend fun install(file: File, update: AppUpdate, beforeRelaunch: () -> Unit): Boolean = withContext(Dispatchers.IO) {
        // Beside the running one: only a rename within one file system is atomic.
        val staged = File(appImage.parentFile, ".${appImage.name}.new-${update.versionCode}").toPath()
        try {
            Files.copy(file.toPath(), staged, StandardCopyOption.REPLACE_EXISTING)
            check(staged.toFile().setExecutable(true, false)) { "could not make the new AppImage executable" }
            Files.move(staged, appImage.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (error: Throwable) {
            Files.deleteIfExists(staged)
            throw error
        }
        beforeRelaunch()
        startDetached(appImage.path, withoutEnvironment = setOf("APPDIR", "APPIMAGE", "ARGV0", "OWD"))
        true
    }
}
