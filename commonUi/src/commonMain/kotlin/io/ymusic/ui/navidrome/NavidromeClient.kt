package io.ymusic.ui.navidrome

import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.lyrics.LyricLine
import io.ymusic.ui.lyrics.LyricsParser
import kmphttp.HttpStatusException
import kmphttp.HttpUrlBuilder
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.Request
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.create
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.use
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.Duration.Companion.seconds

/** A Navidrome server the user signed in to. [password] is kept so an expired session signs in again. */
data class NavidromeAccount(val baseUrl: String, val username: String, val password: String)

/** Where the signed-in account is kept; the Navidrome section writes it, lyrics read it. */
internal object NavidromeSettings {
    const val URL = "navidrome.url"
    const val USER = "navidrome.user"
    const val PASSWORD = "navidrome.password"

    fun account(settings: SettingsStore): NavidromeAccount? {
        val url = settings.string(URL, "").value
        val user = settings.string(USER, "").value
        if (url.isEmpty() || user.isEmpty()) return null
        return NavidromeAccount(url, user, settings.string(PASSWORD, "").value)
    }
}

/** What `/auth/login` hands back: the native API's JWT and the Subsonic token pair streaming and cover art use. */
data class NavidromeSession(val token: String, val subsonicSalt: String, val subsonicToken: String)

data class NdArtist(val id: String, val name: String, val albumCount: Int, val songCount: Int)

data class NdAlbum(
    val id: String,
    val name: String,
    val artist: String?,
    val artistId: String?,
    val year: Int?,
    val songCount: Int,
)

data class NdSong(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: String?,
    val durationMs: Long?,
    val track: Int?,
    val disc: Int?,
    val lyrics: String?,
)

data class NdPlaylist(val id: String, val name: String, val songCount: Int, val durationMs: Long?)

enum class NdAlbumSort(val sort: String, val order: String) {
    Recent("recently_added", "DESC"),
    Name("name", "ASC"),
    Artist("artist", "ASC"),
    Year("max_year", "DESC"),
    Random("random", "ASC"),
    MostPlayed("play_count", "DESC"),
    Starred("starred_at", "DESC"),
}

/** Wrong user or password: the one sign-in failure the screen explains in words. */
class NavidromeAuthException : Exception("navidrome: bad credentials")

/**
 * Navidrome's native REST API (`/auth/login` + `/api/…`, the API its own web UI uses): JWT in
 * `X-ND-Authorization`, rotated by the server on every response. Streams and cover art go through the
 * Subsonic endpoints, which the native API has no equivalent for, signed with the login's Subsonic token.
 */
