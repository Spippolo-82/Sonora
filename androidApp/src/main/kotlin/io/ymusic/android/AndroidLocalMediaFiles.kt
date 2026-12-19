package io.ymusic.android

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import io.sonora.feature.tags.LocalMediaFiles
import okio.Path
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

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
            source.toFile().inputStream().use { from ->
                temp.outputStream().use { to ->
                    from.copyTo(to)
                    to.fd.sync()
                }
            }
            if (!temp.renameTo(file)) {
                temp.delete()
                throw IOException("could not replace ${file.name}")
            }
            return
        }
        val output = resolver.openOutputStream(content, "wt") ?: throw FileNotFoundException("no output stream for $uri")
        output.use { to -> source.toFile().inputStream().use { it.copyTo(to) } }
    }

    override fun readSibling(uri: String, extension: String): String? {
        val content = open(uri) ?: return super.readSibling(uri, extension)
        if ("document" !in content.pathSegments) return null
        val id = DocumentsContract.getDocumentId(content)
        if ('/' !in id && ':' !in id) return null
        val siblingId = id.substringBeforeLast('.') + "." + extension
        val sibling = if (isTreeDocument(content)) {
            DocumentsContract.buildDocumentUriUsingTree(content, siblingId)
        } else {
            DocumentsContract.buildDocumentUri(content.authority, siblingId)
        }
        return try {
            resolver.openInputStream(sibling)?.use { it.readBytes().decodeToString() }
        } catch (e: FileNotFoundException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    private fun isTreeDocument(uri: Uri): Boolean = uri.pathSegments.firstOrNull() == "tree" && uri.pathSegments.getOrNull(2) == "document"

    private fun open(uri: String): Uri? = Uri.parse(uri).takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }

    private fun filePath(uri: String): String = checkNotNull(Uri.parse(uri).path) { "file uri without a path: $uri" }
}
