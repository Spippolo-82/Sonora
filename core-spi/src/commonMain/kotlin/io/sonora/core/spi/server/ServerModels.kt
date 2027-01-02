package io.sonora.core.spi.server

enum class ServerKind(val key: String, val label: String) {
    Navidrome("navidrome", "Navidrome"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin / Emby"),
    Plex("plex", "Plex"),
    WebDav("webdav", "WebDAV"),
    ;

    companion object {
        fun of(key: String): ServerKind? = entries.firstOrNull { it.key == key }
    }
}

/** A music server the user signed in to. [password] is kept so an expired session signs in again; [id] tells
 *  servers apart once added (empty until then); [name] is the user's own, empty to show the address instead. */
data class ServerAccount(
    val kind: ServerKind,
    val baseUrl: String,
    val username: String,
    val password: String,
    val id: String = "",
    val name: String = "",
    /** The address to use at home, on one of [homeWifi] (or, without a Wi-Fi name, when it answers). */
    val localUrl: String = "",
    val homeWifi: List<String> = emptyList(),
    val autoLocal: Boolean = false,
    /** The saved [baseUrl] while [baseUrl] is the home one; never stored. */
    val mainUrl: String = "",
    /** The address put in links shared with others, for a server known by a home address; empty when none. */
    val shareUrl: String = "",
    /** When the user agreed to plain http outside their own network, in epoch ms; 0 while they have not. */
    val cleartextSince: Long = 0L,
    /** The user agreed to send the password itself to a server that takes no one-time token (LDAP accounts). */
    val plainPassword: Boolean = false,
) {
    /** Where links shared with others point: [shareUrl], else the saved address even while at home. */
    val linkBase: String get() = shareUrl.ifBlank { mainUrl.ifBlank { baseUrl } }.trimEnd('/')

    /** Every address the server answers on, so a stream saved under either is still the server's. */
    val addresses: List<String> get() = listOf(baseUrl, localUrl, mainUrl).filter { it.isNotBlank() }.map { it.trimEnd('/') }.distinct()
}

enum class RatedKind { Song, Album, Artist }

/** [coverId] is what [MusicServer.coverUrl] takes; null when the server has no art for it. [rating] is 1 to 5 stars, null for none. */
data class ServerArtist(val id: String, val name: String, val albumCount: Int?, val coverId: String? = null, val rating: Int? = null, val starred: Boolean = false)

data class ServerAlbum(
    val id: String,
    val name: String,
    val artist: String?,
    val artistId: String?,
    val year: Int?,
    val songCount: Int,
    val coverId: String?,
    val starred: Boolean = false,
    /** The user's 1-5 stars; null when unrated or the server keeps no ratings. */
    val rating: Int? = null,
    /** How often the user played it and when last, in epoch ms; null where the server does not say. */
    val playCount: Int? = null,
    val playedAt: Long? = null,
    /** The album's running time; null where the server does not say. */
    val durationMs: Long? = null,
    /** When the server added the album, in epoch ms; null where it does not say. */
    val addedAt: Long? = null,
)

data class ServerSong(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: String?,
    val durationMs: Long?,
    val track: Int?,
    val disc: Int?,
    val coverId: String?,
    /** The track's ReplayGain in dB, when the server has measured it. */
    val gainDb: Double? = null,
    val artistId: String? = null,
    /** The album's ReplayGain in dB and the track's and album's peaks (1.0 = full scale), when the server has them. */
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
    val genre: String? = null,
    val starred: Boolean = false,
    /** The user's 1-5 stars; null when unrated or the server keeps no ratings. */
    val rating: Int? = null,
    val year: Int? = null,
    /** When the server added the song, in epoch ms. */
    val addedAt: Long? = null,
    /** How often the user played it and when last, in epoch ms; null where the server does not say. */
    val playCount: Int? = null,
    val playedAt: Long? = null,
    /** The stored file's bitrate in kbps and its format (`flac`, `mp3`…), before any transcoding. */
    val bitRate: Int? = null,
    val format: String? = null,
)

/** The queue a server keeps for its user across clients: [positionMs] into [currentId], saved by [changedBy]. */
data class ServerPlayQueue(val songs: List<ServerSong>, val currentId: String?, val positionMs: Long, val changedBy: String?)

/** The API a [MusicServer] client talks to its server now. */
enum class ServerProtocol {
    /** The server's own API (Navidrome's `/api`). */
    Native,

    /** Subsonic's `/rest`, with the OpenSubsonic extensions where the server has them. */
    OpenSubsonic,
}

/** [smart]: filled by the server from rules, so its songs cannot be added or removed by hand. */
data class ServerPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val durationMs: Long?,
    val smart: Boolean = false,
    val coverId: String? = null,
)

/** What the server knows about an artist: a biography (plain text), a picture, artists like it. */
data class ArtistInfo(val biography: String?, val imageUrl: String?, val similar: List<ServerArtist>)

class ServerSearchResults(val songs: List<ServerSong>, val albums: List<ServerAlbum>, val artists: List<ServerArtist>)

enum class AlbumSort { Recent, Name, Artist, Year, Random, MostPlayed, Starred }

/** The library's song orders; a server lists the ones it can in [MusicServer.songSorts]. */
enum class SongSort { Title, Artist, Album, Recent, Year, MostPlayed, RecentlyPlayed, Random }

/** A genre as the server tallies it; [id] is what the server filters by (the name where it has no ids). */
data class ServerGenre(val id: String, val name: String, val songCount: Int?, val albumCount: Int?)

/** What a library list narrows to: the user's favorites, one genre. */
data class LibraryFilter(val starred: Boolean = false, val genre: ServerGenre? = null) {
    val none: Boolean get() = !starred && genre == null
}

/** Wrong user or password: the one sign-in failure the screen explains in words. */
class ServerAuthException : Exception("music server: bad credentials")

/** The server takes only the password itself, which the user has not agreed to send: the account form asks. */
class ServerPasswordNeededException(cause: Throwable) : Exception("music server: only the password itself is accepted", cause)

/** A song's stream: [uri] plays it, [thumbnailUrl] is its cover at queue size. */
data class ServerStream(val song: ServerSong, val uri: String, val thumbnailUrl: String?)

/** Where a song's original file downloads from; [extension] when the URL does not say it. */
class ServerDownload(val url: String, val extension: String? = null)
