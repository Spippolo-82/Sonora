package io.ymusic.ui.server

import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import io.ymusic.ui.lyrics.LyricLine
import io.ymusic.ui.lyrics.LyricsParser
import kmphttp.HttpStatusException
import kmphttp.HttpUrlBuilder
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.Request
import kmphttp.RequestBodyX.toRequestBody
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.use
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull

/** What `/auth/login` hands back: the native API's JWT and the Subsonic token pair streaming and cover art use. */
private data class NavidromeSession(val token: String, val subsonicSalt: String, val subsonicToken: String)

/**
 * Navidrome's native REST API (`/auth/login` + `/api/…`, the API its own web UI uses): JWT in
 * `X-ND-Authorization`, rotated by the server on every response. Streams, cover art and lyrics go through the
 * Subsonic endpoints, signed with the login's Subsonic token.
 */
class NavidromeServer(
    override val account: ServerAccount,
    private val http: KmpHttpClient = serverHttp,
    private val streamKbps: () -> Int = { 0 },
) : MusicServer {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var session: NavidromeSession? = null

    override val albumSorts: List<AlbumSort> = AlbumSort.entries

    override suspend fun signIn() {
        login()
    }

    private suspend fun login(): NavidromeSession = mutex.withLock { session ?: authenticate().also { session = it } }

    private suspend fun authenticate(): NavidromeSession {
        val body = buildJsonObject {
            put("username", account.username)
            put("password", account.password)
        }.toString()
        val request = RequestBuilder().url(url("auth", "login").build())
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val json = exchange(request) { code, text ->
            when {
                code == 401 || code == 403 -> throw ServerAuthException()
                code !in 200..299 -> throw HttpStatusException(code)
                else -> serverJson.parseToJsonElement(text) as JsonObject
            }
        }
        return NavidromeSession(
            token = json.stringOrNull("token") ?: error("navidrome login: no token"),
            subsonicSalt = json.stringOrNull("subsonicSalt") ?: error("navidrome login: no subsonicSalt"),
            subsonicToken = json.stringOrNull("subsonicToken") ?: error("navidrome login: no subsonicToken"),
        )
    }

    private suspend fun get(vararg path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        call("GET", path.toList(), query, body = null)

    private suspend fun call(method: String, path: List<String>, query: Map<String, String?>, body: JsonObject?): JsonElement {
        var retried = false
        while (true) {
            val current = login()
            val builder = url("api", *path.toTypedArray())
            query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
            val request = RequestBuilder().url(builder.build())
                .header(AUTH_HEADER, "Bearer ${current.token}")
                .method(method, body?.toString()?.toRequestBody("application/json".toMediaType()))
                .build()
            val result = exchange(request) { code, text -> code to text }
            if (result.first == 401 && !retried) {
                retried = true
                mutex.withLock { if (session == current) session = null }
                continue
            }
            if (result.first !in 200..299) throw HttpStatusException(result.first)
            return serverJson.parseToJsonElement(result.second)
        }
    }

    private suspend fun <T> exchange(request: Request, read: (Int, String) -> T): T =
        withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                response.headers[AUTH_HEADER]?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() }?.let { fresh ->
                    if (mutex.tryLock()) {
                        try {
                            session = session?.copy(token = fresh)
                        } finally {
                            mutex.unlock()
                        }
                    }
                }
                read(response.code, response.body.utf8String())
            }
        }

    private fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    private fun page(start: Int, count: Int, sort: String, order: String) = mapOf(
        "_start" to start.toString(),
        "_end" to (start + count).toString(),
        "_sort" to sort,
        "_order" to order,
    )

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

    override suspend fun playlists(): List<ServerPlaylist> =
        get("playlist", query = page(0, 500, "name", "ASC")).objects().map(::playlist)

    override val smartPlaylists: ServerSmartPlaylists = object : ServerSmartPlaylists {
        override suspend fun rules(playlistId: String): JsonObject? =
            (get("playlist", playlistId) as? JsonObject)?.get("rules") as? JsonObject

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
                SmartRuleField.Genre.key -> get("genre", query = page(0, 2000, "name", "ASC"))
                SmartRuleField.Artist.key -> get("artist", query = page(0, 5000, "name", "ASC"))
                SmartRuleField.AlbumArtist.key -> get("artist", query = page(0, 5000, "name", "ASC") + ("role" to "albumartist"))
                SmartRuleField.Album.key -> get("album", query = page(0, 5000, "name", "ASC"))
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
            SubsonicServer.structuredLyrics(serverJson.parseToJsonElement(text))?.let { return it }
        }
        val raw = (get("song", songId) as JsonObject).stringOrNull("lyrics")?.takeIf { it.isNotBlank() } ?: return null
        val lines = if (raw.trimStart().startsWith("[{")) {
            (serverJson.parseToJsonElement(raw) as? JsonArray)?.let { LyricsParser.structured(it) }
        } else {
            LyricsParser.parse(raw)
        }
        return lines?.takeIf { it.any { line -> line.text.isNotEmpty() } }
    }

    override fun songIdOf(uri: String): String? {
        if (account.addresses.none { uri.startsWith("$it/rest/stream?") }) return null
        return uri.toHttpUrlOrNull()?.queryParameter("id")
    }

    override suspend fun song(songId: String): ServerSong? = (get("song", songId) as? JsonObject)?.let(::song)

    override suspend fun isStarred(songId: String): Boolean =
        (get("song", songId) as? JsonObject)?.boolOrNull("starred") == true

    override suspend fun setStarred(songId: String, starred: Boolean) {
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
        subsonicCall("setRating", mapOf("id" to id, "rating" to "${stars.coerceIn(0, 5)}"))
    }

    override suspend fun scrobble(songId: String, submission: Boolean) {
        subsonicCall("scrobble", mapOf("id" to songId, "submission" to "$submission"))
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo =
        SubsonicServer.artistInfo(subsonicCall("getArtistInfo2", mapOf("id" to artistId, "count" to "${SubsonicServer.SIMILAR_ARTISTS}")))

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val similar = SubsonicServer.similarSongs(songId, count, artistOf = { song(it)?.artistId }) { endpoint, query ->
            subsonicCall(endpoint, query)
        }
        if (similar.isNotEmpty()) return similar
        return SubsonicServer.songs(subsonicCall("getRandomSongs", mapOf("size" to "$count")), "randomSongs")
            .filter { it.id != songId }
    }

    override suspend fun transcodedStream(songId: String): String {
        mutex.withLock { session = null }
        return subsonic("stream", login(), mapOf("id" to songId) + SubsonicServer.TRANSCODE)
    }

    private suspend fun subsonicCall(
        endpoint: String,
        extra: Map<String, String>,
        repeated: List<Pair<String, String>> = emptyList(),
    ): JsonObject {
        val request = RequestBuilder()
            .url(subsonic(endpoint, login(), extra + ("f" to "json"), repeated))
            .get()
            .build()
        val (code, text) = exchange(request) { c, t -> c to t }
        if (code !in 200..299) throw HttpStatusException(code)
        val response = (serverJson.parseToJsonElement(text) as? JsonObject)?.objectOrNull("subsonic-response")
        if (response == null) error("navidrome $endpoint: no subsonic-response")
        if (response.stringOrNull("status") != "ok") {
            val err = response.objectOrNull("error")
            throw SubsonicException(err?.intOrNull("code"), err?.stringOrNull("message"))
        }
        return response
    }

    private fun subsonic(
        endpoint: String,
        session: NavidromeSession,
        extra: Map<String, String>,
        repeated: List<Pair<String, String>> = emptyList(),
    ): String {
        val builder = url("rest", endpoint)
        builder.addQueryParameter("u", account.username)
        builder.addQueryParameter("t", session.subsonicToken)
        builder.addQueryParameter("s", session.subsonicSalt)
        builder.addQueryParameter("v", SubsonicServer.API_VERSION)
        builder.addQueryParameter("c", SubsonicServer.CLIENT_NAME)
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        repeated.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    override val keepsPlayQueue: Boolean get() = true

    override suspend fun playQueue(): ServerPlayQueue? = SubsonicServer.playQueue(subsonicCall("getPlayQueue", emptyMap()))

    override suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) {
        subsonicCall("savePlayQueue", mapOf("current" to currentId, "position" to positionMs.toString()), songIds.map { "id" to it })
    }

    override suspend fun downloadFile(songId: String): ServerFile = ServerFile(subsonic("download", login(), mapOf("id" to songId)))

    override suspend fun coverUrl(coverId: String, size: Int): String =
        subsonic("getCoverArt", login(), mapOf("id" to coverId, "size" to size.toString()))

    override suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> {
        val session = login()
        val quality = subsonicQuality(streamKbps())
        return songs.map { song ->
            PlayableItem.LocalMedia(
                uri = subsonic("stream", session, mapOf("id" to song.id) + quality),
                title = song.title,
                artist = song.artist,
                album = song.album,
                thumbnailUrl = song.coverId?.let { subsonic("getCoverArt", session, mapOf("id" to it, "size" to "600")) },
                durationMs = song.durationMs,
                loudnessGainDb = song.gainDb,
                albumGainDb = song.albumGainDb,
                trackPeak = song.trackPeak,
                albumPeak = song.albumPeak,
            )
        }
    }

    private companion object {
        const val AUTH_HEADER = "X-ND-Authorization"

        fun JsonElement.objects(): List<JsonObject> = (this as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

        fun artist(o: JsonObject) = ServerArtist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            albumCount = o.intOrNull("albumCount") ?: 0,
            coverId = o.stringOrNull("id")?.let { "ar-$it" },
        )

        fun album(o: JsonObject): ServerAlbum {
            val id = o.stringOrNull("id").orEmpty()
            return ServerAlbum(
                id = id,
                name = o.stringOrNull("name").orEmpty(),
                artist = o.stringOrNull("albumArtist") ?: o.stringOrNull("artist"),
                artistId = o.stringOrNull("albumArtistId") ?: o.stringOrNull("artistId"),
                year = (o.intOrNull("maxYear") ?: o.intOrNull("minYear"))?.takeIf { it > 0 },
                songCount = o.intOrNull("songCount") ?: 0,
                coverId = "al-$id",
                starred = o.boolOrNull("starred") == true,
                rating = o.intOrNull("rating")?.takeIf { it in 1..5 },
            )
        }

        fun song(o: JsonObject): ServerSong {
            val id = o.stringOrNull("id").orEmpty()
            val albumId = o.stringOrNull("albumId")
            return ServerSong(
                id = id,
                title = o.stringOrNull("title").orEmpty(),
                artist = o.stringOrNull("artist"),
                album = o.stringOrNull("album"),
                albumId = albumId,
                durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
                track = o.intOrNull("trackNumber"),
                disc = o.intOrNull("discNumber"),
                coverId = albumId?.let { "al-$it" } ?: id,
                gainDb = o.doubleOrNull("rgTrackGain")?.takeIf { it != 0.0 },
                albumGainDb = o.doubleOrNull("rgAlbumGain")?.takeIf { it != 0.0 },
                trackPeak = o.doubleOrNull("rgTrackPeak")?.takeIf { it > 0.0 },
                albumPeak = o.doubleOrNull("rgAlbumPeak")?.takeIf { it > 0.0 },
                artistId = o.stringOrNull("artistId"),
                genre = o.stringOrNull("genre"),
                starred = o.boolOrNull("starred") == true,
                rating = o.intOrNull("rating")?.takeIf { it in 1..5 },
                year = o.intOrNull("year")?.takeIf { it > 0 },
                addedAt = o.stringOrNull("createdAt")?.let(::isoMillis),
            )
        }

        fun playlist(o: JsonObject) = ServerPlaylist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            songCount = o.intOrNull("songCount") ?: 0,
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            smart = o["rules"] is JsonObject,
            coverId = o.stringOrNull("id")?.let { "pl-$it" },
        )
    }
}
