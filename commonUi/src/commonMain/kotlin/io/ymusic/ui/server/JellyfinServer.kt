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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.use
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

private data class JellyfinSession(val token: String, val userId: String, val deviceId: String)

/**
 * Jellyfin's REST API, which Emby shares: `AuthenticateByName` for a token, `/Users/{id}/Items` for the library,
 * `/Audio/{id}/universal` for streams the server transcodes only when the device can't play the file.
 */
class JellyfinServer(
    override val account: ServerAccount,
    private val http: KmpHttpClient = serverHttp,
    private val deviceId: suspend () -> String,
    private val streamKbps: () -> Int = { 0 },
) : MusicServer {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var session: JellyfinSession? = null

    override val albumSorts: List<AlbumSort> = AlbumSort.entries

    override suspend fun signIn() {
        login()
    }

    private suspend fun login(): JellyfinSession = mutex.withLock { session ?: authenticate().also { session = it } }

    private fun authHeader(deviceId: String, token: String?): String = buildString {
        append("MediaBrowser Client=\"$CLIENT\", Device=\"Android\", DeviceId=\"$deviceId\", Version=\"$VERSION\"")
        if (token != null) append(", Token=\"$token\"")
    }

    private suspend fun authenticate(): JellyfinSession {
        val device = deviceId()
        val body = buildJsonObject {
            put("Username", account.username)
            put("Pw", account.password)
        }.toString()
        val request = RequestBuilder().url(url("Users", "AuthenticateByName").build())
            .header("Authorization", authHeader(device, null))
            .header("X-Emby-Authorization", authHeader(device, null))
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
        if (code == 401 || code == 403) throw ServerAuthException()
        if (code !in 200..299) throw HttpStatusException(code)
        val json = serverJson.parseToJsonElement(text) as JsonObject
        return JellyfinSession(
            token = json.stringOrNull("AccessToken") ?: error("jellyfin login: no AccessToken"),
            userId = json.objectOrNull("User")?.stringOrNull("Id") ?: error("jellyfin login: no user id"),
            deviceId = device,
        )
    }

    private fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    /** GET [segments] (`{user}` stands for the signed-in user's id); a 404 is null. Signs in again once on a 401. */
    private suspend fun get(vararg segments: String, query: Map<String, String?> = emptyMap()): JsonObject? {
        var retried = false
        while (true) {
            val current = login()
            val builder = url(*segments.map { if (it == USER) current.userId else it }.toTypedArray())
            query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
            val request = RequestBuilder().url(builder.build())
                .header("Authorization", authHeader(current.deviceId, current.token))
                .header("X-Emby-Authorization", authHeader(current.deviceId, current.token))
                .header("X-Emby-Token", current.token)
                .get()
                .build()
            val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
            if (code == 401 && !retried) {
                retried = true
                mutex.withLock { if (session == current) session = null }
                continue
            }
            if (code == 404) return null
            if (code !in 200..299) throw HttpStatusException(code)
            return serverJson.parseToJsonElement(text) as? JsonObject
        }
    }

    /** A [method] call with an optional JSON [body]; its JSON answer, if any. Signs in again once on a 401. */
    private suspend fun send(
        method: String,
        vararg segments: String,
        query: Map<String, String?> = emptyMap(),
        body: String? = null,
    ): JsonObject? {
        var retried = false
        while (true) {
            val current = login()
            val builder = url(*segments.map { if (it == USER) current.userId else it }.toTypedArray())
            query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
            val request = RequestBuilder().url(builder.build())
                .header("Authorization", authHeader(current.deviceId, current.token))
                .header("X-Emby-Authorization", authHeader(current.deviceId, current.token))
                .header("X-Emby-Token", current.token)
                .method(method, if (method == "POST") (body ?: "").toRequestBody("application/json".toMediaType()) else null)
                .build()
            val (code, text) = withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
            if (code == 401 && !retried) {
                retried = true
                mutex.withLock { if (session == current) session = null }
                continue
            }
            if (code !in 200..299) throw HttpStatusException(code)
            return text.takeIf { it.isNotBlank() }?.let { serverJson.parseToJsonElement(it) as? JsonObject }
        }
    }

    private suspend fun items(query: Map<String, String?>): List<JsonObject> =
        get("Users", USER, "Items", query = mapOf("Recursive" to "true", "Fields" to FIELDS) + query)?.objects("Items").orEmpty()

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val (sortBy, order) = when (sort) {
            AlbumSort.Recent -> "DateCreated,SortName" to "Descending"
            AlbumSort.Name -> "SortName" to "Ascending"
            AlbumSort.Artist -> "AlbumArtist,SortName" to "Ascending"
            AlbumSort.Year -> "ProductionYear,SortName" to "Descending"
            AlbumSort.Random -> "Random" to "Ascending"
            AlbumSort.MostPlayed -> "PlayCount,SortName" to "Descending"
            AlbumSort.Starred -> "SortName" to "Ascending"
        }
        return items(
            mapOf(
                "IncludeItemTypes" to "MusicAlbum",
                "SortBy" to sortBy,
                "SortOrder" to order,
                "StartIndex" to start.toString(),
                "Limit" to count.toString(),
                "Filters" to if (sort == AlbumSort.Starred) "IsFavorite" else null,
            ),
        ).map(::album)
    }

    override suspend fun artists(): List<ServerArtist> =
        get("Artists", "AlbumArtists", query = mapOf("UserId" to login().userId, "SortBy" to "SortName"))
            ?.objects("Items").orEmpty().map(::artist)

    override val starsArtists: Boolean get() = true

    override suspend fun starredArtists(): List<ServerArtist> =
        get("Artists", query = mapOf("UserId" to login().userId, "SortBy" to "SortName", "IsFavorite" to "true"))
            ?.objects("Items").orEmpty().map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> = items(
        mapOf("IncludeItemTypes" to "MusicAlbum", "AlbumArtistIds" to artistId, "SortBy" to "ProductionYear,SortName"),
    ).map(::album)

    override suspend fun albumSongs(albumId: String): List<ServerSong> = items(
        mapOf("ParentId" to albumId, "IncludeItemTypes" to "Audio", "SortBy" to "ParentIndexNumber,IndexNumber,SortName"),
    ).map(::song)

    override suspend fun playlists(): List<ServerPlaylist> =
        items(mapOf("IncludeItemTypes" to "Playlist", "SortBy" to "SortName"))
            .filter { it.stringOrNull("MediaType") != "Video" }
            .map(::playlist)

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        get("Playlists", playlistId, "Items", query = mapOf("UserId" to login().userId, "Fields" to FIELDS))
            ?.objects("Items").orEmpty().filter { it.stringOrNull("Type") == "Audio" }.map(::song)

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist {
        val body = buildJsonObject {
            put("Name", name)
            put("UserId", login().userId)
            put("MediaType", "Audio")
            put("Ids", JsonArray(songIds.map(::JsonPrimitive)))
        }.toString()
        val id = send("POST", "Playlists", body = body)?.stringOrNull("Id") ?: error("jellyfin createPlaylist: no Id")
        return ServerPlaylist(id, name, songIds.size, null)
    }

    /** Jellyfin 10.9's playlist update; older servers answer an HTTP error. */
    override suspend fun renamePlaylist(playlistId: String, name: String) {
        send("POST", "Playlists", playlistId, body = buildJsonObject { put("Name", name) }.toString())
    }

    override suspend fun deletePlaylist(playlistId: String) {
        send("DELETE", "Items", playlistId)
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        send("POST", "Playlists", playlistId, "Items", query = mapOf("Ids" to songIds.joinToString(","), "UserId" to login().userId))
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        val entries = get("Playlists", playlistId, "Items", query = mapOf("UserId" to login().userId))
            ?.objects("Items").orEmpty().filter { it.stringOrNull("Type") == "Audio" }
        val ids = positions.mapNotNull { entries.getOrNull(it)?.stringOrNull("PlaylistItemId") }
        if (ids.isNotEmpty()) send("DELETE", "Playlists", playlistId, "Items", query = mapOf("EntryIds" to ids.joinToString(",")))
    }

    override suspend fun search(text: String): ServerSearchResults = ServerSearchResults(
        songs = items(mapOf("SearchTerm" to text, "IncludeItemTypes" to "Audio", "Limit" to "50")).map(::song),
        albums = items(mapOf("SearchTerm" to text, "IncludeItemTypes" to "MusicAlbum", "Limit" to "30")).map(::album),
        artists = get("Artists", query = mapOf("SearchTerm" to text, "UserId" to login().userId, "Limit" to "30"))
            ?.objects("Items").orEmpty().map(::artist),
    )

    /** Jellyfin 10.9's `/Audio/{id}/Lyrics`; servers without it (older Jellyfin, Emby) answer 404 → null. */
    override suspend fun lyrics(songId: String): List<LyricLine>? {
        val json = get("Audio", songId, "Lyrics") ?: return null
        val synced = json.objectOrNull("Metadata")?.boolOrNull("IsSynced") == true
        val lines = json.objects("Lyrics").map { line ->
            LyricLine(
                timeMs = if (synced) line.longOrNull("Start")?.let { it / TICKS_PER_MS } else null,
                text = line.stringOrNull("Text").orEmpty().trim(),
            )
        }
        val usable = if (synced && lines.any { it.timeMs == null }) lines.map { it.copy(timeMs = null) } else lines
        return usable.takeIf { it.any { line -> line.text.isNotEmpty() } }
    }

    override fun songIdOf(uri: String): String? {
        val prefix = account.addresses.map { "$it/Audio/" }.firstOrNull { uri.startsWith(it) } ?: return null
        return uri.removePrefix(prefix).substringBefore('/').takeIf { it.isNotEmpty() }
    }

    override suspend fun song(songId: String): ServerSong? = get("Users", USER, "Items", songId)?.let(::song)

    override suspend fun isStarred(songId: String): Boolean =
        get("Users", USER, "Items", songId)?.objectOrNull("UserData")?.boolOrNull("IsFavorite") == true

    override suspend fun setStarred(songId: String, starred: Boolean) {
        send(if (starred) "POST" else "DELETE", "Users", USER, "FavoriteItems", songId)
    }

    override suspend fun isArtistStarred(artistId: String): Boolean = isStarred(artistId)

    override suspend fun setArtistStarred(artistId: String, starred: Boolean) = setStarred(artistId, starred)

    override val starsAlbums: Boolean get() = true

    override suspend fun isAlbumStarred(albumId: String): Boolean = isStarred(albumId)

    override suspend fun setAlbumStarred(albumId: String, starred: Boolean) = setStarred(albumId, starred)

    /** Jellyfin keeps no "now playing" without a playback session, so only a finished play is reported. */
    override suspend fun scrobble(songId: String, submission: Boolean) {
        if (submission) send("POST", "Users", USER, "PlayedItems", songId)
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo {
        val item = get("Users", USER, "Items", artistId)
        val similar = get("Artists", artistId, "Similar", query = mapOf("UserId" to login().userId, "Limit" to "12"))
            ?.objects("Items").orEmpty().map(::artist)
        return ArtistInfo(
            biography = plainBiography(item?.stringOrNull("Overview")),
            imageUrl = item?.takeIf { it.hasPrimaryImage() }?.let { coverUrl(artistId, 600) },
            similar = similar,
        )
    }

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val mix = get("Items", songId, "InstantMix", query = mapOf("UserId" to login().userId, "Limit" to "${count + 1}", "Fields" to FIELDS))
            ?.objects("Items").orEmpty().map(::song).filter { it.id != songId }.take(count)
        if (mix.isNotEmpty()) return mix
        return items(mapOf("IncludeItemTypes" to "Audio", "SortBy" to "Random", "Limit" to "$count")).map(::song).filter { it.id != songId }
    }

    override suspend fun coverUrl(coverId: String, size: Int): String {
        val current = login()
        return url("Items", coverId, "Images", "Primary")
            .addQueryParameter("maxHeight", size.toString())
            .addQueryParameter("quality", "90")
            .addQueryParameter("api_key", current.token)
            .build().toString()
    }

    override suspend fun downloadFile(songId: String): ServerFile =
        ServerFile(url("Items", songId, "Download").addQueryParameter("api_key", login().token).build().toString())

    override suspend fun transcodedStream(songId: String): String {
        val current = login()
        return url("Audio", songId, "universal")
            .addQueryParameter("UserId", current.userId)
            .addQueryParameter("DeviceId", current.deviceId)
            .addQueryParameter("api_key", current.token)
            .addQueryParameter("Container", "mp3")
            .addQueryParameter("TranscodingContainer", "mp3")
            .addQueryParameter("TranscodingProtocol", "http")
            .addQueryParameter("AudioCodec", "mp3")
            .addQueryParameter("MaxStreamingBitrate", "320000")
            .build().toString()
    }

    override suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> {
        val current = login()
        val kbps = streamKbps()
        return songs.map { song ->
            val stream = url("Audio", song.id, "universal")
                .addQueryParameter("UserId", current.userId)
                .addQueryParameter("DeviceId", current.deviceId)
                .addQueryParameter("api_key", current.token)
                .addQueryParameter("Container", "opus,webm|opus,mp3,aac,m4a|aac,m4b|aac,flac,webma,wav,ogg")
                .addQueryParameter("TranscodingContainer", "mp4")
                .addQueryParameter("TranscodingProtocol", "http")
                .addQueryParameter("AudioCodec", "aac")
                .addQueryParameter("MaxStreamingBitrate", if (kbps > 0) "${kbps * 1000}" else "320000000")
                .build().toString()
            PlayableItem.LocalMedia(
                uri = stream,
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
    }

    private companion object {
        const val CLIENT = "Sonora"
        const val VERSION = "1.0"
        const val USER = "{user}"
        const val TICKS_PER_MS = 10_000L
        const val FIELDS = "ChildCount,ProductionYear,PrimaryImageAspectRatio,DateCreated"

        fun JsonObject.hasPrimaryImage(): Boolean = objectOrNull("ImageTags")?.stringOrNull("Primary") != null

        fun artist(o: JsonObject): ServerArtist {
            val id = o.stringOrNull("Id").orEmpty()
            return ServerArtist(
                id = id,
                name = o.stringOrNull("Name").orEmpty(),
                albumCount = o.intOrNull("AlbumCount"),
                coverId = id.takeIf { o.hasPrimaryImage() },
            )
        }

        fun album(o: JsonObject): ServerAlbum {
            val id = o.stringOrNull("Id").orEmpty()
            val artist = (o["AlbumArtists"] as? JsonArray)?.filterIsInstance<JsonObject>()?.firstOrNull()
            return ServerAlbum(
                id = id,
                name = o.stringOrNull("Name").orEmpty(),
                artist = o.stringOrNull("AlbumArtist") ?: artist?.stringOrNull("Name"),
                artistId = artist?.stringOrNull("Id"),
                year = o.intOrNull("ProductionYear")?.takeIf { it > 0 },
                songCount = o.intOrNull("ChildCount") ?: o.intOrNull("SongCount") ?: 0,
                coverId = id.takeIf { o.hasPrimaryImage() },
                starred = o.objectOrNull("UserData")?.boolOrNull("IsFavorite") == true,
            )
        }

        fun song(o: JsonObject): ServerSong {
            val id = o.stringOrNull("Id").orEmpty()
            val albumId = o.stringOrNull("AlbumId")
            val artists = (o["Artists"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }
            return ServerSong(
                id = id,
                title = o.stringOrNull("Name").orEmpty(),
                artist = artists?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: o.stringOrNull("AlbumArtist"),
                album = o.stringOrNull("Album"),
                albumId = albumId,
                durationMs = o.longOrNull("RunTimeTicks")?.let { it / TICKS_PER_MS },
                gainDb = o.doubleOrNull("NormalizationGain"),
                artistId = ((o["ArtistItems"] as? JsonArray)?.firstOrNull() as? JsonObject)?.stringOrNull("Id")
                    ?: ((o["AlbumArtists"] as? JsonArray)?.firstOrNull() as? JsonObject)?.stringOrNull("Id"),
                track = o.intOrNull("IndexNumber"),
                disc = o.intOrNull("ParentIndexNumber"),
                year = o.intOrNull("ProductionYear")?.takeIf { it > 0 },
                addedAt = o.stringOrNull("DateCreated")?.let(::isoMillis),
                coverId = when {
                    albumId != null && o.stringOrNull("AlbumPrimaryImageTag") != null -> albumId
                    o.hasPrimaryImage() -> id
                    else -> null
                },
                starred = o.objectOrNull("UserData")?.boolOrNull("IsFavorite") == true,
            )
        }

        fun playlist(o: JsonObject) = ServerPlaylist(
            id = o.stringOrNull("Id").orEmpty(),
            name = o.stringOrNull("Name").orEmpty(),
            songCount = o.intOrNull("ChildCount") ?: 0,
            durationMs = o.longOrNull("RunTimeTicks")?.let { it / TICKS_PER_MS },
        )
    }
}
