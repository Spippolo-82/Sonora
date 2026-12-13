package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.playhistory.LocalPlayStat
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.radio_empty
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import projectcommon.error.TechnicalException
import kotlin.random.Random
import kotlin.time.Clock

/** What a radio compares of a song; [key] is the same for two copies of one song. */
internal class RadioTraits(val key: String, val artist: String?, val genre: String?, val album: String?, val year: Int?)

private fun MediaStoreItem.radioTraits() = RadioTraits(playlistCode, artist, genre, album, year)

/**
 * A radio from a library song, made on the device: songs by the same and by similar artists, of the same genre and
 * era, weighted by how they were listened to, with no artist crowding the list.
 */
internal object LocalRadio {
    const val SIZE = 50

    /**
     * Up to [size] songs of [library] to follow [seed]; [similar] are artists like the seed's, most alike first, and
     * [stats] the listening by play-history code.
     */
    fun pick(
        seed: MediaStoreItem,
        library: List<MediaStoreItem>,
        stats: Map<String, LocalPlayStat>,
        similar: List<String>,
        now: Long,
        size: Int = SIZE,
        random: Random = Random.Default,
    ): List<MediaStoreItem> = pick(seed, library, { it.radioTraits() }, { stats[it.playlistCode] }, similar, now, size, random)

    /** [pick] over any kind of song, through what [traits] reads of it; [stat] is its listening, null when unknown. */
    fun <T> pick(
        seed: T,
        library: List<T>,
        traits: (T) -> RadioTraits,
        stat: (T) -> LocalPlayStat?,
        similar: List<String>,
        now: Long,
        size: Int = SIZE,
        random: Random = Random.Default,
    ): List<T> {
        val seedTraits = traits(seed)
        val seedArtists = artistsOf(seedTraits.artist)
        val seedGenres = genresOf(seedTraits.genre)
        val similarRank = HashMap<String, Int>()
        similar.forEachIndexed { index, name -> artistsOf(name).forEach { similarRank.putIfAbsent(it, index) } }
        val scored = library.asSequence()
            .map { it to traits(it) }
            .filter { (_, t) -> t.key != seedTraits.key }
            .map { (song, t) ->
                val artists = artistsOf(t.artist)
                var score = 0.0
                when {
                    artists.any { it in seedArtists } -> score += SAME_ARTIST
                    else -> artists.mapNotNull(similarRank::get).minOrNull()?.let { rank ->
                        score += SIMILAR_ARTIST_TOP - (SIMILAR_ARTIST_TOP - SIMILAR_ARTIST_LAST) * rank / similar.size.coerceAtLeast(1)
                    }
                }
                if (seedGenres.isNotEmpty() && genresOf(t.genre).any { it in seedGenres }) score += SAME_GENRE
                if (seedTraits.album != null && t.album.equals(seedTraits.album, ignoreCase = true)) score += SAME_ALBUM
                val years = if (seedTraits.year != null && t.year != null) kotlin.math.abs(seedTraits.year - t.year) else null
                if (years != null) score += if (years <= CLOSE_YEARS) CLOSE_ERA else if (years <= NEAR_YEARS) NEAR_ERA else 0.0
                stat(song)?.let { played ->
                    score += LISTENED * (played.watchTimeMs / LISTENED_FULL_MS.toDouble()).coerceAtMost(1.0)
                    if (now - played.lastPlayedAt < JUST_HEARD_MS) score -= JUST_HEARD
                }
                Triple(song, t, score)
            }
            .filter { it.third >= MIN_SCORE }
            .map { (song, t, score) -> Triple(song, t, score + random.nextDouble() * JITTER) }
            .sortedByDescending { it.third }
            .toList()
        val perArtist = HashMap<String, Int>()
        val seedCap = (size / SEED_ARTIST_SHARE).coerceAtLeast(2)
        val otherCap = (size / OTHER_ARTIST_SHARE).coerceAtLeast(2)
        val picked = scored.filter { (_, t) ->
            val key = artistsOf(t.artist).firstOrNull() ?: ""
            val cap = if (key in seedArtists) seedCap else otherCap
            val taken = perArtist[key] ?: 0
            (taken < cap).also { if (it) perArtist[key] = taken + 1 }
        }.take(size)
        return spread(picked.map { it.first to it.second.artist }).map { it.first }
    }

    /** [songs] reordered so that no artist plays twice in a row where another can come between. */
    internal fun spread(songs: List<MediaStoreItem>): List<MediaStoreItem> = spread(songs.map { it to it.artist }).map { it.first }

