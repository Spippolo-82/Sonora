package io.ymusic.ui.server

import io.sonora.core.model.LyricLine
import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import kmphttp.HttpStatusException
import kmphttp.HttpUrlBuilder
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okio.use
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.math.roundToInt

private data class PlexSession(val token: String, val sectionId: String)

/**
 * A Plex Media Server's music library: the plex.tv account signs in for a token (a two-factor code goes after
 * the password), the server address the user gives serves the first music library. Streams are the original
 * files, which the local engine plays directly.
 */
class PlexServer(
    override val account: ServerAccount,
    private val http: KmpHttpClient = serverHttp,
    private val clientId: suspend () -> String,
) : MusicServer {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var session: PlexSession? = null

    /** Track id → the file part's path, learned from every listing so a queue needs no extra lookup. */
    private val parts = HashMap<String, String>()

    override val albumSorts: List<AlbumSort> =
        listOf(AlbumSort.Recent, AlbumSort.Name, AlbumSort.Artist, AlbumSort.Year, AlbumSort.Random, AlbumSort.MostPlayed)

    override suspend fun signIn() {
        login()
    }

    private suspend fun login(): PlexSession = mutex.withLock { session ?: authenticate().also { session = it } }

    private suspend fun authenticate(): PlexSession {
        val body = "login=${formEncode(account.username)}&password=${formEncode(account.password)}"
        val request = RequestBuilder().url(PLEX_SIGN_IN)
            .plexHeaders(clientId(), null)
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 401 || code == 422) throw ServerAuthException()
        if (code !in 200..299) throw HttpStatusException(code)
        val token = (serverJson.parseToJsonElement(text) as? JsonObject)?.stringOrNull("authToken")
            ?: error("plex sign-in: no authToken")
        val sections = fetch(url("library", "sections"), token)?.container()?.objects("Directory").orEmpty()
        val music = sections.firstOrNull { it.stringOrNull("type") == "artist" }
            ?: error("plex: the server has no music library")
        return PlexSession(token, music.stringOrNull("key") ?: error("plex: music library without key"))
    }

    private fun RequestBuilder.plexHeaders(clientId: String, token: String?): RequestBuilder = apply {
        header("Accept", "application/json")
        header("X-Plex-Client-Identifier", clientId)
        header("X-Plex-Product", PRODUCT)
        header("X-Plex-Version", VERSION)
        header("X-Plex-Platform", "Android")
        if (token != null) header("X-Plex-Token", token)
    }

    private fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    /** GET with [token]; a 404 is null. */
    private suspend fun fetch(builder: HttpUrlBuilder, token: String, method: String = "GET"): JsonObject? {
        val request = RequestBuilder().url(builder.build())
            .plexHeaders(clientId(), token)
            .method(method, if (method == "PUT" || method == "POST") "".toRequestBody("text/plain".toMediaType()) else null)
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 401) throw ServerAuthException()
        if (code == 404) return null
        if (code !in 200..299) throw HttpStatusException(code)
        if (text.isBlank()) return null
        return serverJson.parseToJsonElement(text) as? JsonObject
    }

    /** [path] under the server (`{section}` stands for the music library's id), with [query]. */
    private suspend fun get(path: String, query: Map<String, String?> = emptyMap(), method: String = "GET"): JsonObject? {
        val current = login()
        val builder = url(*path.trim('/').split('/').map { if (it == SECTION) current.sectionId else it }.toTypedArray())
        query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
        return fetch(builder, current.token, method)
    }

    private suspend fun metadata(path: String, query: Map<String, String?> = emptyMap()): List<JsonObject> =
        get(path, query)?.container()?.objects("Metadata").orEmpty()

    private fun page(start: Int, count: Int) =
        mapOf("X-Plex-Container-Start" to "$start", "X-Plex-Container-Size" to "$count")

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val order = when (sort) {
            AlbumSort.Recent, AlbumSort.Starred -> "addedAt:desc"
            AlbumSort.Name -> "titleSort"
            AlbumSort.Artist -> "artist.titleSort,titleSort"
            AlbumSort.Year -> "year:desc,titleSort"
            AlbumSort.Random -> "random"
            AlbumSort.MostPlayed -> "viewCount:desc"
        }
        return metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_ALBUM, "sort" to order) + page(start, count))
            .map(::album)
    }

    override suspend fun artists(): List<ServerArtist> =
        metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_ARTIST, "sort" to "titleSort")).map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> =
        metadata("library/metadata/$artistId/children").filter { it.stringOrNull("type") == "album" }.map(::album)

    override suspend fun albumSongs(albumId: String): List<ServerSong> =
        metadata("library/metadata/$albumId/children").map(::song)

    override suspend fun playlists(): List<ServerPlaylist> =
        metadata("playlists", mapOf("playlistType" to "audio")).map { o ->
            ServerPlaylist(
                id = o.stringOrNull("ratingKey").orEmpty(),
                name = o.stringOrNull("title").orEmpty(),
                songCount = o.intOrNull("leafCount") ?: 0,
                durationMs = o.longOrNull("duration"),
            )
        }

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        metadata("playlists/$playlistId/items").filter { it.stringOrNull("type") == "track" }.map(::song)

    /** A playlist item uri: `server://{machine}/…/library/metadata/{ids}`. */
    private suspend fun itemsUri(songIds: List<String>): String {
        val machine = get("identity")?.container()?.stringOrNull("machineIdentifier") ?: error("plex identity: no machineIdentifier")
        return "server://$machine/com.plexapp.plugins.library/library/metadata/${songIds.joinToString(",")}"
    }

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist {
        val query = mapOf("type" to "audio", "title" to name, "smart" to "0", "uri" to if (songIds.isEmpty()) null else itemsUri(songIds))
        val created = get("playlists", query, method = "POST")?.container()?.objects("Metadata")?.firstOrNull()
        val id = created?.stringOrNull("ratingKey") ?: error("plex createPlaylist: no ratingKey")
        return ServerPlaylist(id, name, songIds.size, null)
    }

    override suspend fun renamePlaylist(playlistId: String, name: String) {
        get("playlists/$playlistId", mapOf("title" to name), method = "PUT")
    }

    override suspend fun deletePlaylist(playlistId: String) {
        get("playlists/$playlistId", method = "DELETE")
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        get("playlists/$playlistId/items", mapOf("uri" to itemsUri(songIds)), method = "PUT")
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        val entries = metadata("playlists/$playlistId/items").filter { it.stringOrNull("type") == "track" }
        positions.mapNotNull { entries.getOrNull(it)?.stringOrNull("playlistItemID") }.forEach { entry ->
            get("playlists/$playlistId/items/$entry", method = "DELETE")
        }
    }

    override suspend fun search(text: String): ServerSearchResults {
        val hubs = get("hubs/search", mapOf("query" to text, "limit" to "30", "sectionId" to login().sectionId))
            ?.container()?.objects("Hub").orEmpty()
        fun hub(type: String) = hubs.firstOrNull { it.stringOrNull("type") == type }?.objects("Metadata").orEmpty()
        return ServerSearchResults(
            songs = hub("track").map(::song),
            albums = hub("album").map(::album),
            artists = hub("artist").map(::artist),
        )
    }

    /** Plex keeps lyrics as a stream of the track only with a Plex Pass; LRCLIB covers them instead. */
    override suspend fun lyrics(songId: String): List<LyricLine>? = null

    override fun songIdOf(uri: String): String? {
        if (account.addresses.none { uri.startsWith("$it/library/parts/") }) return null
        return uri.toHttpUrlOrNull()?.queryParameter(SONG_ID)
    }

    override suspend fun song(songId: String): ServerSong? = metadata("library/metadata/$songId").firstOrNull()?.let(::song)

    override val ratesItems: Boolean get() = true

    override suspend fun rating(kind: RatedKind, id: String): Int? =
        metadata("library/metadata/$id").firstOrNull()?.let(::plexStars)

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) {
        val plex = stars.coerceIn(0, 5).let { if (it == 0) -1 else it * 2 }
        get(":/rate", mapOf("key" to id, "identifier" to LIBRARY_ID, "rating" to "$plex"), method = "PUT")
    }

    override suspend fun isStarred(songId: String): Boolean =
        (metadata("library/metadata/$songId").firstOrNull()?.doubleOrNull("userRating") ?: 0.0) >= LOVED

    override suspend fun setStarred(songId: String, starred: Boolean) {
        get(
            ":/rate",
            mapOf("key" to songId, "identifier" to LIBRARY_ID, "rating" to if (starred) "10" else "-1"),
            method = "PUT",
        )
    }

    override suspend fun scrobble(songId: String, submission: Boolean) {
        if (submission) {
            get(":/scrobble", mapOf("key" to songId, "identifier" to LIBRARY_ID))
        } else {
            get(
                ":/timeline",
                mapOf("ratingKey" to songId, "key" to "/library/metadata/$songId", "state" to "playing", "time" to "0"),
            )
        }
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo {
        val item = metadata("library/metadata/$artistId").firstOrNull()
        return ArtistInfo(
            biography = item?.stringOrNull("summary")?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = item?.stringOrNull("thumb")?.let { coverUrl(it, 600) },
            similar = emptyList(),
        )
    }

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val nearest = metadata("library/metadata/$songId/nearest", mapOf("limit" to "$count")).map(::song).filter { it.id != songId }
        if (nearest.isNotEmpty()) return nearest
        return metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_TRACK, "sort" to "random") + page(0, count))
            .map(::song).filter { it.id != songId }
    }

    override suspend fun coverUrl(coverId: String, size: Int): String {
        val current = login()
        return url("photo", ":", "transcode")
            .addQueryParameter("width", "$size")
            .addQueryParameter("height", "$size")
            .addQueryParameter("minSize", "1")
            .addQueryParameter("url", coverId)
            .addQueryParameter("X-Plex-Token", current.token)
            .build().toString()
    }

    private suspend fun partOf(songId: String): String = parts[songId]
        ?: metadata("library/metadata/$songId").firstOrNull()?.let { partKey(it) }?.also { parts[songId] = it }
        ?: error("plex: track $songId has no file")

    private suspend fun fileUrl(songId: String, download: Boolean): String {
        val current = login()
        val builder = requireNotNull("$base${partOf(songId)}".toHttpUrlOrNull()) { "plex: bad part path" }.newBuilder()
        if (download) builder.addQueryParameter("download", "1")
        return builder
            .addQueryParameter(SONG_ID, songId)
            .addQueryParameter("X-Plex-Token", current.token)
            .build().toString()
    }

    override suspend fun downloadFile(songId: String): ServerFile {
        val url = fileUrl(songId, download = true)
        return ServerFile(url, partOf(songId).substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() })
    }

    override suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> = songs.map { song ->
        PlayableItem.LocalMedia(
            uri = fileUrl(song.id, download = false),
            title = song.title,
            artist = song.artist,
            album = song.album,
            thumbnailUrl = song.coverId?.let { coverUrl(it, 600) },
            durationMs = song.durationMs,
            loudnessGainDb = song.gainDb,
            albumGainDb = song.albumGainDb,
            trackPeak = song.trackPeak,
            albumPeak = song.albumPeak,
        )
    }

    private fun artist(o: JsonObject) = ServerArtist(
        id = o.stringOrNull("ratingKey").orEmpty(),
        name = o.stringOrNull("title").orEmpty(),
        albumCount = o.intOrNull("childCount"),
        coverId = o.stringOrNull("thumb"),
    )

    private fun album(o: JsonObject) = ServerAlbum(
        id = o.stringOrNull("ratingKey").orEmpty(),
        name = o.stringOrNull("title").orEmpty(),
        artist = o.stringOrNull("parentTitle"),
        artistId = o.stringOrNull("parentRatingKey"),
        year = o.intOrNull("year")?.takeIf { it > 0 },
        songCount = o.intOrNull("leafCount") ?: 0,
        coverId = o.stringOrNull("thumb"),
        starred = (o.doubleOrNull("userRating") ?: 0.0) >= LOVED,
        rating = plexStars(o),
    )

    private fun song(o: JsonObject): ServerSong {
        val id = o.stringOrNull("ratingKey").orEmpty()
        partKey(o)?.let { parts[id] = it }
        return ServerSong(
            id = id,
            title = o.stringOrNull("title").orEmpty(),
            artist = o.stringOrNull("originalTitle") ?: o.stringOrNull("grandparentTitle"),
            album = o.stringOrNull("parentTitle"),
            albumId = o.stringOrNull("parentRatingKey"),
            durationMs = o.longOrNull("duration"),
            track = o.intOrNull("index"),
            disc = o.intOrNull("parentIndex"),
            year = o.intOrNull("parentYear")?.takeIf { it > 0 } ?: o.intOrNull("year")?.takeIf { it > 0 },
            addedAt = o.longOrNull("addedAt")?.let { it * 1000 },
            coverId = o.stringOrNull("parentThumb") ?: o.stringOrNull("thumb"),
            artistId = o.stringOrNull("grandparentRatingKey"),
            starred = (o.doubleOrNull("userRating") ?: 0.0) >= LOVED,
            rating = plexStars(o),
        )
    }

    private fun plexStars(o: JsonObject): Int? = o.doubleOrNull("userRating")?.let { (it / 2).roundToInt() }?.takeIf { it in 1..5 }

    private companion object {
        const val PLEX_SIGN_IN = "https://plex.tv/api/v2/users/signin"
        const val PRODUCT = "Sonora"
        const val VERSION = "1.0"
        const val SECTION = "{section}"
        const val SONG_ID = "sonoraTrack"
        const val LIBRARY_ID = "com.plexapp.plugins.library"
        const val TYPE_ARTIST = "8"
        const val TYPE_ALBUM = "9"
        const val TYPE_TRACK = "10"
        const val LOVED = 10.0

        fun JsonObject.container(): JsonObject? = objectOrNull("MediaContainer")

        fun partKey(o: JsonObject): String? =
            o.objects("Media").firstOrNull()?.objects("Part")?.firstOrNull()?.stringOrNull("key")

        /** application/x-www-form-urlencoded: everything but the unreserved ASCII set is %-escaped as UTF-8. */
        fun formEncode(value: String): String = buildString {
            for (b in value.encodeToByteArray()) {
                val c = (b.toInt() and 0xff).toChar()
                if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
                    append(c)
                } else {
                    append('%').append("0123456789ABCDEF"[(b.toInt() shr 4) and 0xf]).append("0123456789ABCDEF"[b.toInt() and 0xf])
                }
            }
        }
    }
}
