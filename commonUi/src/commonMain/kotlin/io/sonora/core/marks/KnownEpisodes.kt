package io.sonora.core.marks

import io.sonora.core.spi.Episode
import io.sonora.core.spi.LatestEpisodes
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LatestEpisodesCodec
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

private typealias Episodes = List<Pair<Podcast, Episode>>

/** The newest episodes of the podcasts followed; the ones listed last while no feed can be read. */
suspend fun AppGraph.latestEpisodes(podcasts: PodcastFeature): Episodes = keptEpisodes("podcasts:known:latest") { podcasts.latest().orThrow() }

/** The episodes left halfway; out of reach of the feeds, the ones known or downloaded that still are. */
suspend fun AppGraph.startedEpisodes(podcasts: PodcastFeature): Episodes {
    val downloaded = downloadedEpisodes()
    val listed = try {
        keptEpisodes("podcasts:known:started") { podcasts.started().orThrow() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (downloaded.none { podcasts.isStarted(it.second) }) throw e
        logger?.fork("podcast-episodes")?.log(Logger.Level.WARN, "the episodes left halfway could not be read; only the downloaded ones are shown", e)
        emptyList()
    }
    return (listed + downloaded).distinctBy { it.second.audioUrl }.filter { podcasts.isStarted(it.second) }
}

/** The newest [max] episodes of the podcast at [feedUrl]; the ones listed last while its feed cannot be read. */
suspend fun AppGraph.episodesOf(podcasts: PodcastFeature, feedUrl: String, max: Int): Episodes = keptEpisodes("podcasts:known:$feedUrl") {
    val feed = podcasts.fetch(feedUrl)
    feed.episodes.take(max).map { feed.podcast to it }
}

private fun PodcastFeature.isStarted(episode: Episode) = stateOf(episode.audioUrl)?.let { !it.played && it.positionMs > 0 } == true

private fun LatestEpisodes.orThrow(): Episodes = episodes.ifEmpty { error?.let { throw it } ?: episodes }

private suspend fun AppGraph.keptEpisodes(key: String, read: suspend () -> Episodes): Episodes {
    val cache = playHistory?.screenCache
    val log = logger?.fork("podcast-episodes")
    val fresh = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val kept = cache?.read(key)?.let { LatestEpisodesCodec.decode(it) } ?: throw e
        log?.log(Logger.Level.WARN, "the episodes could not be read, showing the ones listed last", e)
        return kept
    }
    try {
        cache?.write(key, LatestEpisodesCodec.encode(fresh))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the episodes could not be kept for later", e)
    }
    return fresh
}