    private fun <T> spread(songs: List<Pair<T, String?>>): List<Pair<T, String?>> {
        val left = songs.toMutableList()
        val out = ArrayList<Pair<T, String?>>(songs.size)
        while (left.isNotEmpty()) {
            val last = out.lastOrNull()?.let { artistsOf(it.second) }.orEmpty()
            val index = left.indexOfFirst { song -> artistsOf(song.second).none { it in last } }.takeIf { it >= 0 } ?: 0
            out += left.removeAt(index)
        }
        return out
    }

    private val ARTIST_SPLIT = Regex("""\s*(?:,|;|/|&|\bfeat\.?|\bft\.?|\bfeaturing\b)\s*""", RegexOption.IGNORE_CASE)
    private val GENRE_SPLIT = Regex("""\s*[,;/|]\s*""")

    internal fun artistsOf(text: String?): List<String> =
        text?.split(ARTIST_SPLIT)?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun genresOf(text: String?): Set<String> =
        text?.split(GENRE_SPLIT)?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    private const val SAME_ARTIST = 3.0
    private const val SIMILAR_ARTIST_TOP = 3.0
    private const val SIMILAR_ARTIST_LAST = 1.0
    private const val SAME_GENRE = 2.0
    private const val SAME_ALBUM = 0.5
    private const val CLOSE_YEARS = 3
    private const val NEAR_YEARS = 8
    private const val CLOSE_ERA = 1.0
    private const val NEAR_ERA = 0.5
    private const val LISTENED = 0.5
    private const val LISTENED_FULL_MS = 60 * 60_000L
    private const val JUST_HEARD = 2.0
    private const val JUST_HEARD_MS = 2 * 60 * 60_000L
    private const val MIN_SCORE = 1.5
    private const val JITTER = 1.5
    private const val SEED_ARTIST_SHARE = 4
    private const val OTHER_ARTIST_SHARE = 8
}

/** Artists like [artist], saved for a month so a radio asks the service once per artist. */
internal suspend fun similarArtistsOf(graph: AppGraph, artist: String?, log: Logger?): List<String> {
    val name = artist?.let { LocalRadio.artistsOf(it).firstOrNull() } ?: return emptyList()
    val cache = graph.playHistory?.screenCache
    val key = "similar-artists:$name"
    val now = Clock.System.now().toEpochMilliseconds()
    val savedAt = cache?.savedAt(key)
    if (savedAt != null && now - savedAt < SIMILAR_KEEP_MS) cache.read(key)?.let { saved -> return saved.lines().filter(String::isNotBlank) }
    val found = try {
        withTimeoutOrNull(SIMILAR_TIMEOUT_MS) { graph.playback.scrobbling.similarArtists(name, SIMILAR_COUNT) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "similar artists unavailable; the radio uses the library alone", e)
        null
    } ?: return emptyList()
    if (found.isNotEmpty()) cache?.write(key, found.joinToString("\n"))
    return found
}

/** The songs of a radio from [seed], or empty when the library has nothing like it. */
internal suspend fun localRadioSongs(graph: AppGraph, seed: MediaStoreItem, log: Logger?): List<MediaStoreItem> {
    val store = graph.mediaStore ?: return emptyList()
    val library = store.allItems()
    val stats = graph.playHistory?.localStats().orEmpty()
    val similar = similarArtistsOf(graph, seed.artist, log)
    return withContext(Dispatchers.Default) { LocalRadio.pick(seed, library, stats, similar, Clock.System.now().toEpochMilliseconds()) }
}

private const val SIMILAR_KEEP_MS = 30L * 24 * 60 * 60_000L
private const val SIMILAR_TIMEOUT_MS = 6_000L
private const val SIMILAR_COUNT = 50

/**
 * Starts a radio from a library song: [keepPlaying] keeps the song that plays now (the seed) and replaces what was
 * queued after it; otherwise the radio starts from the seed.
 */
@Composable
internal fun rememberLocalRadio(coordinator: PlaybackCoordinator): (MediaStoreItem, Boolean) -> Unit {
    val graph = coordinator.graph
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val log = remember(graph) { graph.logger?.fork("local-radio") }
    return remember(coordinator, scope, snackbar, log) {
        { seed, keepPlaying ->
            scope.launch {
                val songs = try {
                    localRadioSongs(graph, seed, log)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.captureError(TechnicalException("E60083", "a radio from a library song failed to start", cause = e))
                    snackbar(errorText("E60083").load())
                    return@launch
                }
                when {
                    songs.isEmpty() -> snackbar(getString(Res.string.radio_empty))
                    keepPlaying -> coordinator.continueWithRadio(songs)
                    else -> coordinator.playLocalRadio(seed, songs)
                }
            }
        }
    }
}
