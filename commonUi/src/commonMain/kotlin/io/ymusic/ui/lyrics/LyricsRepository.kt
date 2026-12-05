package io.ymusic.ui.lyrics

import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.navidrome.NavidromeClient
import io.ymusic.ui.navidrome.NavidromeSettings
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
import okio.use
import projectcommon.json.boolOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.stringOrNull
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/** What lyrics are looked up by. [navidromeSongId] is set for a stream from the signed-in Navidrome server. */
data class LyricsQuery(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val navidromeSongId: String? = null,
)

/** A lookup's outcome: [lyrics] null means none found. [failures] are the sources that could not be asked. */
data class LyricsResult(val lyrics: Lyrics?, val failures: List<Throwable>)

/** Lyrics from the music server first, then LRCLIB. */
class LyricsRepository(private val settings: SettingsStore, private val http: KmpHttpClient = sharedClient) {

    fun query(item: PlayableItem, fallbackArtist: String?): LyricsQuery = when (item) {
        is PlayableItem.LocalMedia -> LyricsQuery(
            title = item.displayTitle,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            navidromeSongId = navidrome()?.songIdOf(item.uri),
        )
        is PlayableItem.YtMedia -> youtubeQuery(item.displayTitle, item.artist ?: fallbackArtist, item.durationMs)
    }

    suspend fun find(query: LyricsQuery): LyricsResult {
        cache[query]?.let { return it }
        val failures = mutableListOf<Throwable>()
        val lyrics = attempt(failures) { fromNavidrome(query) } ?: attempt(failures) { fromLrcLib(query) }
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

    private fun navidrome(): NavidromeClient? = NavidromeSettings.account(settings)?.let { account ->
        clients.firstOrNull { it.account == account } ?: NavidromeClient(account).also {
            clients.clear()
            clients += it
        }
    }

    private suspend fun fromNavidrome(query: LyricsQuery): Lyrics? {
        val id = query.navidromeSongId ?: return null
        val client = navidrome() ?: return null
        return client.lyrics(id)?.let { Lyrics(it, LyricsSource.Navidrome) }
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
        return LyricsParser.parse(text).takeIf { it.isNotEmpty() }?.let { Lyrics(it, LyricsSource.LrcLib) }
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
        private const val USER_AGENT = "Sonora (Android music player)"
        private const val DURATION_TOLERANCE_S = 3.0
        private const val CACHE_SIZE = 64

        private val json = Json { ignoreUnknownKeys = true }
        private val sharedClient: KmpHttpClient by lazy { KmpHttpClient.create { defaultExecuteTimeout = 20.seconds } }
        private val clients = mutableListOf<NavidromeClient>()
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