class NavidromeClient(
    val account: NavidromeAccount,
    private val http: KmpHttpClient = sharedClient,
) {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var session: NavidromeSession? = null

    suspend fun login(): NavidromeSession = mutex.withLock { session ?: signIn().also { session = it } }

    private suspend fun signIn(): NavidromeSession {
        val body = buildJsonObject {
            put("username", account.username)
            put("password", account.password)
        }.toString()
        val request = RequestBuilder().url(url("auth", "login").build())
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val json = exchange(request) { code, text ->
            when {
                code == 401 || code == 403 -> throw NavidromeAuthException()
                code !in 200..299 -> throw HttpStatusException(code)
                else -> parse(text) as JsonObject
            }
        }
        return NavidromeSession(
            token = json.stringOrNull("token") ?: error("navidrome login: no token"),
            subsonicSalt = json.stringOrNull("subsonicSalt") ?: error("navidrome login: no subsonicSalt"),
            subsonicToken = json.stringOrNull("subsonicToken") ?: error("navidrome login: no subsonicToken"),
        )
    }

    private suspend fun get(vararg path: String, query: Map<String, String?> = emptyMap()): JsonElement {
        var retried = false
        while (true) {
            val current = login()
            val builder = url("api", *path)
            query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
            val request = RequestBuilder().url(builder.build())
                .header(AUTH_HEADER, "Bearer ${current.token}")
                .get()
                .build()
            val result = exchange(request) { code, text -> code to text }
            if (result.first == 401 && !retried) {
                retried = true
                mutex.withLock { if (session == current) session = null }
                continue
            }
            if (result.first !in 200..299) throw HttpStatusException(result.first)
            return parse(result.second)
        }
    }

    private suspend fun <T> exchange(request: Request, read: (Int, String) -> T): T =
        withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                response.headers[AUTH_HEADER]?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() }?.let { fresh ->
                    mutex.tryLockAndRun { session = session?.copy(token = fresh) }
                }
                read(response.code, response.body.utf8String())
            }
        }

    private inline fun Mutex.tryLockAndRun(block: () -> Unit) {
        if (tryLock()) {
            try {
                block()
            } finally {
                unlock()
            }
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

    suspend fun albums(sort: NdAlbumSort, start: Int = 0, count: Int = PAGE): List<NdAlbum> =
        get("album", query = page(start, count, sort.sort, sort.order)).objects().map(::album)

    suspend fun searchAlbums(text: String, count: Int = 30): List<NdAlbum> =
        get("album", query = page(0, count, "name", "ASC") + ("name" to text)).objects().map(::album)

    suspend fun artistAlbums(artistId: String): List<NdAlbum> =
        get("album", query = page(0, 500, "max_year", "ASC") + ("artist_id" to artistId)).objects().map(::album)

    suspend fun artists(start: Int = 0, count: Int = PAGE): List<NdArtist> =
        get("artist", query = page(start, count, "name", "ASC")).objects().map(::artist)

    suspend fun searchArtists(text: String, count: Int = 30): List<NdArtist> =
        get("artist", query = page(0, count, "name", "ASC") + ("name" to text)).objects().map(::artist)

    suspend fun albumSongs(albumId: String): List<NdSong> =
        get("song", query = page(0, 1000, "album", "ASC") + ("album_id" to albumId)).objects().map(::song)

    suspend fun searchSongs(text: String, count: Int = 50): List<NdSong> =
        get("song", query = page(0, count, "title", "ASC") + ("title" to text)).objects().map(::song)

    suspend fun playlists(): List<NdPlaylist> =
        get("playlist", query = page(0, 500, "name", "ASC")).objects().map(::playlist)

    suspend fun playlistSongs(playlistId: String): List<NdSong> =
        get("playlist", playlistId, "tracks", query = page(0, 5000, "id", "ASC")).objects().map { json ->
            song(json).let { s -> json.stringOrNull("mediaFileId")?.let { s.copy(id = it) } ?: s }
        }

    suspend fun song(id: String): NdSong = song(get("song", id) as JsonObject)

    /**
     * The song's lyrics: OpenSubsonic `getLyricsBySongId` (synced when the server has them), else the native API's
     * `lyrics` field for servers without it. Null when the song has none.
     */
    suspend fun lyrics(songId: String): List<LyricLine>? {
        val request = RequestBuilder()
            .url(subsonic("getLyricsBySongId", login(), mapOf("id" to songId, "f" to "json")))
            .get()
            .build()
        val (code, text) = exchange(request) { c, t -> c to t }
        if (code in 200..299) {
            val response = (parse(text) as? JsonObject)?.objectOrNull("subsonic-response")
            if (response?.stringOrNull("status") == "ok") {
                LyricsParser.structured(response.objectOrNull("lyricsList")?.objects("structuredLyrics").orEmpty())
                    ?.takeIf { lines -> lines.any { it.text.isNotEmpty() } }
                    ?.let { return it }
            }
        }
        val raw = song(songId).lyrics ?: return null
        val lines = if (raw.trimStart().startsWith("[{")) {
            (parse(raw) as? JsonArray)?.let { LyricsParser.structured(it) }
        } else {
            LyricsParser.parse(raw)
        }
        return lines?.takeIf { it.any { line -> line.text.isNotEmpty() } }
    }

    /** The song id of one of this server's stream URLs ([streamUrl]), or null for any other URI. */
    fun songIdOf(uri: String): String? {
        if (!uri.startsWith("$base/rest/stream?")) return null
        return uri.toHttpUrlOrNull()?.queryParameter("id")
    }

    private fun subsonic(endpoint: String, session: NavidromeSession, extra: Map<String, String>): String {
        val builder = url("rest", endpoint)
        builder.addQueryParameter("u", account.username)
        builder.addQueryParameter("t", session.subsonicToken)
        builder.addQueryParameter("s", session.subsonicSalt)
        builder.addQueryParameter("v", SUBSONIC_VERSION)
        builder.addQueryParameter("c", CLIENT_NAME)
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    fun streamUrl(session: NavidromeSession, songId: String): String = subsonic("stream", session, mapOf("id" to songId))

    fun coverUrl(session: NavidromeSession, id: String, size: Int = 600): String =
        subsonic("getCoverArt", session, mapOf("id" to id, "size" to size.toString()))

    /** The queue item for [song]: an http stream the local engine plays like a file. */
    fun playable(session: NavidromeSession, song: NdSong): PlayableItem.LocalMedia = PlayableItem.LocalMedia(
        uri = streamUrl(session, song.id),
        title = song.title,
        artist = song.artist,
        album = song.album,
        thumbnailUrl = coverUrl(session, song.albumId?.let { "al-$it" } ?: song.id),
        durationMs = song.durationMs,
    )

    companion object {
        const val PAGE = 60
        private const val AUTH_HEADER = "X-ND-Authorization"
        private const val SUBSONIC_VERSION = "1.16.1"
        private const val CLIENT_NAME = "Sonora"

        private val json = Json { ignoreUnknownKeys = true }

        private val sharedClient: KmpHttpClient by lazy {
            KmpHttpClient.create { defaultExecuteTimeout = 30.seconds }
        }

        private fun parse(text: String): JsonElement = json.parseToJsonElement(text)

        private fun JsonElement.objects(): List<JsonObject> = (this as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

        private fun artist(o: JsonObject) = NdArtist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            albumCount = o.intOrNull("albumCount") ?: 0,
            songCount = o.intOrNull("songCount") ?: 0,
        )

        private fun album(o: JsonObject) = NdAlbum(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            artist = o.stringOrNull("albumArtist") ?: o.stringOrNull("artist"),
            artistId = o.stringOrNull("albumArtistId") ?: o.stringOrNull("artistId"),
            year = (o.intOrNull("maxYear") ?: o.intOrNull("minYear"))?.takeIf { it > 0 },
            songCount = o.intOrNull("songCount") ?: 0,
        )

        private fun song(o: JsonObject) = NdSong(
            id = o.stringOrNull("id").orEmpty(),
            title = o.stringOrNull("title").orEmpty(),
            artist = o.stringOrNull("artist"),
            album = o.stringOrNull("album"),
            albumId = o.stringOrNull("albumId"),
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            track = o.intOrNull("trackNumber"),
            disc = o.intOrNull("discNumber"),
            lyrics = o.stringOrNull("lyrics")?.takeIf { it.isNotBlank() },
        )

        private fun playlist(o: JsonObject) = NdPlaylist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            songCount = o.intOrNull("songCount") ?: 0,
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
        )
    }
}
