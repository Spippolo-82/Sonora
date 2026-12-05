package io.ymusic.android

import android.content.ContentResolver
import android.net.Uri
import io.ymusic.ui.tags.LocalMediaFiles
import okio.Path
import java.io.File
import java.io.FileNotFoundException

/** Library files by their `file://` or SAF `content://` uri. A content uri is overwritten in place ("wt"). */
class AndroidLocalMediaFiles(private val resolver: ContentResolver) : LocalMediaFiles {
    override fun copyOut(uri: String, target: Path) {
        val input = open(uri)?.let { resolver.openInputStream(it) } ?: File(filePath(uri)).inputStream()
        input.use { from -> target.toFile().outputStream().use { from.copyTo(it) } }
    }

    override fun replace(uri: String, source: Path) {
        val content = open(uri)
        if (content == null) {
            val file = File(filePath(uri))
            val temp = File(file.parentFile, ".${file.name}.sonora-tags")
            source.toFile().inputStream().use { from -> temp.outputStream().use { from.copyTo(it) } }
            check(temp.renameTo(file)) { "could not replace ${file.name}" }
            return
        }
        val output = resolver.openOutputStream(content, "wt") ?: throw FileNotFoundException("no output stream for $uri")
        output.use { to -> source.toFile().inputStream().use { it.copyTo(to) } }
    }

    private fun open(uri: String): Uri? = Uri.parse(uri).takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }

    private fun filePath(uri: String): String = checkNotNull(Uri.parse(uri).path) { "file uri without a path: $uri" }
}
