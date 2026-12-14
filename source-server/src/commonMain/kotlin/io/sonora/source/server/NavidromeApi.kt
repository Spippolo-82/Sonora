package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.use
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull

/** What `/auth/login` hands back: the native API's JWT and the Subsonic token pair streaming and cover art use. */
internal data class NavidromeSession(val token: String, val subsonicSalt: String, val subsonicToken: String)

/** Navidrome's sign-in and requests: the native API under its rotating JWT, the Subsonic endpoints under the login's token. */
internal abstract class NavidromeApi(val account: ServerAccount, protected val http: KmpHttpClient) {
    protected val base: String = account.baseUrl.trimEnd('/')
    protected val mutex = Mutex()
    protected var session: NavidromeSession? = null

    protected suspend fun login(): NavidromeSession = mutex.withLock { session ?: authenticate().also { session = it } }

    protected suspend fun authenticate(): NavidromeSession {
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

    protected suspend fun get(vararg path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        call("GET", path.toList(), query, body = null)

    protected suspend fun call(method: String, path: List<String>, query: Map<String, String?>, body: JsonObject?): JsonElement {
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

    protected suspend fun <T> exchange(request: Request, read: (Int, String) -> T): T =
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

    protected fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    protected fun page(start: Int, count: Int, sort: String, order: String) = mapOf(
        "_start" to start.toString(),
        "_end" to (start + count).toString(),
        "_sort" to sort,
        "_order" to order,
    )

    protected suspend fun subsonicCall(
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

    protected fun subsonic(
        endpoint: String,
        session: NavidromeSession,
        extra: Map<String, String>,
        repeated: List<Pair<String, String>> = emptyList(),
    ): String {
        val builder = url("rest", endpoint)
        builder.addQueryParameter("u", account.username)
        builder.addQueryParameter("t", session.subsonicToken)
        builder.addQueryParameter("s", session.subsonicSalt)
        builder.addQueryParameter("v", SubsonicProtocol.API_VERSION)
        builder.addQueryParameter("c", SubsonicProtocol.CLIENT_NAME)
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        repeated.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    protected companion object {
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
