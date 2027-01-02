package io.sonora.source.server

import io.sonora.core.model.LyricLine
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlayQueue
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull

/** A Subsonic `failed` response: [code] is the API's error number (40 wrong credentials, 41 no token auth, 70 not found). */
internal class SubsonicException(val code: Int?, message: String?) : Exception("subsonic error $code: $message")

/** The server takes only the password itself, and the address is plain http outside the user's network. */
internal class PlainPasswordRefusedException(cause: Throwable) : Exception("subsonic: the password itself is not sent over http to a public host", cause)

/** What the Subsonic API and Navidrome's Subsonic endpoints share: the client's version, the responses' shapes. */
internal object SubsonicProtocol {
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
    internal const val WRONG_CREDENTIALS = 40
    internal const val TOKEN_AUTH_UNSUPPORTED = 41
    internal const val NOT_IMPLEMENTED = 0
    internal const val NOT_FOUND = 70
    internal const val SIMILAR_ARTISTS = 12

    /** A list field: a JSON array, or the lone object old servers send for a list of one. */
    internal fun JsonObject?.list(key: String): List<JsonObject> = when (val value = this?.get(key)) {
        is JsonArray -> value.filterIsInstance<JsonObject>()
        is JsonObject -> listOf(value)
        else -> emptyList()
    }

    /** OpenSubsonic `lyricsList.structuredLyrics` from a response (or a whole `subsonic-response` envelope). */
    internal fun structuredLyrics(response: JsonElement): List<LyricLine>? {
        val obj = response as? JsonObject ?: return null
        val inner = obj.objectOrNull("subsonic-response") ?: obj
        if (inner.stringOrNull("status") != null && inner.stringOrNull("status") != "ok") return null
        return StructuredLyrics.parse(inner.objectOrNull("lyricsList").list("structuredLyrics"))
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

    internal fun artist(o: JsonObject) = ServerArtist(
        id = o.stringOrNull("id").orEmpty(),
        name = o.stringOrNull("name").orEmpty(),
        albumCount = o.intOrNull("albumCount") ?: 0,
        coverId = o.stringOrNull("coverArt"),
        rating = o.intOrNull("userRating")?.takeIf { it in 1..5 },
        starred = o.stringOrNull("starred") != null,
    )

    internal fun album(o: JsonObject) = ServerAlbum(
        id = o.stringOrNull("id").orEmpty(),
        name = o.stringOrNull("name") ?: o.stringOrNull("title").orEmpty(),
        artist = o.stringOrNull("artist"),
        artistId = o.stringOrNull("artistId"),
        year = o.intOrNull("year")?.takeIf { it > 0 },
        songCount = o.intOrNull("songCount") ?: 0,
        coverId = o.stringOrNull("coverArt"),
        starred = o.stringOrNull("starred") != null,
        rating = o.intOrNull("userRating")?.takeIf { it in 1..5 },
        playCount = o.intOrNull("playCount"),
        playedAt = o.stringOrNull("played")?.let(::isoMillis),
        durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
        addedAt = o.stringOrNull("created")?.let(::isoMillis),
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

    internal fun song(o: JsonObject) = ServerSong(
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
        playCount = o.intOrNull("playCount"),
        playedAt = o.stringOrNull("played")?.let(::isoMillis),
        bitRate = o.intOrNull("bitRate")?.takeIf { it > 0 },
        format = o.stringOrNull("suffix")?.takeIf { it.isNotBlank() },
    )

    internal fun playlist(o: JsonObject) = ServerPlaylist(
        id = o.stringOrNull("id").orEmpty(),
        name = o.stringOrNull("name").orEmpty(),
        songCount = o.intOrNull("songCount") ?: 0,
        durationMs = o.doubleOrNull("duration")?.let { (it * 1000).toLong() },
        coverId = o.stringOrNull("coverArt"),
    )
}
