package io.sonora.core.spi.server

import io.sonora.core.model.LyricLine
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagTarget
import kotlinx.serialization.json.JsonObject

/** One music server's library, whatever its API: what the server section browses and plays. */
interface MusicServer {
    val account: ServerAccount

    /** The album orders this server can list; the first is the default. */
    val albumSorts: List<AlbumSort>

    /** The API this client settled on at [signIn]; null where the server has only one. */
    val protocol: ServerProtocol? get() = null

    /** Signs in if not signed in yet; throws [ServerAuthException] on bad credentials. */
    suspend fun signIn()

    suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum>

    suspend fun artists(): List<ServerArtist>

    /** The artists credited for whole albums. */
    suspend fun albumArtists(): List<ServerArtist> = artists()

    /** Whether [albumArtists] lists other artists than [artists]. */
    val listsAlbumArtists: Boolean get() = false

    /** Whether the user can mark artists as favorites on this server, so [starredArtists] lists them. */
    val starsArtists: Boolean get() = false

    suspend fun starredArtists(): List<ServerArtist> = emptyList()

    suspend fun isArtistStarred(artistId: String): Boolean = false

    suspend fun setArtistStarred(artistId: String, starred: Boolean) {}

    /** Whether the user can mark albums as favorites on this server. */
    val starsAlbums: Boolean get() = false

    suspend fun isAlbumStarred(albumId: String): Boolean = false

    suspend fun setAlbumStarred(albumId: String, starred: Boolean) {}

    /** Whether the user can give songs, albums and artists 1 to 5 stars on this server. */
    val ratesItems: Boolean get() = false

    /** The user's stars for [id], a song, album or artist as [kind] says; null when unrated. */
    suspend fun rating(kind: RatedKind, id: String): Int? = null

    /** Gives [id] [stars] from 1 to 5; 0 takes its rating away. */
    suspend fun setRating(kind: RatedKind, id: String, stars: Int) {}

    /** The song orders [songs] takes; empty where the server can't list its songs. */
    val songSorts: List<SongSort> get() = emptyList()

    suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> = emptyList()

    /** Empty where the server keeps no genres. */
    suspend fun genres(): List<ServerGenre> = emptyList()

    /** Whether [albums] takes a [LibraryFilter]. */
    val filtersAlbums: Boolean get() = false

    suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> =
        if (filter.none) albums(sort, start, count) else emptyList()

    suspend fun artistAlbums(artistId: String): List<ServerAlbum>

    suspend fun albumSongs(albumId: String): List<ServerSong>

    suspend fun playlists(): List<ServerPlaylist>

    /** Rule-based playlists the server keeps itself; null when it has none. */
    val smartPlaylists: ServerSmartPlaylists? get() = null

    suspend fun playlistSongs(playlistId: String): List<ServerSong>

    suspend fun createPlaylist(name: String, songIds: List<String> = emptyList()): ServerPlaylist

    suspend fun renamePlaylist(playlistId: String, name: String)

    suspend fun deletePlaylist(playlistId: String)

    suspend fun addToPlaylist(playlistId: String, songIds: List<String>)

    /** Takes out the songs at [positions] of [playlistSongs]' list. */
    suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>)

    suspend fun search(text: String): ServerSearchResults

    suspend fun coverUrl(coverId: String, size: Int): String

    /** The streams of [songs], in order: http streams the local engine plays like files. */
    suspend fun streams(songs: List<ServerSong>): List<ServerStream>

    /** The song's lyrics as the server has them, or null. */
    suspend fun lyrics(songId: String): List<LyricLine>?

    /** The song id of one of this server's stream URLs, or null for any other URI. */
    fun songIdOf(uri: String): String?

    /** A stream of the song transcoded to a format every engine decodes, or null when the server can't transcode. */
    suspend fun transcodedStream(songId: String): String? = null

    /** Whether the user can mark songs as favorites on this server; where not, the heart stays on the device. */
    val starsSongs: Boolean get() = true

    /** Whether [songs] can answer with the user's favorites alone. */
    val listsFavoriteSongs: Boolean get() = starsSongs && songSorts.isNotEmpty()

    /** Whether the user marked the song a favorite on the server. */
    suspend fun isStarred(songId: String): Boolean = false

    suspend fun setStarred(songId: String, starred: Boolean) {}

    /** Reports the song as playing now, or with [submission] as played (the server's play count). */
    suspend fun scrobble(songId: String, submission: Boolean)

    /** The artist's biography, picture and similar artists, as far as the server has them. */
    suspend fun artistInfo(artistId: String): ArtistInfo

    /** Where the song's original file is downloaded, as the server stores it. */
    suspend fun downloadFile(songId: String): ServerDownload

    /** Whether the server's files can be retagged, so [tagTarget] answers. */
    val editsTags: Boolean get() = false

    /** The tag editor's view of the song [songId]. */
    fun tagTarget(songId: String, editor: TagEditorFeature): TagTarget? = null

    /** Up to [count] songs the server mixes from [songId], without it; random songs when it has no mix. */
    suspend fun similarSongs(songId: String, count: Int): List<ServerSong>

    /** Whether the server keeps a play queue per user (Subsonic's savePlayQueue). */
    val keepsPlayQueue: Boolean get() = false

    /** The saved queue, or null when there is none or the server keeps none. */
    suspend fun playQueue(): ServerPlayQueue? = null

    /** One song by id, with its album and artist ids; null when the server has no such song. */
    suspend fun song(songId: String): ServerSong?

    /** Saves the queue for the user's other devices; does nothing where [keepsPlayQueue] is false. */
    suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) = Unit

    companion object {
        const val PAGE = 60
    }
}

/** Playlists the server fills from rules and keeps up to date itself, so every client sees the same songs. */
interface ServerSmartPlaylists {
    /** The rules of [playlistId] in the server's own form, or null when it is an ordinary playlist. */
    suspend fun rules(playlistId: String): JsonObject?

    /** Creates a smart playlist, or with [playlistId] replaces one's name and rules. */
    suspend fun save(playlistId: String?, name: String, rules: JsonObject): ServerPlaylist

    /** The values the library holds for the text field [key] (genres, artists, albums), to pick from in a rule. */
    suspend fun values(key: String): List<String> = emptyList()
}
