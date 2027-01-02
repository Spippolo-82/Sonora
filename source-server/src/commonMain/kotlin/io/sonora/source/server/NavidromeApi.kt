package io.sonora.source.server

import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.Request
import kmphttp.RequestBuilder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull

/** Navidrome's requests: the native API through [NavidromeNativeApi], the Subsonic endpoints under its login's token. */
internal abstract class NavidromeApi(val account: ServerAccount, http: KmpHttpClient) {
    protected val native = NavidromeNativeApi(account, http)

    protected suspend fun login(): NavidromeSession = native.login()

    protected suspend fun get(vararg path: String, query: Map<String, String?> = emptyMap()): JsonElement =
        native.get(*path, query = query)

    protected suspend fun call(method: String, path: List<String>, query: Map<String, String?>, body: JsonObject?): JsonElement =
        native.call(method, path, query, body)

    protected suspend fun <T> exchange(request: Request, read: (Int, String) -> T): T = native.exchange(request, read)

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
        val builder = native.url("rest", endpoint)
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
        /** Navidrome's smart playlists carry their `rules` (an `all`/`any` criteria object); static ones none. */
        fun isSmart(o: JsonObject): Boolean = (o["rules"] as? JsonObject)?.isNotEmpty() == true

        fun JsonElement.objects(): List<JsonObject> = (this as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

        fun artist(o: JsonObject) = ServerArtist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            albumCount = o.intOrNull("albumCount") ?: 0,
            coverId = o.stringOrNull("id")?.let { "ar-$it" },
            rating = o.intOrNull("rating")?.takeIf { it in 1..5 },
            starred = o.boolOrNull("starred") == true,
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
                playCount = o.intOrNull("playCount"),
                playedAt = o.stringOrNull("playDate")?.let(::isoMillis),
                durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
                addedAt = o.stringOrNull("createdAt")?.let(::isoMillis),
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
                playCount = o.intOrNull("playCount"),
                playedAt = o.stringOrNull("playDate")?.let(::isoMillis),
                bitRate = o.intOrNull("bitRate")?.takeIf { it > 0 },
                format = o.stringOrNull("suffix")?.takeIf { it.isNotBlank() },
            )
        }

        fun playlist(o: JsonObject) = ServerPlaylist(
            id = o.stringOrNull("id").orEmpty(),
            name = o.stringOrNull("name").orEmpty(),
            songCount = o.intOrNull("songCount") ?: 0,
            durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
            smart = isSmart(o),
            coverId = o.stringOrNull("id")?.let { "pl-$it" },
        )
    }
}
