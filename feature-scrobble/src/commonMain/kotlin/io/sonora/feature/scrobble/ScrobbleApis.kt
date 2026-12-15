package io.sonora.feature.scrobble

import io.sonora.core.spi.LbArtist
import io.sonora.core.spi.LbArtistPick
import io.sonora.core.spi.LbPlaylist
import io.sonora.core.spi.LbTrack
import io.sonora.core.spi.ListenBrainzReader
import io.sonora.core.spi.SCROBBLE_AUTH_CODE
import kmphttp.KmpHttpClient
import kmphttp.MediaTypeX.toMediaType
import kmphttp.RequestBodyX.toRequestBody
import kmphttp.RequestBuilder
import kmphttp.create
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.use
import projectcommon.error.CodedError
import projectcommon.json.intOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.Duration.Companion.seconds

/** One listen: [startedAtSec] is when it started playing, in Unix seconds. */
data class Scrobble(val artist: String, val track: String, val album: String?, val durationMs: Long?, val startedAtSec: Long)

/** The service turned the account's credentials down, or with [keyRejected] the app's API key; signing in again is the only fix. */
class ScrobbleAuthException(message: String, val keyRejected: Boolean = false) : Exception(message), CodedError {
    override val code: String get() = SCROBBLE_AUTH_CODE
    override val userMessage: String? get() = null
}

/** The service answered with an error that retrying won't fix; the listens it was given are dropped. */
class ScrobbleRejectedException(val code: Int, message: String, cause: Throwable? = null) : Exception(message, cause)

internal val scrobbleHttp: KmpHttpClient by lazy { KmpHttpClient.create { defaultExecuteTimeout = 20.seconds } }

/** Last.fm's Scrobbling API 2.0, which Libre.fm speaks too. */
internal class AudioscrobblerApi(private val endpoint: String, private val apiKey: String, private val secret: String) {
    /** The account's name and a session key that does not expire. */
    suspend fun signIn(username: String, password: String): Pair<String, String> {
        val credential = if (endpoint == LIBREFM) {
            // Libre.fm (GNU FM) refuses a plain password: it takes md5(username + md5(password)).
            "authToken" to (username + password.encodeUtf8().md5().hex()).encodeUtf8().md5().hex()
        } else {
            "password" to password
        }
        val answer = call(mapOf("method" to "auth.getMobileSession", "username" to username, credential))
        val session = answer.objectOrNull("session") ?: throw ScrobbleRejectedException(0, "no session in the answer")
        val key = session.stringOrNull("key") ?: throw ScrobbleRejectedException(0, "no session key in the answer")
        return (session.stringOrNull("name") ?: username) to key
    }

    suspend fun nowPlaying(session: String, s: Scrobble) {
        call(
            buildMap {
                put("method", "track.updateNowPlaying")
                put("sk", session)
                put("artist", s.artist)
                put("track", s.track)
                s.album?.let { put("album", it) }
                s.durationMs?.let { put("duration", (it / 1000).toString()) }
            },
        )
    }

    /** At most [BATCH] listens. */
    suspend fun scrobble(session: String, listens: List<Scrobble>) {
        call(
            buildMap {
                put("method", "track.scrobble")
                put("sk", session)
                listens.forEachIndexed { i, s ->
                    put("artist[$i]", s.artist)
                    put("track[$i]", s.track)
                    put("timestamp[$i]", s.startedAtSec.toString())
                    s.album?.let { put("album[$i]", it) }
                    s.durationMs?.let { put("duration[$i]", (it / 1000).toString()) }
                }
            },
        )
    }

    /** Artists like [artist], most alike first. */
    suspend fun similarArtists(artist: String, limit: Int): List<String> {
        val answer = call(mapOf("method" to "artist.getSimilar", "artist" to artist, "limit" to limit.toString(), "autocorrect" to "1"))
        return answer.objectOrNull("similarartists")?.objects("artist").orEmpty().mapNotNull { it.stringOrNull("name")?.takeIf(String::isNotBlank) }
    }

    private suspend fun call(params: Map<String, String>): JsonObject {
        val signed = params + ("api_key" to apiKey)
        val signature = (signed.toSortedMap().entries.joinToString("") { it.key + it.value } + secret).encodeUtf8().md5().hex()
        val body = (signed + ("api_sig" to signature) + ("format" to "json")).entries.joinToString("&") { formEncode(it.key) + "=" + formEncode(it.value) }
        val request = RequestBuilder()
            .url(endpoint)
            .header("User-Agent", USER_AGENT)
            .post(body.toRequestBody("application/x-www-form-urlencoded;charset=UTF-8".toMediaType()))
            .build()
        val (status, text) = withContext(Dispatchers.IO) { scrobbleHttp.execute(request).use { it.code to it.body.utf8String() } }
        val answer = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            throw ScrobbleRejectedException(status, "an unreadable answer (HTTP $status)", e)
        } ?: throw ScrobbleRejectedException(status, "an unreadable answer (HTTP $status)")
        val error = answer.intOrNull("error")
        when {
            error in AUTH_ERRORS -> throw ScrobbleAuthException("error $error: ${answer.stringOrNull("message")}", keyRejected = error in KEY_ERRORS)
            error in RETRY_ERRORS || status >= 500 -> throw okio.IOException("the service is unavailable now (error $error, HTTP $status)")
            error != null -> throw ScrobbleRejectedException(error, "error $error: ${answer.stringOrNull("message")}")
            status !in 200..299 -> throw ScrobbleRejectedException(status, "HTTP $status")
        }
        return answer
    }

    companion object {
        const val BATCH = 50
        const val LASTFM = "https://ws.audioscrobbler.com/2.0/"
        const val LIBREFM = "https://libre.fm/2.0/"

        /** Libre.fm takes any well-formed key; it doesn't register clients. */
        const val LIBREFM_KEY = "sonoramusicplayerforlibrefm00001"

        /** 4 authentication failed, 9 invalid session key, 26 suspended key, 10 invalid key. */
        private val AUTH_ERRORS = setOf(4, 9, 10, 26)
        private val KEY_ERRORS = setOf(10, 26)

        /** 11 service offline, 16 temporary error, 29 rate limit exceeded. */
        private val RETRY_ERRORS = setOf(11, 16, 29)
    }
}

