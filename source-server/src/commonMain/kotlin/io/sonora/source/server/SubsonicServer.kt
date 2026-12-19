package io.sonora.source.server

import io.sonora.core.model.LrcParser
import io.sonora.core.model.LyricLine
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerDownload
import io.sonora.core.spi.server.ServerGenre
import io.sonora.core.spi.server.ServerPasswordNeededException
import io.sonora.core.spi.server.ServerPlayQueue
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSearchResults
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerStream
import io.sonora.core.spi.server.SongSort
import io.sonora.source.server.SubsonicProtocol.API_VERSION
import io.sonora.source.server.SubsonicProtocol.CLIENT_NAME
import io.sonora.source.server.SubsonicProtocol.NOT_FOUND
import io.sonora.source.server.SubsonicProtocol.NOT_IMPLEMENTED
import io.sonora.source.server.SubsonicProtocol.SIMILAR_ARTISTS
import io.sonora.source.server.SubsonicProtocol.TOKEN_AUTH_UNSUPPORTED
import io.sonora.source.server.SubsonicProtocol.TRANSCODE
import io.sonora.source.server.SubsonicProtocol.WRONG_CREDENTIALS
import io.sonora.source.server.SubsonicProtocol.album
import io.sonora.source.server.SubsonicProtocol.artist
import io.sonora.source.server.SubsonicProtocol.artistInfo
import io.sonora.source.server.SubsonicProtocol.list
import io.sonora.source.server.SubsonicProtocol.playQueue
import io.sonora.source.server.SubsonicProtocol.playlist
import io.sonora.source.server.SubsonicProtocol.similarSongs
import io.sonora.source.server.SubsonicProtocol.song
import io.sonora.source.server.SubsonicProtocol.songs
import io.sonora.source.server.SubsonicProtocol.structuredLyrics
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.use
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import kotlin.random.Random

/**
 * The Subsonic REST API (`/rest/<method>`, JSON), with the OpenSubsonic extensions where the server has them:
 * Airsonic, Gonic, Ampache, LMS, Nextcloud Music and the rest. Signs each call with a salted MD5 token, or with the
 * hex-encoded password for servers that refuse tokens (LDAP accounts).
 */
