package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerAuthException
import io.sonora.core.spi.server.ServerSong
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

internal data class PlexSession(val token: String, val sectionId: String)

/** Plex's plex.tv sign-in and server requests, and its metadata's shapes. */
internal abstract class PlexApi(val account: ServerAccount, protected val http: KmpHttpClient, protected val clientId: suspend () -> String) {
    protected val base: String = account.baseUrl.trimEnd('/')
    protected val mutex = Mutex()
    protected var session: PlexSession? = null

    /** Track id → the file part's path, learned from every listing so a queue needs no extra lookup. */
    protected val parts = HashMap<String, String>()

    protected suspend fun login(): PlexSession = mutex.withLock { session ?: authenticate().also { session = it } }

    protected suspend fun authenticate(): PlexSession {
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

    protected fun RequestBuilder.plexHeaders(clientId: String, token: String?): RequestBuilder = apply {
        header("Accept", "application/json")
        header("X-Plex-Client-Identifier", clientId)
        header("X-Plex-Product", PRODUCT)
        header("X-Plex-Version", VERSION)
        header("X-Plex-Platform", "Android")
        if (token != null) header("X-Plex-Token", token)
    }

    protected fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    /** GET with [token]; a 404 is null. */
    protected suspend fun fetch(builder: HttpUrlBuilder, token: String, method: String = "GET"): JsonObject? {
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
    protected suspend fun get(path: String, query: Map<String, String?> = emptyMap(), method: String = "GET"): JsonObject? {
        val current = login()
        val builder = url(*path.trim('/').split('/').map { if (it == SECTION) current.sectionId else it }.toTypedArray())
        query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v) }
        return fetch(builder, current.token, method)
    }

    protected suspend fun metadata(path: String, query: Map<String, String?> = emptyMap()): List<JsonObject> =
        get(path, query)?.container()?.objects("Metadata").orEmpty()

    protected fun page(start: Int, count: Int) =
        mapOf("X-Plex-Container-Start" to "$start", "X-Plex-Container-Size" to "$count")

    protected fun artist(o: JsonObject) = ServerArtist(
        id = o.stringOrNull("ratingKey").orEmpty(),
        name = o.stringOrNull("title").orEmpty(),
        albumCount = o.intOrNull("childCount"),
        coverId = o.stringOrNull("thumb"),
    )

    protected fun album(o: JsonObject) = ServerAlbum(
        id = o.stringOrNull("ratingKey").orEmpty(),
        name = o.stringOrNull("title").orEmpty(),
        artist = o.stringOrNull("parentTitle"),
        artistId = o.stringOrNull("parentRatingKey"),
        year = o.intOrNull("year")?.takeIf { it > 0 },
        songCount = o.intOrNull("leafCount") ?: 0,
        coverId = o.stringOrNull("thumb"),
        starred = (o.doubleOrNull("userRating") ?: 0.0) >= LOVED,
        rating = plexStars(o),
        playCount = o.intOrNull("viewCount"),
        durationMs = o.longOrNull("duration"),
        addedAt = o.longOrNull("addedAt")?.let { it * 1000 },
    )

    protected fun song(o: JsonObject): ServerSong {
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

    protected fun plexStars(o: JsonObject): Int? = o.doubleOrNull("userRating")?.let { (it / 2).roundToInt() }?.takeIf { it in 1..5 }

    protected companion object {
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
