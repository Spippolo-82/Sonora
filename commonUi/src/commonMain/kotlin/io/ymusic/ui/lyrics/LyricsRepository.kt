package io.ymusic.ui.lyrics

import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerSettings
import kmpcommon.uri.Uri
import kmpcommon.uri.filePath
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RequestBuilder
import kmphttp.create
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.use
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.stringOrNull
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/** What lyrics are looked up by. [serverSongId] is set for a stream from the signed-in music server. */
data class LyricsQuery(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val serverSongId: String? = null,
    /** A local file's path, for an `.lrc` file beside it. */
    val filePath: String? = null,
)

/** A lookup's outcome: [lyrics] null means none found. [failures] are the sources that could not be asked. */
data class LyricsResult(val lyrics: Lyrics?, val failures: List<Throwable>)

/** Lyrics from the music server the song streams from, then LRCLIB. */
class LyricsRepository(private val settings: SettingsStore, private val http: KmpHttpClient = sharedClient) {

    fun query(item: PlayableItem, fallbackArtist: String?): LyricsQuery = when (item) {
        is PlayableItem.LocalMedia -> LyricsQuery(
            title = item.displayTitle,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            serverSongId = server()?.songIdOf(item.uri),
            filePath = item.uri.takeIf { it.startsWith("file:") }?.let { Uri.parse(it).filePath() },
        )
        is PlayableItem.YtMedia -> youtubeQuery(item.displayTitle, item.artist ?: fallbackArtist, item.durationMs)
    }

    suspend fun find(query: LyricsQuery): LyricsResult {
        cache[query]?.let { return it }
        val failures = mutableListOf<Throwable>()
        val lyrics = attempt(failures) { fromSidecar(query) }
            ?: attempt(failures) { fromServer(query) }
            ?: attempt(failures) { fromLrcLib(query) }
        return LyricsResult(lyrics, failures).also { if (failures.isEmpty()) remember(query, it) }
    }

    private suspend fun attempt(failures: MutableList<Throwable>, block: suspend () -> Lyrics?): Lyrics? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failures += e
        null
    }

    private fun server(): MusicServer? = ServerSettings.account(settings)?.let { account ->
        servers.firstOrNull { it.account == account } ?: MusicServer.create(account, settings).also {
            servers.clear()
            servers += it
        }
    }

    /** `song.lrc` (or `song.LRC`) next to `song.flac`, as many players and taggers write them. */
    private suspend fun fromSidecar(query: LyricsQuery): Lyrics? {
        val path = query.filePath ?: return null
        val base = path.substringBeforeLast('.')
        return withContext(Dispatchers.IO) {
            listOf("$base.lrc", "$base.LRC").map { it.toPath() }.firstOrNull { FileSystem.SYSTEM.exists(it) }?.let { lrc ->
                LyricsParser.parse(FileSystem.SYSTEM.read(lrc) { readUtf8() }).takeIf { it.isNotEmpty() }?.let { Lyrics(it, SIDECAR_LABEL) }
            }
        }
    }

    private suspend fun fromServer(query: LyricsQuery): Lyrics? {
        val id = query.serverSongId ?: return null
        val server = server() ?: return null
        return server.lyrics(id)?.let { Lyrics(it, server.account.kind.label) }
    }

    private suspend fun fromLrcLib(query: LyricsQuery): Lyrics? {
        val artist = query.artist?.takeIf { it.isNotBlank() } ?: return null
        val seconds = query.durationMs?.let { (it + 500) / 1000 }
        if (seconds != null && query.album != null) {
            val exact = lrclib("get", "track_name" to query.title, "artist_name" to artist, "album_name" to query.album, "duration" to seconds.toString())
            (exact as? JsonObject)?.let(::lrclibLyrics)?.let { return it }
        }
        val hits = (lrclib("search", "track_name" to query.title, "artist_name" to artist) as? JsonArray)
            .orEmpty().filterIsInstance<JsonObject>()
            .filter { it.boolOrNull("instrumental") != true }
            .filter { hit ->
                val length = hit.doubleOrNull("duration")
                seconds == null || length == null || abs(length - seconds) <= DURATION_TOLERANCE_S
            }
        val best = hits.firstOrNull { !it.stringOrNull("syncedLyrics").isNullOrBlank() } ?: hits.firstOrNull()
        return best?.let(::lrclibLyrics)
    }

    private fun lrclibLyrics(hit: JsonObject): Lyrics? {
        val text = hit.stringOrNull("syncedLyrics")?.takeIf { it.isNotBlank() }
            ?: hit.stringOrNull("plainLyrics")?.takeIf { it.isNotBlank() }
            ?: return null
        return LyricsParser.parse(text).takeIf { it.isNotEmpty() }?.let { Lyrics(it, LRCLIB_LABEL) }
    }

    /** One LRCLIB call; a 404 (no match) is null. */
    private suspend fun lrclib(endpoint: String, vararg query: Pair<String, String>): JsonElement? {
        val url = requireNotNull("$LRCLIB/api/$endpoint".toHttpUrlOrNull()).newBuilder()
        query.forEach { (k, v) -> url.addQueryParameter(k, v) }
        val request = RequestBuilder().url(url.build()).header("User-Agent", USER_AGENT).get().build()
        return withContext(Dispatchers.IO) {
            http.execute(request).use { response ->
                when (response.code) {
                    404 -> null
                    in 200..299 -> json.parseToJsonElement(response.body.utf8String())
                    else -> throw HttpStatusException(response.code)
                }
            }
        }
    }

    companion object {
        private const val LRCLIB = "https://lrclib.net"
        private const val LRCLIB_LABEL = "LRCLIB"
        private const val SIDECAR_LABEL = ".lrc"
        private const val USER_AGENT = "Sonora (Android music player)"
        private const val DURATION_TOLERANCE_S = 3.0
        private const val CACHE_SIZE = 64

        private val json = Json { ignoreUnknownKeys = true }
        private val sharedClient: KmpHttpClient by lazy { KmpHttpClient.create { defaultExecuteTimeout = 20.seconds } }
        private val servers = mutableListOf<MusicServer>()
        private val cache = LinkedHashMap<LyricsQuery, LyricsResult>()

        private fun remember(query: LyricsQuery, result: LyricsResult) {
            cache[query] = result
            if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        }

        private val VIDEO_NOISE = Regex(
            """\s*[(\[][^)\]]*(official|video|audio|lyric|visualizer|hd|4k|remaster|explicit|clip)[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE,
        )
        private val FEAT = Regex("""\s+(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)

        /** A YouTube upload is often titled "Artist - Title (Official Video)" by a "Artist - Topic" channel. */
        internal fun youtubeQuery(rawTitle: String, channel: String?, durationMs: Long?): LyricsQuery {
            val title = rawTitle.replace(VIDEO_NOISE, "").trim()
            val dash = title.indexOf(" - ").takeIf { it > 0 } ?: title.indexOf(" – ").takeIf { it > 0 }
            val artist = if (dash != null) title.substring(0, dash) else channel?.removeSuffix(" - Topic")?.removeSuffix("VEVO")
            val track = if (dash != null) title.substring(dash + 3) else title
            return LyricsQuery(track.replace(FEAT, "").trim(), artist?.trim(), null, durationMs)
        }
    }
}
