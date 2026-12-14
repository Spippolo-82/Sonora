package io.sonora.source.server

import io.sonora.core.model.LrcParser
import io.sonora.core.model.LyricLine
import io.sonora.core.spi.ShareLinkOptions
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerDownload
import io.sonora.core.spi.server.ServerGenre
import io.sonora.core.spi.server.ServerPlayQueue
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerProtocol
import io.sonora.core.spi.server.ServerSearchResults
import io.sonora.core.spi.server.ServerSmartPlaylists
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerStream
import io.sonora.core.spi.server.SongSort
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.toHttpUrlOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull

/**
 * Navidrome's native REST API (`/auth/login` + `/api/…`, the API its own web UI uses): JWT in
 * `X-ND-Authorization`, rotated by the server on every response. Streams, cover art and lyrics go through the
 * Subsonic endpoints, signed with the login's Subsonic token. Song stars and ratings try the native endpoints
 * first and use Subsonic's where the server has none. [NavidromeClient] falls back to [SubsonicServer] whole.
 */
internal class NavidromeServer(
    account: ServerAccount,
    http: KmpHttpClient = serverHttp,
    private val streamKbps: () -> Int = { 0 },
) : NavidromeApi(account, http),
    MusicServer {

    override val protocol: ServerProtocol get() = ServerProtocol.Native

    override val albumSorts: List<AlbumSort> = AlbumSort.entries

    override suspend fun signIn() {
        login()
    }

    /** A public link the server makes for [id]; only the native API can let its visitors download. */
    internal suspend fun createShare(id: String, options: ShareLinkOptions): String {
        val created = subsonicCall("createShare", subsonicShareQuery(id, options).filterNotNullValues()).createdShare()
        if (options.downloadable) native.allowShareDownloads(created.id, options.description.trim())
        return created.url
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val (field, order) = albumOrder(sort)
        val filter = if (sort == AlbumSort.Starred) mapOf("starred" to "true") else emptyMap()
        return get("album", query = page(start, count, field, order) + filter).objects().map(::album)
    }

    private fun albumOrder(sort: AlbumSort): Pair<String, String> = when (sort) {
        AlbumSort.Recent -> "recently_added" to "DESC"
        AlbumSort.Name -> "name" to "ASC"
        AlbumSort.Artist -> "artist" to "ASC"
        AlbumSort.Year -> "max_year" to "DESC"
        AlbumSort.Random -> "random" to "ASC"
        AlbumSort.MostPlayed -> "play_count" to "DESC"
        AlbumSort.Starred -> "starred_at" to "DESC"
    }

    private fun filterQuery(filter: LibraryFilter): Map<String, String> = buildMap {
        if (filter.starred) put("starred", "true")
        filter.genre?.let { put("genre_id", it.id) }
    }

    override val filtersAlbums: Boolean get() = true

    override suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> {
        if (filter.none) return albums(sort, start, count)
        val (field, order) = albumOrder(sort)
        return get("album", query = page(start, count, field, order) + filterQuery(filter)).objects().map(::album)
    }

    override val songSorts: List<SongSort> = SongSort.entries

    override suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> {
        val (field, order) = when (sort) {
            SongSort.Title -> "title" to "ASC"
            SongSort.Artist -> "artist" to "ASC"
            SongSort.Album -> "album" to "ASC"
            SongSort.Recent -> "created_at" to "DESC"
            SongSort.Year -> "year" to "DESC"
            SongSort.MostPlayed -> "play_count" to "DESC"
            SongSort.RecentlyPlayed -> "play_date" to "DESC"
            SongSort.Random -> "random" to "ASC"
        }
        return get("song", query = page(start, count, field, order) + filterQuery(filter)).objects().map(::song)
    }

    override suspend fun genres(): List<ServerGenre> =
        get("genre", query = page(0, 2000, "name", "ASC")).objects().mapNotNull { o ->
            val name = o.stringOrNull("name")?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            ServerGenre(o.stringOrNull("id") ?: name, name, o.intOrNull("songCount"), o.intOrNull("albumCount"))
        }

    override val listsAlbumArtists: Boolean get() = true

    override val starsArtists: Boolean get() = true

    override suspend fun starredArtists(): List<ServerArtist> =
        get("artist", query = page(0, 5000, "name", "ASC") + ("starred" to "true")).objects().map(::artist)

    override suspend fun albumArtists(): List<ServerArtist> =
        get("artist", query = page(0, 5000, "name", "ASC") + ("role" to "albumartist")).objects().map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> =
        get("album", query = page(0, 500, "max_year", "ASC") + ("artist_id" to artistId)).objects().map(::album)

    override suspend fun artists(): List<ServerArtist> =
        get("artist", query = page(0, 5000, "name", "ASC")).objects().map(::artist)

    override suspend fun albumSongs(albumId: String): List<ServerSong> =
        get("song", query = page(0, 1000, "album", "ASC") + ("album_id" to albumId)).objects().map(::song)

    override suspend fun playlists(): List<ServerPlaylist> = native.playlists(page(0, 500, "name", "ASC")).map(::playlist)

    override val smartPlaylists: ServerSmartPlaylists = object : ServerSmartPlaylists {
        override suspend fun rules(playlistId: String): JsonObject? =
            native.playlist(playlistId)?.takeIf(::isSmart)?.get("rules") as? JsonObject

        override suspend fun save(playlistId: String?, name: String, rules: JsonObject): ServerPlaylist {
            val id = if (playlistId == null) {
                val body = buildJsonObject {
                    put("name", name)
                    put("rules", rules)
                    put("public", false)
                }
                (call("POST", listOf("playlist"), emptyMap(), body) as? JsonObject)?.stringOrNull("id")
                    ?: error("navidrome: no id for the new smart playlist")
            } else {
                // The update rewrites every field it is sent: send the playlist back whole with the two changed.
                val current = get("playlist", playlistId) as? JsonObject ?: error("navidrome: playlist $playlistId not found")
                call("PUT", listOf("playlist", playlistId), emptyMap(), JsonObject(current + mapOf("name" to JsonPrimitive(name), "rules" to rules)))
                playlistId
            }
            return (get("playlist", id) as? JsonObject)?.let(::playlist) ?: ServerPlaylist(id, name, 0, null, smart = true, coverId = "pl-$id")
        }

        override suspend fun values(key: String): List<String> {
            val names = when (key) {
                "genre" -> get("genre", query = page(0, 2000, "name", "ASC"))
                "artist" -> get("artist", query = page(0, 5000, "name", "ASC"))
                "albumartist" -> get("artist", query = page(0, 5000, "name", "ASC") + ("role" to "albumartist"))
                "album" -> get("album", query = page(0, 5000, "name", "ASC"))
                else -> return emptyList()
            }.objects().mapNotNull { it.stringOrNull("name")?.trim()?.takeIf(String::isNotEmpty) }
            return names.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        }
    }

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        get("playlist", playlistId, "tracks", query = page(0, 5000, "id", "ASC")).objects().map { json ->
            song(json).let { s -> json.stringOrNull("mediaFileId")?.let { s.copy(id = it) } ?: s }
        }

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist =
        subsonicCall("createPlaylist", mapOf("name" to name), songIds.map { "songId" to it }).objectOrNull("playlist")?.let { o ->
            val id = o.stringOrNull("id").orEmpty()
            ServerPlaylist(id, o.stringOrNull("name") ?: name, o.intOrNull("songCount") ?: songIds.size, null, coverId = "pl-$id")
        } ?: playlists().last { it.name == name }

    override suspend fun renamePlaylist(playlistId: String, name: String) {
        subsonicCall("updatePlaylist", mapOf("playlistId" to playlistId, "name" to name))
    }

    override suspend fun deletePlaylist(playlistId: String) {
        subsonicCall("deletePlaylist", mapOf("id" to playlistId))
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        subsonicCall("updatePlaylist", mapOf("playlistId" to playlistId), songIds.map { "songIdToAdd" to it })
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        subsonicCall("updatePlaylist", mapOf("playlistId" to playlistId), positions.map { "songIndexToRemove" to it.toString() })
    }

    override suspend fun search(text: String): ServerSearchResults = ServerSearchResults(
        songs = get("song", query = page(0, 50, "title", "ASC") + ("title" to text)).objects().map(::song),
        albums = get("album", query = page(0, 30, "name", "ASC") + ("name" to text)).objects().map(::album),
        artists = get("artist", query = page(0, 30, "name", "ASC") + ("name" to text)).objects().map(::artist),
    )

    /**
     * OpenSubsonic `getLyricsBySongId` (synced when the server has them), else the native song's `lyrics` field for
     * servers without it: plain text, LRC, or the structured list as a JSON string.
     */
    override suspend fun lyrics(songId: String): List<LyricLine>? {
        val request = RequestBuilder()
            .url(subsonic("getLyricsBySongId", login(), mapOf("id" to songId, "f" to "json")))
            .get()
            .build()
        val (code, text) = exchange(request) { c, t -> c to t }
        if (code in 200..299) {
            SubsonicProtocol.structuredLyrics(serverJson.parseToJsonElement(text))?.let { return it }
        }
        val raw = (get("song", songId) as JsonObject).stringOrNull("lyrics")?.takeIf { it.isNotBlank() } ?: return null
        val lines = if (raw.trimStart().startsWith("[{")) {
            (serverJson.parseToJsonElement(raw) as? JsonArray)?.let { StructuredLyrics.parse(it) }
        } else {
            LrcParser.parse(raw)
        }
        return lines?.takeIf { it.any { line -> line.text.isNotEmpty() } }
    }

    override fun songIdOf(uri: String): String? {
        if (account.addresses.none { uri.startsWith("$it/rest/stream?") }) return null
        return uri.toHttpUrlOrNull()?.queryParameter("id")
    }

    override suspend fun song(songId: String): ServerSong? = native.song(songId)?.let(::song)

    override suspend fun isStarred(songId: String): Boolean = native.song(songId)?.boolOrNull("starred") == true

    override suspend fun setStarred(songId: String, starred: Boolean) {
        if (native.starSong(songId, starred)) return
        subsonicCall(if (starred) "star" else "unstar", mapOf("id" to songId))
    }

    override suspend fun isArtistStarred(artistId: String): Boolean =
        (get("artist", artistId) as? JsonObject)?.boolOrNull("starred") == true

    override suspend fun setArtistStarred(artistId: String, starred: Boolean) {
        subsonicCall(if (starred) "star" else "unstar", mapOf("artistId" to artistId))
    }

    override val starsAlbums: Boolean get() = true

    override suspend fun isAlbumStarred(albumId: String): Boolean =
        (get("album", albumId) as? JsonObject)?.boolOrNull("starred") == true

    override suspend fun setAlbumStarred(albumId: String, starred: Boolean) {
        subsonicCall(if (starred) "star" else "unstar", mapOf("albumId" to albumId))
    }

    override val ratesItems: Boolean get() = true

    override suspend fun rating(kind: RatedKind, id: String): Int? {
        val path = when (kind) {
            RatedKind.Song -> "song"
            RatedKind.Album -> "album"
            RatedKind.Artist -> "artist"
        }
        return (get(path, id) as? JsonObject)?.intOrNull("rating")?.takeIf { it in 1..5 }
    }

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) {
        if (kind == RatedKind.Song && native.rateSong(id, stars)) return
        subsonicCall("setRating", mapOf("id" to id, "rating" to "${stars.coerceIn(0, 5)}"))
    }

    override suspend fun scrobble(songId: String, submission: Boolean) {
        subsonicCall("scrobble", mapOf("id" to songId, "submission" to "$submission"))
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo =
        SubsonicProtocol.artistInfo(subsonicCall("getArtistInfo2", mapOf("id" to artistId, "count" to "${SubsonicProtocol.SIMILAR_ARTISTS}")))

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val similar = SubsonicProtocol.similarSongs(songId, count, artistOf = { song(it)?.artistId }) { endpoint, query ->
            subsonicCall(endpoint, query)
        }
        if (similar.isNotEmpty()) return similar
        return SubsonicProtocol.songs(subsonicCall("getRandomSongs", mapOf("size" to "$count")), "randomSongs")
            .filter { it.id != songId }
    }

    override suspend fun transcodedStream(songId: String): String {
        native.reset()
        return subsonic("stream", login(), mapOf("id" to songId) + SubsonicProtocol.TRANSCODE)
    }

    override val keepsPlayQueue: Boolean get() = true

    override suspend fun playQueue(): ServerPlayQueue? = SubsonicProtocol.playQueue(subsonicCall("getPlayQueue", emptyMap()))

    override suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) {
        subsonicCall("savePlayQueue", mapOf("current" to currentId, "position" to positionMs.toString()), songIds.map { "id" to it })
    }

    override suspend fun downloadFile(songId: String): ServerDownload = ServerDownload(subsonic("download", login(), mapOf("id" to songId)))

    override suspend fun coverUrl(coverId: String, size: Int): String =
        subsonic("getCoverArt", login(), mapOf("id" to coverId, "size" to size.toString()))

    override suspend fun streams(songs: List<ServerSong>): List<ServerStream> {
        val session = login()
        val quality = subsonicQuality(streamKbps())
        return songs.map { song ->
            ServerStream(song, uri = subsonic("stream", session, mapOf("id" to song.id) + quality), thumbnailUrl = song.coverId?.let { subsonic("getCoverArt", session, mapOf("id" to it, "size" to "600")) })
        }
    }
}
