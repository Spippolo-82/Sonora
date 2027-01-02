package io.sonora.core.marks

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.TrackDetailsCapability
import io.sonora.core.spi.TrackMix
import io.sonora.core.spi.TrackMixCapability
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.likedVideos
import io.sonora.ui.library.videosOf
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.otherSourceKey
import io.sonora.ui.sources.shows
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.otherSources
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.quick_mix_starred
import io.ymusic.ui.toLocalMedia
import io.ymusic.ui.toYtMedia
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/**
 * The user's favorite songs of every source, as the player queues them: up to [count] at random, of those the server
 * behind [listed] lists and those with a heart on this device. [shows] says which sources are on. A source that does
 * not answer is left out; its failure is thrown when nothing else is found.
 */
internal suspend fun favoriteItems(graph: AppGraph, listed: TrackMixCapability?, count: Int, shows: (MediaUri) -> Boolean): List<PlayableItem> {
    val log = graph.logger?.fork("favorites")
    var failure: Exception? = null
    suspend fun <T> orNull(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "$what could not be read; left out of the favorites", e)
        failure = failure ?: e
        null
    }

    val told = listed?.let { orNull("the server's favorites") { it.mixTracks(TrackMix.Favorites, count) } }.orEmpty().associateBy { it.uri }
    val videos = if (shows(YouTubeSource.trackUri(ANY_VIDEO))) orNull("the liked videos") { likedVideos(graph) }.orEmpty() else emptyMap()
    val marks = graph.marks.all()
    val kept = marks.likedUris().filter { it.entityType == MediaEntityType.Track && shows(it) && !graph.episodes.has(it) }
    val picked = (told.keys + videos.keys.map(YouTubeSource::trackUri) + kept)
        .filter { uri -> marks[SourceMarks.keyOf(uri)]?.let { it.liked || !it.likeWaiting } != false }
        .shuffled().take(count)

    val clips = orNull("the videos with a heart") {
        videosOf(graph, picked.filter { it.sourceType == YouTubeSource.SOURCE_TYPE }.map { it.entityId }, videos, log)
    }.orEmpty()
    val tracks = told + detailsOf(graph, picked.filter { it !in told && it.sourceType != YouTubeSource.SOURCE_TYPE && it.sourceType != LocalSource.FILE_TYPE }) { uri, load ->
        orNull("the song ${uri.entityId}") { load() }
    }
    val streamed = picked.mapNotNull(tracks::get)
    val queued = orNull("the songs' addresses") { streamed.map { it.uri }.zip(graph.tracks.items(streamed, graph.tracks.copies())).toMap() }.orEmpty()
    val items = picked.mapNotNull { uri ->
        when (uri.sourceType) {
            YouTubeSource.SOURCE_TYPE -> clips[uri.entityId]?.toYtMedia()
            LocalSource.FILE_TYPE -> withContext(Dispatchers.IO) { graph.mediaStore?.findItemByUri(Uri.parse(uri.entityId)) }?.toLocalMedia()
            else -> queued[uri]
        }
    }
    if (items.isEmpty()) failure?.let { throw it }
    return items
}

/** Up to [count] of the favorite songs of every source that is on, by title, as a list to browse: what [favoriteItems] draws from. */
suspend fun favoriteList(graph: AppGraph, count: Int = LIST_SIZE): MixedPlaylistSongs {
    val sources = graph.core.sources
    val active = activeSources(graph)
    val account = graph.servers.account()?.takeIf(active::isOn)
    val listed = account?.let { sources[ServerSource.SOURCE_TYPE, ServerSource.instanceId(it)]?.capability<TrackMixCapability>() }
        ?.takeIf { TrackMix.Favorites in it.mixes }
    val items = favoriteItems(graph, listed, count) { active.shows(graph, it) }.sortedBy { it.displayTitle.lowercase() }
    return MixedPlaylistSongs(getString(Res.string.quick_mix_starred), items, List(items.size) { null })
}

/** The sources that are on, outside the app's own screens. */
internal fun activeSources(graph: AppGraph): ActiveSources {
    val podcasts = graph.core.features.get<PodcastFeature>() != null && graph.settings.flow(AppSettings.podcastsEnabled).value
    val others = graph.core.sources.otherSources().map { otherSourceKey(it.sourceType, it.id) }
    return ActiveSources.of(graph.settings.flow(AppSettings.activeSources).value, ActiveSources.offered(graph.core.queries, podcasts, graph.servers.accounts(), others))
}

private suspend fun detailsOf(
    graph: AppGraph,
    uris: List<MediaUri>,
    attempt: suspend (MediaUri, suspend () -> CanonicalTrack?) -> CanonicalTrack?,
): Map<MediaUri, CanonicalTrack> = coroutineScope {
    val turns = Semaphore(LOOKUPS_AT_ONCE)
    uris.map { uri ->
        async {
            val source = graph.core.sources.offer<TrackDetailsCapability>(uri) ?: return@async null
            turns.withPermit { attempt(uri) { source.trackDetails(uri) } }?.let { uri to it }
        }
    }.awaitAll().filterNotNull().toMap()
}

private const val LIST_SIZE = 2000
private const val LOOKUPS_AT_ONCE = 6
private const val ANY_VIDEO = "any"
