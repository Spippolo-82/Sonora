package io.ymusic.ui.files

/** A file or folder in a [RemoteFolder]; [path] is relative to its root, '/'-separated and decoded. */
data class RemoteEntry(val path: String, val name: String, val folder: Boolean, val size: Long, val modified: Long)

/** A tree of music files on another machine, read over the network: WebDAV, later Samba and cloud drives. */
interface RemoteFolder {
    /** The direct children of [path] ("" is the root). Throws when the folder cannot be listed, never returns empty for that. */
    suspend fun list(path: String): List<RemoteEntry>

    // ByteArray: tag parsing reads small ranges into memory.
    suspend fun read(path: String, offset: Long, length: Int): ByteArray

    /** The address players, covers and downloads open; credentials come from HostCredentials, not the address. */
    fun url(path: String): String

    /** The path [url] points to in this folder; null for any other address. */
    fun pathOf(url: String): String?

    /** Takes the folder's credentials out of HostCredentials. */
    fun close()
}
