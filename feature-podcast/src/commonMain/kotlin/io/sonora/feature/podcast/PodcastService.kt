package io.sonora.feature.podcast

import io.sonora.core.spi.Episode
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.LatestEpisodes
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.PodcastFeed
import io.sonora.core.spi.StreamActions
import io.sonora.core.spi.StreamItem
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** [PodcastFeature] over the settings store and the feeds themselves. */
internal class PodcastService(
    private val features: FeatureRegistry,
    settings: SettingsStore,
    scope: CoroutineScope,
    private val log: Logger?,
) : PodcastFeature {
    val store = PodcastStore(settings)
    private val tracker = PodcastProgress(features, store, scope, log)
    private val opening = MutableStateFlow<Podcast?>(null)
    private val latestLock = Mutex()
    private var feedsMemo: Triple<List<String>, TimeMark, LatestEpisodes>? = null

    override val subscriptions: Flow<List<Podcast>> get() = store.subscriptions
    override val progress: Flow<Map<String, EpisodeState>> get() = store.progress
    override val opened: StateFlow<Podcast?> = opening.asStateFlow()

    override fun subscriptionsNow(): List<Podcast> = store.subscriptionsNow()

    override suspend fun subscribeAll(podcasts: List<Podcast>): Int = store.subscribeAll(podcasts)

    override suspend fun refreshSubscriptions(onError: suspend (Exception) -> Unit) {
        val gate = Semaphore(4)
        coroutineScope {
            store.subscriptionsNow().forEach { podcast ->
                launch {
                    gate.withPermit {
                        try {
                            store.refresh(PodcastDirectory.fetch(podcast.feedUrl).podcast)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            onError(e)
                        }
                    }
                }
            }
        }
    }

    override suspend fun fetch(feedUrl: String): PodcastFeed = PodcastDirectory.fetch(feedUrl)

    override suspend fun search(term: String): List<Podcast> = PodcastDirectory.search(term)

    override suspend fun latest(): LatestEpisodes = known().let { known ->
        LatestEpisodes(known.episodes.groupBy { it.first.feedUrl }.values.flatMap { it.take(PER_PODCAST) }.sortedByDescending { it.second.publishedMs ?: 0L }.take(MAX_QUEUE), known.error)
    }

    override suspend fun started(): LatestEpisodes = known().let { known ->
        LatestEpisodes(known.episodes.filter { (_, episode) -> stateOf(episode.audioUrl)?.let { !it.played && it.positionMs > 0 } == true }, known.error)
    }

    /**
     * Each subscription's newest episodes and the ones played before, newest first. The Home's shelf and showcase ask at
     * once: one reading of the feeds serves both for a while.
     */
    private suspend fun known(): LatestEpisodes = latestLock.withLock {
        val feeds = store.subscriptionsNow().map { it.feedUrl }
        feedsMemo?.let { (keys, at, result) -> if (keys == feeds && at.elapsedNow() < LATEST_REUSE) return@withLock result }
        var firstError: Exception? = null
        val episodes = PodcastDirectory.latest(store.subscriptionsNow(), PER_PODCAST, { store.stateOf(it.audioUrl) != null }) { podcast, e ->
            log?.fork("podcasts")?.log(Logger.Level.WARN, "the feed of the podcast \"${podcast.title}\" could not be read", e)
            if (firstError == null) firstError = e
        }
        LatestEpisodes(episodes, firstError).also { feedsMemo = Triple(feeds, TimeSource.Monotonic.markNow(), it) }
    }

    override fun stateOf(audioUrl: String): EpisodeState? = store.stateOf(audioUrl)

    override suspend fun setState(audioUrl: String, state: EpisodeState?) = store.setState(audioUrl, state)

    override fun isEpisode(uri: String, artist: String?): Boolean = tracker.isEpisode(uri, artist)

    override fun play(episodes: List<Pair<Podcast, Episode>>, startIndex: Int) {
        val control = features.get<PlaybackControl>() ?: return
        tracker.track(episodes.map { it.second.audioUrl })
        control.playStreams(episodes.map { (podcast, episode) -> episode.toStream(podcast) }, startIndex)
    }

    /** What the app does with an episode beyond playing it; null before the app installs it. */
    val actions: StreamActions? get() = features.get<StreamActions>()

    /** The address of the stream playing now, if any. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val playingUrl: Flow<String?> =
        features.observe<PlaybackControl>().flatMapLatest { control -> control?.nowPlaying?.map { it?.streamUrl } ?: flowOf(null) }

    /** Adds [episodes] to the queue, after the playing entry when [next]. */
    fun queue(podcast: Podcast, episodes: List<Episode>, next: Boolean) {
        val actions = actions ?: return
        tracker.track(episodes.map { it.audioUrl })
        actions.queue(episodes.map { it.toStream(podcast) }, next)
    }

    /** Tells that [episodes] go into a playlist, which keeps their addresses alone. */
    fun keep(episodes: List<Episode>) = tracker.track(episodes.map { it.audioUrl })

    override fun open(podcast: Podcast) {
        opening.value = podcast
    }

    /** Takes the podcast [open] asked for, for the page that shows it. */
    fun takeOpened(): Podcast? = opening.value.also { opening.value = null }

    private companion object {
        val LATEST_REUSE = 1.minutes
    }
}

internal fun Episode.toStream(podcast: Podcast) = StreamItem(
    url = audioUrl,
    title = title,
    artist = podcast.title,
    album = podcast.author.ifEmpty { null },
    artworkUrl = imageUrl ?: podcast.imageUrl,
    durationMs = durationMs,
)

internal const val MAX_QUEUE = 50
internal const val PER_PODCAST = 10
