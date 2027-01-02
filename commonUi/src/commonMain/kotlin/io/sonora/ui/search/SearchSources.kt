package io.sonora.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.library.HitMenu
import io.sonora.ui.library.downloadedEpisodeHits
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadTask
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.search
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SearchSource
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.largestThumbUrl
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.search_source_failed
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** The downloaded episodes and subscriptions that match first, then Apple's directory; out of reach, the first two alone. */
internal fun podcastSearchSource(
    label: String,
    podcasts: PodcastFeature,
    downloads: DownloadService?,
    log: Logger?,
    playDownloads: (List<DownloadTask>, String) -> Unit,
    onOpen: (Podcast) -> Unit,
): SearchSource =
    SearchSource(AppSource.Podcasts.key, AppSource.Podcasts.icon, label) { query ->
        val subscribed = podcasts.subscriptionsNow()
            .filter { it.title.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true) }
        val episodes = downloads?.let { ServerOffline.downloadedStreams(it) }.orEmpty().asReversed().map { it.second }
            .filter { it.title.contains(query, ignoreCase = true) }
        val listed = try {
            podcasts.search(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (subscribed.isEmpty() && episodes.isEmpty()) throw e
            log?.fork("podcast-search")?.log(Logger.Level.WARN, "the podcast directory could not be searched; only what is on the device is shown", e)
            emptyList()
        }
        val found = listed.filter { hit -> subscribed.none { it.feedUrl == hit.feedUrl } }
        downloadedEpisodeHits(episodes, playDownloads) + (subscribed + found).map { podcast ->
            SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl, podcast = podcast) { onOpen(podcast) }
        }
    }

/** YouTube's first videos; its own chip shows the whole search. */
internal fun youtubeSearchSource(label: String, graph: AppGraph, coordinator: PlaybackCoordinator): SearchSource =
    SearchSource(AppSource.YouTube.key, AppSource.YouTube.icon, label) { query ->
        val page = graph.engines.search(query = query, logger = graph.logger?.fork("youtube-search"))
        page.sections.flatMap { it.items }
            .filter { it.kind == YtFeedItem.KIND_VIDEO }
            .distinctBy { it.id }
            .take(VIDEOS)
            .map { video ->
                val line = listOfNotNull(video.subtitleLine1, video.subtitleLine2).joinToString(" · ")
                SearchHit("y:video:${video.id}", SearchKind.Videos, AppSource.YouTube.key, video.title, line, video.thumbs.largestThumbUrl(), menu = HitMenu(youtube = video), rated = YouTubeSource.trackUri(video.id)) {
                    coordinator.playNow(video)
                }
            }
    }

private const val VIDEOS = 6

internal suspend fun playServerSongs(server: MusicServer, songs: List<ServerSong>, index: Int, graph: AppGraph, coordinator: PlaybackCoordinator) {
    try {
        val (items, start) = ServerOffline.queue(server, songs, index, graph.downloads)
        coordinator.playServer(items, start)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        graph.logger?.fork("unified-search")?.log(Logger.Level.WARN, "a found server song failed to play", e)
    }
}

/** A source whose search failed while the others answered: its name, then why, as a category or a code. */
@Composable
internal fun SourceFailedRow(source: SearchSource, error: Throwable?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Symbols.Outlined.ErrorOutline, null, tint = DesignColors.InkSecondary)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.search_source_failed, source.label),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            )
            Text(errorMessage(error?.errorCode() ?: "E60084"), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
        }
    }
}
