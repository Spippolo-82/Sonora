package io.ymusic.ui.files

import io.sonora.core.spi.CoverChange
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagSnapshot
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackTags
import io.sonora.core.spi.server.ServerAuthException
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.tag_remote_changed
import io.ymusic.ui.resources.tag_remote_denied
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.use
import org.jetbrains.compose.resources.getString
import projectcommon.error.runSuspendCatching
import projectcommon.net.ByteRangeFragment

/**
 * A song in a network folder, edited on a local copy and put back under a temporary name renamed over the original,
 * so a failed upload never leaves a half-written file; a file changed on the folder since it was opened is not overwritten.
 */
internal class FolderTagTarget(
    private val accountId: String,
    private val folder: RemoteFolder,
    private val path: String,
    private val editor: TagEditorFeature,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : TagTarget {
    private var opened: RemoteStat? = null
    private var copy: Path? = null

    override val key: String = "folder:$accountId:$path"

    override val fallbackTitle: String = path.substringAfterLast('/').substringBeforeLast('.')

    override val logProps: Map<String, String> = mapOf("account" to accountId)

    override suspend fun failureMessage(error: Throwable): String? = when (error) {
        is RemoteChangedException -> getString(Res.string.tag_remote_changed)
        is RemoteDeniedException -> getString(Res.string.tag_remote_denied)
        is ServerAuthException -> getString(Res.string.nd_bad_credentials)
        else -> null
    }

    override suspend fun read(): TagSnapshot {
        val stat = folder.stat(path)
        val parent = folder.stat(path.substringBeforeLast('/', ""))
        val target = editor.workFile("remote")
        copy = target
        folder.download(path, target, fileSystem)
        opened = stat
        return editor.readCopy(target).copy(writable = stat.writable != false && parent.writable != false)
    }

    override suspend fun artUrl(): String? {
        val picture = FolderLibraries.tracks(accountId).firstOrNull { it.path == path }?.tags?.picture ?: return null
        return ByteRangeFragment.url(folder.url(path), picture.offset, picture.length)
    }

    override suspend fun write(tags: TrackTags, cover: CoverChange) {
        val input = checkNotNull(copy) { "write before read" }
        val base = checkNotNull(opened) { "write before read" }
        if (!folder.stat(path).sameVersion(base)) throw RemoteChangedException("folder file changed since it was opened")
        val output = editor.workFile("remote-out")
        try {
            editor.rewrite(input, output, tags, cover)
            val temp = path.substringBeforeLast('/', "").let { dir ->
                val name = ".${path.substringAfterLast('/')}.sonora-tmp"
                if (dir.isEmpty()) name else "$dir/$name"
            }
            folder.upload(temp, output, fileSystem)
            try {
                if (!folder.stat(path).sameVersion(base)) throw RemoteChangedException("folder file changed during the save")
                folder.move(temp, path)
            } catch (e: Throwable) {
                // Cleanup of our own temporary file; its failure rides on the save's error.
                withContext(NonCancellable) { runSuspendCatching { folder.delete(temp) }.onFailure(e::addSuppressed) }
                throw e
            }
            val saved = folder.stat(path)
            val read = TagReader.read(path.substringAfterLast('/'), saved.size, localRead(output))
            FolderLibraries.replaceTrack(accountId, path) { it.copy(size = saved.size, modified = saved.modified, tags = read) }
        } finally {
            editor.deleteWorkFile(output)
        }
        if (cover is CoverChange.Replace) editor.deleteWorkFile(cover.path)
    }

    private fun localRead(file: Path) = RangeRead { offset, length ->
        withContext(Dispatchers.IO) {
            fileSystem.openReadOnly(file).use { handle ->
                val bytes = ByteArray(length)
                var done = 0
                while (done < length) {
                    val n = handle.read(offset + done, bytes, done, length - done)
                    if (n <= 0) break
                    done += n
                }
                if (done == length) bytes else bytes.copyOf(done)
            }
        }
    }

    override suspend fun close() {
        copy?.let { editor.deleteWorkFile(it) }
        copy = null
    }
}
