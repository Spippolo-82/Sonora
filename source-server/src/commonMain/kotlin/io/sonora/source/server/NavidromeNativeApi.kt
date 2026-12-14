package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAuthException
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
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.use
import projectcommon.json.stringOrNull

/** What `/auth/login` hands back: the native API's JWT and the Subsonic token pair streaming and cover art use. */
internal class NavidromeSession(val token: String, val subsonicSalt: String, val subsonicToken: String) {
    fun withToken(fresh: String) = NavidromeSession(fresh, subsonicSalt, subsonicToken)

    override fun toString(): String = "NavidromeSession(…)"
}

/** The address answers, but not with Navidrome's own API: a proxy that only passes `/rest`, or another server. */
internal class NativeApiUnavailableException(status: Int?, cause: Throwable? = null) :
    Exception("navidrome native api unavailable" + (status?.let { " (HTTP $it)" } ?: ""), cause)

/**
 * Navidrome's native REST API: `/auth/login` for a JWT kept in memory only, then `/api/…` with it in
 * `X-ND-Authorization`. The server rotates the token on every response; a 401 or 403 signs in again once.
 */
internal class NavidromeNativeApi(private val account: ServerAccount, private val http: KmpHttpClient) {
    private val base: String = account.baseUrl.trimEnd('/')
    private val mutex = Mutex()
    private var session: NavidromeSession? = null

    /** Null until the server answered a write; false once it showed it has no native rating and star. */
    private var nativeWrites: Boolean? = null

    suspend fun login(): NavidromeSession = mutex.withLock { session ?: authenticate().also { session = it } }

    /** Forgets the session, so the next call signs in again (a Subsonic token the server no longer takes). */
    suspend fun reset() = mutex.withLock { session = null }

    private suspend fun authenticate(): NavidromeSession {
        val body = buildJsonObject {
            put("username", account.username)
            put("password", account.password)
        }.toString()
        val request = RequestBuilder().url(url("auth", "login").build())
            .post(body.toRequestBody(JSON))
            .build()
        val json = exchange(request) { code, text ->
            when {
                code == 401 || code == 403 -> throw ServerAuthException()
                code in ABSENT -> throw NativeApiUnavailableException(code)
                code !in 200..299 -> throw HttpStatusException(code)
                else -> loginJson(code, text)
            }
        }
        return NavidromeSession(
            token = json.stringOrNull("token") ?: throw NativeApiUnavailableException(null),
            subsonicSalt = json.stringOrNull("subsonicSalt") ?: throw NativeApiUnavailableException(null),
            subsonicToken = json.stringOrNull("subsonicToken") ?: throw NativeApiUnavailableException(null),
        )
    }

    suspend fun get(vararg path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        call("GET", path.toList(), query, body = null)

    suspend fun call(method: String, path: List<String>, query: Map<String, String?>, body: JsonObject?): JsonElement {
        val (code, text) = send(method, path, query, body)
        if (code !in 200..299) throw HttpStatusException(code)
        return serverJson.parseToJsonElement(text)
    }

    private suspend fun send(method: String, path: List<String>, query: Map<String, String?>, body: JsonObject?): Pair<Int, String> {
        var retried = false
        while (true) {
            val current = login()
            val builder = url("api", *path.toTypedArray())
            query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
            val request = RequestBuilder().url(builder.build())
                .header(AUTH_HEADER, "Bearer ${current.token}")
                .method(method, body?.toString()?.toRequestBody(JSON))
                .build()
            val result = exchange(request) { code, text -> code to text }
            if ((result.first == 401 || result.first == 403) && !retried) {
                retried = true
                mutex.withLock { if (session === current) session = null }
                continue
            }
            return result
        }
    }

    suspend fun <T> exchange(request: Request, read: (Int, String) -> T): T =
        withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                response.headers[AUTH_HEADER]?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() }?.let { fresh ->
                    if (mutex.tryLock()) {
                        try {
                            session = session?.withToken(fresh)
                        } finally {
                            mutex.unlock()
                        }
                    }
                }
                read(response.code, response.body.utf8String())
            }
        }

    fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    suspend fun playlists(query: Map<String, String?>): List<JsonObject> = get("playlist", query = query).objects()

    suspend fun playlist(id: String): JsonObject? = get("playlist", id) as? JsonObject

    suspend fun playlistTracks(id: String, query: Map<String, String?>): List<JsonObject> =
        get("playlist", id, "tracks", query = query).objects()

    suspend fun songs(query: Map<String, String?>): List<JsonObject> = get("song", query = query).objects()

    suspend fun song(id: String): JsonObject? = get("song", id) as? JsonObject

    suspend fun albums(query: Map<String, String?>): List<JsonObject> = get("album", query = query).objects()

    suspend fun album(id: String): JsonObject? = get("album", id) as? JsonObject

    suspend fun artists(query: Map<String, String?>): List<JsonObject> = get("artist", query = query).objects()

    suspend fun artist(id: String): JsonObject? = get("artist", id) as? JsonObject

    /** `PUT /api/song/<id>/rating`; false when this server has no such endpoint, for the caller to use Subsonic. */
    suspend fun rateSong(id: String, stars: Int): Boolean =
        write(listOf("song", id, "rating"), buildJsonObject { put("rating", stars.coerceIn(0, 5)) })

    /** `PUT /api/song/<id>/star`; false when this server has no such endpoint, for the caller to use Subsonic. */
    suspend fun starSong(id: String, starred: Boolean): Boolean =
        write(listOf("song", id, "star"), buildJsonObject { put("starred", starred) })

    /** Lets the share [id]'s visitors download its songs; the update writes [description] with it. */
    suspend fun allowShareDownloads(id: String, description: String) {
        val (code, _) = send("PUT", listOf("share", id), emptyMap(), buildJsonObject {
            put("description", description)
            put("downloadable", true)
        })
        if (code !in 200..299) throw HttpStatusException(code)
    }

    private suspend fun write(path: List<String>, body: JsonObject): Boolean {
        if (nativeWrites == false) return false
        val (code, _) = send("PUT", path, emptyMap(), body)
        return when {
            code in 200..299 -> true.also { nativeWrites = true }
            code in ABSENT -> false.also { nativeWrites = false }
            else -> throw HttpStatusException(code)
        }
    }

    private fun loginJson(code: Int, text: String): JsonObject {
        val json = try {
            serverJson.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw NativeApiUnavailableException(code, e)
        }
        return json as? JsonObject ?: throw NativeApiUnavailableException(code)
    }

    companion object {
        const val AUTH_HEADER = "X-ND-Authorization"
        private val JSON = "application/json".toMediaType()

        /** What a server or proxy answers for an API it does not have. */
        private val ABSENT = setOf(404, 405, 501)

        fun JsonElement.objects(): List<JsonObject> = (this as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    }
}
