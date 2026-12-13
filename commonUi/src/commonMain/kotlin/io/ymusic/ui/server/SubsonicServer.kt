package io.ymusic.ui.server

import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import io.ymusic.ui.lyrics.LyricLine
import io.ymusic.ui.lyrics.LyricsParser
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.use
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import kotlin.random.Random

/** A Subsonic `failed` response: [code] is the API's error number (40 wrong credentials, 41 no token auth, 70 not found). */
class SubsonicException(val code: Int?, message: String?) : Exception("subsonic error $code: $message")

/**
 * The Subsonic REST API (`/rest/<method>`, JSON), with the OpenSubsonic extensions where the server has them:
 * Airsonic, Gonic, Ampache, LMS, Nextcloud Music and the rest. Signs each call with a salted MD5 token, or with the
 * hex-encoded password for servers that refuse tokens (LDAP accounts).
 */
class SubsonicServer(
    override val account: ServerAccount,
    private val http: KmpHttpClient = serverHttp,
    private val streamKbps: () -> Int = { 0 },
) : MusicServer {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var useToken = true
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
    private suspend fun call(
        endpoint: String,
        query: Map<String, String?> = emptyMap(),
        repeated: List<Pair<String, String>> = emptyList(),
    ): JsonObject {
        try {
            return request(endpoint, query, repeated)
        } catch (e: SubsonicException) {
            if (e.code != TOKEN_AUTH_UNSUPPORTED || !useToken) throw e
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
        return when {
            filter.genre != null -> call("getAlbumList2", page + mapOf("type" to "byGenre", "genre" to filter.genre.name))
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
        return LyricsParser.parse(text).takeIf { lines -> lines.any { it.text.isNotEmpty() } }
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

    override suspend fun downloadFile(songId: String): ServerFile {
        signIn()
        return ServerFile(url("download", mapOf("id" to songId)))
    }

    override suspend fun song(songId: String): ServerSong? = call("getSong", mapOf("id" to songId)).objectOrNull("song")?.let(::song)

    override suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> {
        signIn()
        val quality = subsonicQuality(streamKbps())
        return songs.map { song ->
            PlayableItem.LocalMedia(
                uri = url("stream", mapOf("id" to song.id) + quality),
                title = song.title,
                artist = song.artist,
                album = song.album,
                thumbnailUrl = song.coverId?.let { url("getCoverArt", mapOf("id" to it, "size" to "600")) },
                durationMs = song.durationMs,
                loudnessGainDb = song.gainDb,
                albumGainDb = song.albumGainDb,
                trackPeak = song.trackPeak,
                albumPeak = song.albumPeak,
            )
        }
    }

    companion object {
        const val API_VERSION = "1.16.1"

        /** Asks `stream` for MP3: every engine decodes it, whatever the file is. */
        val TRANSCODE = mapOf("format" to "mp3", "maxBitRate" to "320")

        /**
         * Songs like [songId]: `getSimilarSongs2` takes an artist id on most servers and a song id on some, so the
         * song's, then its artist's, then `getSimilarSongs` (which takes either). A server's refusal of one of them (it
         * doesn't take that id, or lacks the call) moves on to the next: an empty list means the caller falls back to random songs.
         */
        suspend fun similarSongs(
            songId: String,
            count: Int,
            artistOf: suspend (String) -> String?,
            call: suspend (String, Map<String, String>) -> JsonObject,
        ): List<ServerSong> {
            suspend fun ask(endpoint: String, id: String, key: String): List<ServerSong> = try {
                songs(call(endpoint, mapOf("id" to id, "count" to "$count")), key).filter { it.id != songId }
            } catch (e: SubsonicException) {
                emptyList()
            }
            ask("getSimilarSongs2", songId, "similarSongs2").ifEmpty { null }?.let { return it }
            val artistId = try {
                artistOf(songId)
            } catch (e: SubsonicException) {
                null
            }
            if (artistId != null) ask("getSimilarSongs2", artistId, "similarSongs2").ifEmpty { null }?.let { return it }
            return ask("getSimilarSongs", songId, "similarSongs")
        }
        const val CLIENT_NAME = "Sonora"
        private const val WRONG_CREDENTIALS = 40
        private const val TOKEN_AUTH_UNSUPPORTED = 41
        private const val NOT_IMPLEMENTED = 0
        private const val NOT_FOUND = 70
        internal const val SIMILAR_ARTISTS = 12

        /** A list field: a JSON array, or the lone object old servers send for a list of one. */
        private fun JsonObject?.list(key: String): List<JsonObject> = when (val value = this?.get(key)) {
            is JsonArray -> value.filterIsInstance<JsonObject>()
            is JsonObject -> listOf(value)
            else -> emptyList()
        }

        /** OpenSubsonic `lyricsList.structuredLyrics` from a response (or a whole `subsonic-response` envelope). */
        internal fun structuredLyrics(response: JsonElement): List<LyricLine>? {
            val obj = response as? JsonObject ?: return null
            val inner = obj.objectOrNull("subsonic-response") ?: obj
            if (inner.stringOrNull("status") != null && inner.stringOrNull("status") != "ok") return null
            return LyricsParser.structured(inner.objectOrNull("lyricsList").list("structuredLyrics"))
                ?.takeIf { lines -> lines.any { it.text.isNotEmpty() } }
        }

        /** `getArtistInfo2`'s answer (or the whole response holding it). */
        internal fun artistInfo(response: JsonObject): ArtistInfo {
            val info = response.objectOrNull("artistInfo2")
            return ArtistInfo(
                biography = plainBiography(info?.stringOrNull("biography")),
                imageUrl = info?.stringOrNull("largeImageUrl")?.takeIf { it.isNotBlank() } ?: info?.stringOrNull("mediumImageUrl")?.takeIf { it.isNotBlank() },
                similar = info.list("similarArtist").map(::artist),
            )
        }

        private fun artist(o: JsonObject) = ServerArtist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            albumCount = o.intOrNull("albumCount") ?: 0,
            coverId = o.stringOrNull("coverArt"),
        )

        private fun album(o: JsonObject) = ServerAlbum(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name") ?: o.stringOrNull("title").orEmpty(),
            artist = o.stringOrNull("artist"),
            artistId = o.stringOrNull("artistId"),
            year = o.intOrNull("year")?.takeIf { it > 0 },
            songCount = o.intOrNull("songCount") ?: 0,
            coverId = o.stringOrNull("coverArt"),
            starred = o.stringOrNull("starred") != null,
            rating = o.intOrNull("userRating")?.takeIf { it in 1..5 },
        )

        /** The songs under [key] of an API response, as `getSimilarSongs2` or `getRandomSongs` lists them. */
        internal fun songs(response: JsonObject, key: String): List<ServerSong> =
            response.objectOrNull(key).list("song").map(::song)

        internal fun playQueue(response: JsonObject): ServerPlayQueue? {
            val queue = response.objectOrNull("playQueue") ?: return null
            val songs = queue.list("entry").map(::song)
            if (songs.isEmpty()) return null
            return ServerPlayQueue(songs, queue.stringOrNull("current"), queue.longOrNull("position") ?: 0L, queue.stringOrNull("changedBy"))
        }

        private fun song(o: JsonObject) = ServerSong(
            id = o.stringOrNull("id").orEmpty(),
            title = o.stringOrNull("title").orEmpty(),
            artist = o.stringOrNull("artist"),
            album = o.stringOrNull("album"),
            albumId = o.stringOrNull("albumId"),
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            track = o.intOrNull("track"),
            disc = o.intOrNull("discNumber"),
            coverId = o.stringOrNull("coverArt"),
            gainDb = o.objectOrNull("replayGain")?.doubleOrNull("trackGain"),
            albumGainDb = o.objectOrNull("replayGain")?.doubleOrNull("albumGain"),
            trackPeak = o.objectOrNull("replayGain")?.doubleOrNull("trackPeak")?.takeIf { it > 0.0 },
            albumPeak = o.objectOrNull("replayGain")?.doubleOrNull("albumPeak")?.takeIf { it > 0.0 },
            artistId = o.stringOrNull("artistId"),
            genre = o.stringOrNull("genre"),
            starred = o.stringOrNull("starred") != null,
            rating = o.intOrNull("userRating")?.takeIf { it in 1..5 },
            year = o.intOrNull("year")?.takeIf { it > 0 },
            addedAt = o.stringOrNull("created")?.let(::isoMillis),
        )

        private fun playlist(o: JsonObject) = ServerPlaylist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            songCount = o.intOrNull("songCount") ?: 0,
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            coverId = o.stringOrNull("coverArt"),
        )
    }
}