internal class SubsonicServer(
    override val account: ServerAccount,
    private val http: KmpHttpClient = serverHttp,
    private val streamKbps: () -> Int = { 0 },
) : MusicServer {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var useToken = true

    // Anyone on the path can answer "tokens unsupported" over plain http and read the password that follows.
    private val plainPasswordAllowed = base.startsWith("https://", ignoreCase = true) || base.toHttpUrlOrNull()?.host?.let(::isLocalNetworkHost) == true
    private var signedIn = false

    override val albumSorts: List<AlbumSort> = AlbumSort.entries

    override suspend fun signIn() {
        if (mutex.withLock { signedIn }) return
        call("ping")
        mutex.withLock { signedIn = true }
    }

    private fun url(endpoint: String, query: Map<String, String?>, repeated: List<Pair<String, String>> = emptyList()): String {
        val builder = requireNotNull("$base/rest/$endpoint".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        builder.addQueryParameter("u", account.username)
        if (useToken) {
            val salt = (1..12).map { "abcdefghijklmnopqrstuvwxyz0123456789"[Random.nextInt(36)] }.joinToString("")
            builder.addQueryParameter("t", (account.password + salt).encodeUtf8().md5().hex())
            builder.addQueryParameter("s", salt)
        } else {
            builder.addQueryParameter("p", "enc:" + account.password.encodeUtf8().hex())
        }
        builder.addQueryParameter("v", API_VERSION)
        builder.addQueryParameter("c", CLIENT_NAME)
        builder.addQueryParameter("f", "json")
        query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
        repeated.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    /** One API call's response object; throws [ServerAuthException] on bad credentials. */
    internal suspend fun call(
        endpoint: String,
        query: Map<String, String?> = emptyMap(),
        repeated: List<Pair<String, String>> = emptyList(),
    ): JsonObject {
        try {
            return request(endpoint, query, repeated)
        } catch (e: SubsonicException) {
            if (e.code != TOKEN_AUTH_UNSUPPORTED || !useToken) throw e
            if (!plainPasswordAllowed) throw PlainPasswordRefusedException(e)
            if (!account.plainPassword) throw ServerPasswordNeededException(e)
            useToken = false
            return request(endpoint, query, repeated)
        }
    }

    override val keepsPlayQueue: Boolean get() = true

    override suspend fun playQueue(): ServerPlayQueue? = playQueue(call("getPlayQueue"))

    override suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) {
        call("savePlayQueue", mapOf("current" to currentId, "position" to positionMs.toString()), songIds.map { "id" to it })
    }

    private suspend fun request(endpoint: String, query: Map<String, String?>, repeated: List<Pair<String, String>>): JsonObject {
        val request = RequestBuilder().url(url(endpoint, query, repeated)).get().build()
        val (code, text) = withContext(Dispatchers.IO) {
            http.execute(request).use { it.code to it.body.utf8String() }
        }
        if (code == 401) throw ServerAuthException()
        if (code !in 200..299) throw HttpStatusException(code)
        val response = (serverJson.parseToJsonElement(text) as? JsonObject)?.objectOrNull("subsonic-response")
            ?: error("subsonic $endpoint: no subsonic-response")
        if (response.stringOrNull("status") != "ok") {
            val err = response.objectOrNull("error")
            val errCode = err?.intOrNull("code")
            if (errCode == WRONG_CREDENTIALS) throw ServerAuthException()
            throw SubsonicException(errCode, err?.stringOrNull("message"))
        }
        return response
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val type = when (sort) {
            AlbumSort.Recent -> "newest"
            AlbumSort.Name -> "alphabeticalByName"
            AlbumSort.Artist -> "alphabeticalByArtist"
            AlbumSort.Year -> "byYear"
            AlbumSort.Random -> "random"
            AlbumSort.MostPlayed -> "frequent"
            AlbumSort.Starred -> "starred"
        }
        val years = if (sort == AlbumSort.Year) mapOf("fromYear" to "9999", "toYear" to "0") else emptyMap()
        val query = mapOf("type" to type, "size" to count.toString(), "offset" to start.toString()) + years
        return call("getAlbumList2", query).objectOrNull("albumList2").list("album").map(::album)
    }

    override val filtersAlbums: Boolean get() = true

    override suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> {
        val page = mapOf("size" to count.toString(), "offset" to start.toString())
        val genre = filter.genre
        return when {
            genre != null -> call("getAlbumList2", page + mapOf("type" to "byGenre", "genre" to genre.name))
                .objectOrNull("albumList2").list("album").map(::album)
                .let { list -> if (filter.starred) list.filter { it.id in starredAlbumIds() } else list }
            filter.starred -> albums(AlbumSort.Starred, start, count)
            else -> albums(sort, start, count)
        }
    }

    override val starsArtists: Boolean get() = true

    override suspend fun starredArtists(): List<ServerArtist> =
        call("getStarred2").objectOrNull("starred2").list("artist").map(::artist).sortedBy { it.name.lowercase() }

    override suspend fun isArtistStarred(artistId: String): Boolean =
        call("getArtist", mapOf("id" to artistId)).objectOrNull("artist")?.stringOrNull("starred") != null

    override suspend fun setArtistStarred(artistId: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", mapOf("artistId" to artistId))
    }

    override val starsAlbums: Boolean get() = true

    override suspend fun isAlbumStarred(albumId: String): Boolean =
        call("getAlbum", mapOf("id" to albumId)).objectOrNull("album")?.stringOrNull("starred") != null

    override suspend fun setAlbumStarred(albumId: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", mapOf("albumId" to albumId))
    }

    private suspend fun starredAlbumIds(): Set<String> =
        call("getStarred2").objectOrNull("starred2").list("album").map { it.stringOrNull("id").orEmpty() }.toSet()

    override val songSorts: List<SongSort> = listOf(SongSort.Title, SongSort.Random)

    override suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> {
        val genre = filter.genre?.name
        return when {
            filter.starred -> call("getStarred2").objectOrNull("starred2").list("song").map(::song)
                .filter { genre == null || it.genre == genre }.drop(start).take(count)
            sort == SongSort.Random -> if (start > 0) emptyList() else songs(call("getRandomSongs", mapOf("size" to "$count", "genre" to genre)), "randomSongs")
            genre != null -> songs(call("getSongsByGenre", mapOf("genre" to genre, "count" to "$count", "offset" to "$start")), "songsByGenre")
            else -> call("search3", mapOf("query" to "", "songCount" to "$count", "songOffset" to "$start", "albumCount" to "0", "artistCount" to "0"))
                .objectOrNull("searchResult3").list("song").map(::song)
        }
    }

    override suspend fun genres(): List<ServerGenre> =
        call("getGenres").objectOrNull("genres").list("genre").mapNotNull { o ->
            val name = o.stringOrNull("value")?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            ServerGenre(name, name, o.intOrNull("songCount"), o.intOrNull("albumCount"))
        }.sortedBy { it.name.lowercase() }

    override suspend fun artists(): List<ServerArtist> =
        call("getArtists").objectOrNull("artists").list("index").flatMap { it.list("artist") }.map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> =
        call("getArtist", mapOf("id" to artistId)).objectOrNull("artist").list("album").map(::album)
            .sortedBy { it.year ?: Int.MAX_VALUE }

    override suspend fun albumSongs(albumId: String): List<ServerSong> =
        call("getAlbum", mapOf("id" to albumId)).objectOrNull("album").list("song").map(::song)

    override suspend fun playlists(): List<ServerPlaylist> =
        call("getPlaylists").objectOrNull("playlists").list("playlist").map(::playlist)

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        call("getPlaylist", mapOf("id" to playlistId)).objectOrNull("playlist").list("entry").map(::song)

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist =
        call("createPlaylist", mapOf("name" to name), songIds.map { "songId" to it }).objectOrNull("playlist")?.let(::playlist)
            ?: playlists().last { it.name == name }

    override suspend fun renamePlaylist(playlistId: String, name: String) {
        call("updatePlaylist", mapOf("playlistId" to playlistId, "name" to name))
    }

    override suspend fun deletePlaylist(playlistId: String) {
        call("deletePlaylist", mapOf("id" to playlistId))
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        call("updatePlaylist", mapOf("playlistId" to playlistId), songIds.map { "songIdToAdd" to it })
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        call("updatePlaylist", mapOf("playlistId" to playlistId), positions.map { "songIndexToRemove" to it.toString() })
    }

    override suspend fun search(text: String): ServerSearchResults {
        val result = call(
            "search3",
            mapOf("query" to text, "songCount" to "50", "albumCount" to "30", "artistCount" to "30"),
        ).objectOrNull("searchResult3")
        return ServerSearchResults(
            songs = result.list("song").map(::song),
            albums = result.list("album").map(::album),
            artists = result.list("artist").map(::artist),
        )
    }

    /** OpenSubsonic `getLyricsBySongId`, else the original API's plain `getLyrics` by artist and title. */
    override suspend fun lyrics(songId: String): List<LyricLine>? {
        try {
            structuredLyrics(call("getLyricsBySongId", mapOf("id" to songId)))?.let { return it }
        } catch (e: SubsonicException) {
            if (e.code != NOT_FOUND && e.code != NOT_IMPLEMENTED && e.code != null) throw e
        } catch (e: HttpStatusException) {
            if (e.code != 404) throw e
        }
        val song = call("getSong", mapOf("id" to songId)).objectOrNull("song") ?: return null
        val text = call(
            "getLyrics",
            mapOf("artist" to song.stringOrNull("artist"), "title" to song.stringOrNull("title")),
        ).objectOrNull("lyrics")?.stringOrNull("value")?.takeIf { it.isNotBlank() } ?: return null
        return LrcParser.parse(text).takeIf { lines -> lines.any { it.text.isNotEmpty() } }
    }

    override fun songIdOf(uri: String): String? {
        if (account.addresses.none { uri.startsWith("$it/rest/stream") }) return null
        return uri.toHttpUrlOrNull()?.queryParameter("id")
    }

    override suspend fun isStarred(songId: String): Boolean =
        call("getSong", mapOf("id" to songId)).objectOrNull("song")?.stringOrNull("starred") != null

    override suspend fun setStarred(songId: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", mapOf("id" to songId))
    }

    override val ratesItems: Boolean get() = true

    override suspend fun rating(kind: RatedKind, id: String): Int? {
        val (method, key) = when (kind) {
            RatedKind.Song -> "getSong" to "song"
            RatedKind.Album -> "getAlbum" to "album"
            RatedKind.Artist -> "getArtist" to "artist"
        }
        return call(method, mapOf("id" to id)).objectOrNull(key)?.intOrNull("userRating")?.takeIf { it in 1..5 }
    }

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) {
        call("setRating", mapOf("id" to id, "rating" to "${stars.coerceIn(0, 5)}"))
    }

    override suspend fun scrobble(songId: String, submission: Boolean) {
        call("scrobble", mapOf("id" to songId, "submission" to "$submission"))
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo = try {
        artistInfo(call("getArtistInfo2", mapOf("id" to artistId, "count" to "$SIMILAR_ARTISTS")))
    } catch (e: SubsonicException) {
        if (e.code != NOT_FOUND && e.code != NOT_IMPLEMENTED && e.code != null) throw e
        ArtistInfo(null, null, emptyList())
    }

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val similar = similarSongs(songId, count, artistOf = { song(it)?.artistId }) { endpoint, query -> call(endpoint, query) }
        if (similar.isNotEmpty()) return similar
        return songs(call("getRandomSongs", mapOf("size" to "$count")), "randomSongs").filter { it.id != songId }
    }

    override suspend fun transcodedStream(songId: String): String {
        signIn()
        return url("stream", mapOf("id" to songId) + TRANSCODE)
    }

    override suspend fun coverUrl(coverId: String, size: Int): String =
        url("getCoverArt", mapOf("id" to coverId, "size" to size.toString()))

    override suspend fun downloadFile(songId: String): ServerDownload {
        signIn()
        return ServerDownload(url("download", mapOf("id" to songId)))
    }

    override suspend fun song(songId: String): ServerSong? = call("getSong", mapOf("id" to songId)).objectOrNull("song")?.let(::song)

    override suspend fun streams(songs: List<ServerSong>): List<ServerStream> {
        signIn()
        val quality = subsonicQuality(streamKbps())
        return songs.map { song ->
            ServerStream(song, uri = url("stream", mapOf("id" to song.id) + quality), thumbnailUrl = song.coverId?.let { url("getCoverArt", mapOf("id" to it, "size" to "600")) })
        }
    }
}
