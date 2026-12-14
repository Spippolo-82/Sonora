package io.ymusic.desktop

import io.sonora.feature.tags.LocalMediaFiles
import kmpcommon.uri.Uri
import kmpcommon.uri.filePath
import okio.Path
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Library files by their `file:` uri; a rewrite lands beside the file, then replaces it in one move. */
internal object DesktopLocalMediaFiles : LocalMediaFiles {
    override fun copyOut(uri: String, target: Path) {
        Files.copy(file(uri).toPath(), target.toNioPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun replace(uri: String, source: Path) {
        val file = file(uri)
        val temp = File(file.parentFile, ".${file.name}.sonora-tags")
        Files.copy(source.toNioPath(), temp.toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun file(uri: String) = File(Uri.parse(uri).filePath())
}
