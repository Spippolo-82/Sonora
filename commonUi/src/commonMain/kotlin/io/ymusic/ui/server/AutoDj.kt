package io.ymusic.ui.server

import io.sonora.core.marks.activeSources
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.canStartRadio
import io.sonora.core.playback.makesRadio
import io.sonora.core.playback.similarTracks
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.SimilarTracksCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.sources.asks
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps a queue going: when fewer than [AppSettings.autoDjThreshold] songs are left after the current one, songs
 * like it are appended, [AppSettings.autoDjCount] at a time: the mix of the song's own source where that makes one,
 * else the same artist's and genre's songs from the source's library. Only a queue that would end does this;
 * repeat-all and a playlist with more pages don't.
 */
class AutoDj(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    private val player: Player = graph.player
    private val settings = graph.settings
    private val sources = graph.core.sources

    val enabled: StateFlow<Boolean> = settings.flow(AppSettings.autoDj)

    val server: StateFlow<MusicServer?> = graph.servers.accountFlow()
        .map { account -> account?.let { graph.servers.create(it) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Whether there is anything to draw from: a source that mixes songs or lists its whole library. */
    val available: StateFlow<Boolean> = sources.activeSources.map { list -> list.any { it.makesRadio } }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** Seeds already asked for, so a mix that adds nothing new isn't asked for again. */
    private val asked = ArrayDeque<String>()

    init {
        scope.launch {
            combine(
                enabled,
                sources.activeSources,
                player.queue,
                settings.flow(AppSettings.autoDjThreshold),
            ) { on, _, queue, threshold -> if (on) seedOf(queue, threshold) else null }
                .distinctUntilChanged()
                .collectLatest { seed -> if (seed != null) refill(seed) }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        settings.put(AppSettings.autoDj, on)
    }

    /** The song the next songs are picked from: [track] in its own source, [uri] where it plays from. */
    private data class Seed(val uri: String, val artist: String?, val track: MediaUri)

    private suspend fun seedOf(queue: QueueState, threshold: Int): Seed? {
        val current = queue.currentItem as? PlayableItem.LocalMedia ?: return null
        if (queue.loopMode == LoopMode.All || queue.more != null) return null
        if (queue.items.size - 1 - queue.currentIndex >= threshold.coerceIn(1, 10)) return null
        return seedOf(current)?.let { Seed(current.uri, current.artist, it) }
    }

    /** The song [item] is in its own source, or in the phone's library where that source makes no radio. */
    suspend fun seedOf(item: PlayableItem.LocalMedia): MediaUri? =
        graph.tracks.originOf(item)?.takeIf { it.sourceType != LocalSource.FILE_TYPE && sources.canStartRadio(it) }
            ?: item.mediaId?.let(LocalSource::trackUri)?.takeIf { sources.canStartRadio(it) }

    private suspend fun refill(seed: Seed) {
        if (seed.uri in asked) return
        asked.addLast(seed.uri)
        if (asked.size > ASKED_MAX) asked.removeFirst()
        val count = settings.flow(AppSettings.autoDjCount).value.coerceIn(1, 20)
        val items = try {
            pick(tiers(seed, count), count)
        } catch (e: CancellationException) {
            asked.remove(seed.uri)
            throw e
        } catch (e: Exception) {
            asked.remove(seed.uri)
            log?.fork("autodj", mapOf("source" to seed.track.sourceType))?.log(Logger.Level.WARN, "auto dj refill failed", e)
            return
        }
        if (items.isEmpty()) return
        withContext(Dispatchers.Main) {
            if ((player.queue.value.currentItem as? PlayableItem.LocalMedia)?.uri == seed.uri) player.add(items)
        }
    }

    /**
     * The candidates, best first: the seed's mix from its source, or its artist's, its genre's, then any songs of its
     * library. With [AppSettings.autoDjAllSources] the same artist's songs from the other sources join the first tier.
     */
    private suspend fun tiers(seed: Seed, count: Int): List<List<CanonicalTrack>> {
        val source = sources.sourceFor(seed.track) ?: return emptyList()
        val own = if (source.capability<SimilarTracksCapability>() != null) {
            val queued = player.queue.value.items.mapNotNullTo(HashSet()) { graph.tracks.originOf(it) }
            listOf(similarTracks(graph, seed.track, count * 2).filter { it.uri !in queued }.distinctBy { it.uri }.take(count))
        } else {
            libraryTiers(source, seed.track)
        }
        if (own.isEmpty() || !settings.flow(AppSettings.autoDjAllSources).value) return own
        val active = activeSources(graph)
        val others = sources.activeSources.value
            .filter { it !== source && active.asks(it, graph.servers.accounts()) && it.capability<LibraryTracksCapability>()?.wholeLibrary == true }
            .flatMap { byArtist(it, seed.artist, count) }
        return listOf(own.first() + others) + own.drop(1)
    }

    /** [source]'s songs by [artist], matched by name; none when it can't be reached. */
    private suspend fun byArtist(source: MusicSourceExtension, artist: String?, count: Int): List<CanonicalTrack> {
        val name = artist?.let(::keyOf)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val search = source.capability<SearchableCapability>()
        val catalog = source.capability<LibraryBrowsableCapability>()
        return try {
            if (source.sourceType == LocalSource.SOURCE_TYPE || search == null || catalog == null) {
                return graph.collections.songs(source).map { it.of.track }.filter { it.isBy(name) }
            }
            val found = search.search(artist, setOf(MediaEntityType.Artist), ARTISTS_FOUND).artists.firstOrNull { keyOf(it.name) == name } ?: return emptyList()
            catalog.artistAlbums(found.uri).shuffled().take(ARTIST_ALBUMS).flatMap { catalog.albumTracks(it.uri) }.shuffled().take(count * 2)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork("autodj", mapOf("source" to source.sourceType))?.log(Logger.Level.WARN, "a source's songs by the artist are unavailable", e)
            emptyList()
        }
    }

    /** [source]'s songs by the seed's artist, then its genre's, then any; none when [track] is not in its library. */
    private suspend fun libraryTiers(source: MusicSourceExtension, track: MediaUri): List<List<CanonicalTrack>> {
        val all = graph.collections.songs(source).map { it.of.track }
        return withContext(Dispatchers.Default) {
            val song = all.firstOrNull { it.uri == track } ?: return@withContext emptyList()
            val name = song.artists.firstOrNull()?.let { keyOf(it.name) }?.takeIf { it.isNotEmpty() }
            val genres = song.genres.map { it.trim().lowercase() }
            val candidates = all.filter { it.uri != track }
            listOf(
                if (name == null) emptyList() else candidates.filter { it.isBy(name) },
                candidates.filter { other -> other.genres.any { it.trim().lowercase() in genres } },
                candidates,
            )
        }
    }

    /** Up to [count] songs, a tier before the next and shuffled within it, none already queued; a song several
     *  sources hold is one, played from the phone. */
    private suspend fun pick(tiers: List<List<CanonicalTrack>>, count: Int): List<PlayableItem> {
        val queued = player.queue.value.items.mapTo(HashSet()) { songKey(it.displayTitle, (it as? PlayableItem.LocalMedia)?.artist ?: it.displaySubtitle) }
        val best = LinkedHashMap<String, Pair<Int, CanonicalTrack>>()
        tiers.forEachIndexed { tier, tracks ->
            tracks.forEach { track ->
                val key = songKey(track.title, track.artists.firstOrNull()?.name).ifEmpty { track.uri.toString() }
                if (key in queued) return@forEach
                val held = best[key]
                if (held == null || !held.second.isOnPhone && track.isOnPhone) best[key] = minOf(tier, held?.first ?: tier) to track
            }
        }
        val picked = best.values.groupBy { it.first }.entries.sortedBy { it.key }.flatMap { it.value.shuffled() }.map { it.second }.take(count)
        return if (picked.isEmpty()) emptyList() else graph.tracks.queue(picked).first
    }

    private val CanonicalTrack.isOnPhone get() = uri.sourceType == LocalSource.SOURCE_TYPE

    private fun CanonicalTrack.isBy(name: String): Boolean = artists.firstOrNull()?.let { keyOf(it.name) } == name

    private companion object {
        const val ASKED_MAX = 32
        const val ARTIST_ALBUMS = 4
        const val ARTISTS_FOUND = 20
        val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

        fun keyOf(text: String): String = text.lowercase().replace(NOT_WORD, "")

        /** Empty for a song whose title has no word to compare by. */
        fun songKey(title: String?, artist: String?): String =
            title?.let(::keyOf).orEmpty().let { if (it.isEmpty()) it else it + "|" + artist?.let(::keyOf).orEmpty() }
    }
}