internal class ListenBrainzApi(private val token: String) : ListenBrainzReader {
    /** The token's user name. */
    suspend fun validate(): String {
        val request = RequestBuilder().url("$BASE/1/validate-token").header("Authorization", "Token $token").header("User-Agent", USER_AGENT).get().build()
        val answer = send(request)
        if (answer["valid"]?.toString() != "true") throw ScrobbleAuthException("the token is not valid")
        return answer.stringOrNull("user_name") ?: ""
    }

    suspend fun nowPlaying(s: Scrobble) = submit("playing_now", listOf(s))

    /** The playlists ListenBrainz made for [user] (Daily Jams, Weekly Exploration…), without their tracks. */
    override suspend fun playlistsCreatedFor(user: String): List<LbPlaylist> {
        val answer = send(get("$BASE/1/user/${formEncode(user)}/playlists/createdfor?count=$CREATED_FOR_COUNT"))
        return answer.objects("playlists").mapNotNull { it.objectOrNull("playlist")?.let(::parseLbPlaylist) }
    }

    override suspend fun playlistTracks(playlistId: String): List<LbTrack> {
        val answer = send(get("$BASE/1/playlist/${formEncode(playlistId)}"))
        return answer.objectOrNull("playlist")?.objects("track").orEmpty().mapNotNull(::parseLbTrack)
    }

    override suspend fun recommendArtists(user: String): List<LbArtistPick> = recommendArtists(this, user)

    /** [user]'s most listened artists over [range] ("quarter", "all_time"…), most listened first; empty without stats yet. */
    suspend fun topArtists(user: String, range: String, count: Int): List<LbArtist> {
        val answer = send(get("$BASE/1/stats/user/${formEncode(user)}/artists?count=$count&range=$range"))
        return answer.objectOrNull("payload")?.objects("artists").orEmpty().mapNotNull { artist ->
            val mbid = artist.stringOrNull("artist_mbid")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            LbArtist(mbid, artist.stringOrNull("artist_name") ?: return@mapNotNull null)
        }
    }

    /** Artists like [mbid], from ListenBrainz Radio's similar-artist graph; may include [mbid] itself. */
    suspend fun similarArtists(mbid: String, count: Int): List<LbArtist> {
        val answer = send(get("$BASE/1/lb-radio/artist/${formEncode(mbid)}?mode=easy&max_similar_artists=$count&max_recordings_per_artist=1&pop_begin=0&pop_end=100"))
        return answer.values.mapNotNull { recordings ->
            val first = (recordings as? kotlinx.serialization.json.JsonArray)?.firstOrNull() as? JsonObject ?: return@mapNotNull null
            val id = first.stringOrNull("similar_artist_mbid")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            LbArtist(id, first.stringOrNull("similar_artist_name") ?: return@mapNotNull null)
        }
    }

    private fun get(url: String) = RequestBuilder().url(url).header("Authorization", "Token $token").header("User-Agent", USER_AGENT).get().build()

    /** At most [BATCH] listens. */
    suspend fun scrobble(listens: List<Scrobble>) = submit(if (listens.size == 1) "single" else "import", listens)

    private suspend fun submit(type: String, listens: List<Scrobble>) {
        val body = buildJsonObject {
            put("listen_type", type)
            putJsonArray("payload") {
                listens.forEach { s ->
                    addJsonObject {
                        if (type != "playing_now") put("listened_at", s.startedAtSec)
                        putJsonObject("track_metadata") {
                            put("artist_name", s.artist)
                            put("track_name", s.track)
                            s.album?.let { put("release_name", it) }
                            putJsonObject("additional_info") {
                                s.durationMs?.let { put("duration_ms", it) }
                                put("submission_client", "Sonora")
                            }
                        }
                    }
                }
            }
        }
        val request = RequestBuilder()
            .url("$BASE/1/submit-listens")
            .header("Authorization", "Token $token")
            .header("User-Agent", USER_AGENT)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        send(request)
    }

    private suspend fun send(request: kmphttp.Request): JsonObject {
        val (status, text) = withContext(Dispatchers.IO) { scrobbleHttp.execute(request).use { it.code to it.body.utf8String() } }
        when {
            status == 401 -> throw ScrobbleAuthException("the token was refused")
            status == 429 || status >= 500 -> throw okio.IOException("the service is unavailable now (HTTP $status)")
            status !in 200..299 -> throw ScrobbleRejectedException(status, "HTTP $status: ${text.take(200)}")
        }
        return try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: JsonObject(emptyMap())
    }

    companion object {
        const val BATCH = 100
        private const val BASE = "https://api.listenbrainz.org"
        private const val CREATED_FOR_COUNT = 25
    }
}

private const val USER_AGENT = "Sonora (music player)"

internal fun formEncode(value: String): String = buildString {
    value.encodeToByteArray().forEach { byte ->
        val c = byte.toInt() and 0xff
        when {
            c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '.'.code ||
                c == '_'.code || c == '~'.code -> append(c.toChar())
            else -> append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
        }
    }
}
