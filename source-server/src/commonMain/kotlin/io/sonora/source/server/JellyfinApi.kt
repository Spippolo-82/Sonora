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

internal data class JellyfinSession(val token: String, val userId: String, val deviceId: String)

/** Jellyfin's sign-in and requests under its access token, and its items' shapes. */
internal abstract class JellyfinApi(val account: ServerAccount, protected val http: KmpHttpClient, protected val deviceId: suspend () -> String) {
    protected val base: String = account.baseUrl.trimEnd('/')
    protected val mutex = Mutex()
    protected var session: JellyfinSession? = null

    protected suspend fun login(): JellyfinSession = mutex.withLock { session ?: authenticate().also { session = it } }

    protected fun authHeader(deviceId: String, token: String?): String = buildString {
        append("MediaBrowser Client=\"$CLIENT\", Device=\"Android\", DeviceId=\"$deviceId\", Version=\"$VERSION\"")
        if (token != null) append(", Token=\"$token\"")
    }

    protected suspend fun authenticate(): JellyfinSession {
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

    protected fun url(vararg segments: String): HttpUrlBuilder {
        val root = requireNotNull("$base/".toHttpUrlOrNull()) { "not a url: $base" }.newBuilder()
        segments.forEach { root.addPathSegment(it) }
        return root
    }

    /** GET [segments] (`{user}` stands for the signed-in user's id); a 404 is null. Signs in again once on a 401. */
    protected suspend fun get(vararg segments: String, query: Map<String, String?> = emptyMap()): JsonObject? {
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
    protected suspend fun send(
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

    protected suspend fun items(query: Map<String, String?>): List<JsonObject> =
        get("Users", USER, "Items", query = mapOf("Recursive" to "true", "Fields" to FIELDS) + query)?.objects("Items").orEmpty()

    protected companion object {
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
                starred = o.objectOrNull("UserData")?.boolOrNull("IsFavorite") == true,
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
                playCount = o.objectOrNull("UserData")?.intOrNull("PlayCount"),
                durationMs = o.longOrNull("RunTimeTicks")?.let { it / TICKS_PER_MS },
                addedAt = o.stringOrNull("DateCreated")?.let(::isoMillis),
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
