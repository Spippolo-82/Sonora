package io.sonora.core.spi.playlists

import okio.Source

/** A song as another service names it: what a playlist file says about it, before any source is asked for it. */
data class WantedSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
)

/** A playlist read from a file; [name] is null when the file does not name it, [liked] marks the service's saved songs. */
class ImportedPlaylist(val name: String?, val songs: List<WantedSong>, val liked: Boolean = false)

/** The picked file holds no playlist of a known format. */
class UnknownPlaylistFileException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reads playlists out of the files other services export: Spotify's data download (the ZIP or its JSON files),
 * Apple Music's exported playlists (XML or text), CSV and M3U.
 */
fun interface PlaylistFiles {
    /** Reads and closes [source]; playlists without songs are left out. Throws [UnknownPlaylistFileException]. */
    suspend fun read(source: Source): List<ImportedPlaylist>
}
