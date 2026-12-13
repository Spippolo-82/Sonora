package io.ymusic.ui.files

import okio.FileSystem
import okio.Path

/** A file or folder in a [RemoteFolder]; [path] is relative to its root, '/'-separated and decoded. */
data class RemoteEntry(val path: String, val name: String, val folder: Boolean, val size: Long, val modified: Long)

/** A file's version as its folder reports it; [writable] (for a folder: may get new files) is null where the folder does not say. */
data class RemoteStat(val size: Long, val modified: Long, val etag: String?, val writable: Boolean?) {
    fun sameVersion(other: RemoteStat): Boolean =
        if (etag != null && other.etag != null) etag == other.etag else size == other.size && modified == other.modified
}

/** The folder refused to change a file: the account may read it, not write it. */
class RemoteDeniedException(message: String) : Exception(message)

/** The file changed on the folder after it was opened, so saving would overwrite someone else's change. */
class RemoteChangedException(message: String) : Exception(message)

/** A tree of music files on another machine, read over the network: WebDAV, later Samba and cloud drives. */
interface RemoteFolder {
    /** The direct children of [path] ("" is the root). Throws when the folder cannot be listed, never returns empty for that. */
    suspend fun list(path: String): List<RemoteEntry>

    // ByteArray: tag parsing reads small ranges into memory.
    suspend fun read(path: String, offset: Long, length: Int): ByteArray

    /** The address players, covers and downloads open; credentials come from HostCredentials, not the address. */
    fun url(path: String): String

    suspend fun stat(path: String): RemoteStat

    suspend fun download(path: String, target: Path, fileSystem: FileSystem)

    /** Writes [source] as the file at [path], creating or replacing it. */
    suspend fun upload(path: String, source: Path, fileSystem: FileSystem)

    /** Renames [from] to [to], replacing [to]. */
    suspend fun move(from: String, to: String)

    suspend fun delete(path: String)

    /** The path [url] points to in this folder; null for any other address. */
    fun pathOf(url: String): String?

    /** Takes the folder's credentials out of HostCredentials. */
    fun close()
}
