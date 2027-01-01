package io.sonora.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaCard
import io.sonora.core.design.MediaCardSquare
import io.sonora.core.design.MediaCardWide
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.ShowcaseFactKind
import io.sonora.core.marks.markUri
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.ui.library.LocalCanonicalOpener
import io.sonora.ui.library.MenuSubject
import io.sonora.ui.library.collectionActions
import io.sonora.ui.library.youtubeMenu
import io.sonora.ui.server.rememberCover
import io.sonora.ui.widgets.HomeShelfHeader
import io.sonora.ui.youtube.squareThumb
import io.sonora.ui.youtube.subtitle
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.extractTrendingMusicFeed
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.Badges
import io.ymusic.ui.DiscoverTab
import io.ymusic.ui.FeedBadgeMarks
import io.ymusic.ui.HomeItemChoices
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalAlbum
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.LocalShareLink
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MergedHomeSource
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.Showcase
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseCoverShape
import io.ymusic.ui.ShowcaseSlide
import io.ymusic.ui.ThumbImage
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.YtFeedItemsCodec
import io.ymusic.ui.a11yRowLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.albumFacts
import io.ymusic.ui.feedItemLabel
import io.ymusic.ui.formatShortDate
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemActions
import io.ymusic.ui.itemPress
import io.ymusic.ui.load
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.musicFeed
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.merged_home_open_source
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.showcase_latest_episode
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.rememberShowcaseAlbumFavorite
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal sealed interface MergedPick {
    val key: String

    class ServerPick(val album: ServerAlbum) : MergedPick {
        override val key get() = "s:" + album.id
    }

    class LocalPick(val album: LocalAlbum) : MergedPick {
        override val key get() = "l:" + album.name + "|" + album.artist
    }

    class EpisodePick(val podcast: Podcast, val episode: Episode) : MergedPick {
        override val key get() = "e:" + episode.audioUrl
    }
}

// YouTube signs its playlist art URLs; a saved copy older than this shows broken images, so the refetch skips the engine's own day-long copy too.
private const val YouTubeArtLifetimeMs = 6 * 60 * 60 * 1000L

/** A YouTube feed's first videos and playlists, loading itself; a failure with nothing saved leaves it out, its tab shows the error. */
@Composable
internal fun YouTubeFeedShelf(
    graph: AppGraph,
    tab: DiscoverTab,
    title: String,
    log: Logger?,
    onItem: (YtFeedItem) -> Unit,
    onSeeAll: () -> Unit,
) {
    val loaded = rememberCachedLoad("youtube:${tab.key}", YtFeedItemsCodec, 0, maxSavedAgeMs = YouTubeArtLifetimeMs) {
        youTubeShelfItems(
            when (tab) {
                DiscoverTab.Home -> graph.engines.extractHomeFeed(logger = log)
                DiscoverTab.Music -> graph.engines.extractTrendingMusicFeed(logger = log, refresh = true)
                DiscoverTab.MusicHome -> graph.engines.extractMusicHome(null, log, refresh = true)
                else -> musicFeed(graph, tab, null, log)
            },
        )
    }
    val items = loaded.value
    when {
        items != null -> YouTubeShelf(title, items, onItem, onSeeAll)
        loaded.error == null -> ShelfLoading()
    }
}

@Composable
private fun YouTubeShelf(title: String, items: List<YtFeedItem>?, onItem: (YtFeedItem) -> Unit, onSeeAll: () -> Unit) {
    when {
        items.isNullOrEmpty() -> Unit
        else -> {
            HomeShelfHeader(title, onSeeAll)
            val scale = LocalShelfLayout.current.scale
            ShelfItems(items, key = { it.id }) { item ->
                val square = item.kind != YtFeedItem.KIND_VIDEO && item.squareThumb() || item.album
                MediaCard(
                    title = item.title,
                    width = (if (square) MediaCardSquare else MediaCardWide) * scale,
                    modifier = Modifier.itemPress({ onItem(item) }, youTubeMenu(item)).a11yRowLabel(feedItemLabel(item)),
                    subtitle = item.subtitle(),
                    aspectRatio = if (square) 1f else 16f / 9f,
                    contentModifier = Modifier.a11ySilent(),
                    overlay = {
                        Badges(item, Modifier.align(Alignment.BottomEnd).padding(6.dp), textSize = 11, iconSize = 14.dp)
                        FeedBadgeMarks(item)
                    },
                ) { shape -> ThumbImage(item.thumbs, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 32.dp) } }
            }
        }
    }
}

/** A video's own menu, or a playlist's as the Library gives it. */
@Composable
private fun youTubeMenu(item: YtFeedItem): ItemActions? {
    val playback = LocalPlayback.current ?: return null
    if (item.kind == YtFeedItem.KIND_VIDEO) return itemActions(item, playback)
    val subject = MenuSubject(item.title, item.subtitle(), item.markUri(), art = item.thumbs.lastOrNull()?.url)
    return collectionActions(playback.graph, playback, subject, youtubeMenu(playback.graph, item, LocalCanonicalOpener.current?.playlistDownload))
}

/** A YouTube feed's videos and playlists for a Home shelf. */
private fun youTubeShelfItems(page: YtFeedPage): List<YtFeedItem> = page.sections
    .flatMap { it.items }
    .filter { it.kind == YtFeedItem.KIND_VIDEO || it.kind == YtFeedItem.KIND_PLAYLIST }
    .distinctBy { it.id }
    .take(HomeItemChoices.last())

/** A source's name over its shelves: its icon on a tonal circle, the name as a heading; a tap opens the source. */
@Composable
internal fun SourceHeader(source: MergedHomeSource, onOpen: () -> Unit) {
    val label = stringResource(Res.string.merged_home_open_source, source.title)
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp).clickable(onClickLabel = label, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(source.icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Text(
            source.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { heading() },
        )
        Icon(Symbols.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ShelfLoading() {
    Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
}

@Composable
internal fun MergedShowcase(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    server: MusicServer?,
    picks: List<MergedPick>,
    onServerAlbum: (ServerAlbum) -> Unit,
    onLocalAlbum: (LocalAlbum) -> Unit,
    onPodcast: (Podcast) -> Unit,
    atTop: Boolean,
) {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var busy by remember { mutableStateOf(false) }
    fun playServerAlbum(album: ServerAlbum, shuffle: Boolean) {
        val s = server ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val songs = s.albumSongs(album.id)
                if (songs.isNotEmpty()) {
                    val start = if (shuffle) songs.indices.random() else 0
                    val (items, at) = ServerOffline.queue(s, songs, start, graph.downloads)
                    coordinator.playServer(items, at, shuffle)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("merged-home", mapOf("album" to album.id))?.log(Logger.Level.WARN, "the merged showcase's play failed", e)
                snackbar(io.ymusic.ui.server.errorText(e).load())
            } finally {
                busy = false
            }
        }
    }
    Showcase(picks, busy, key = { it.key }, atTop = atTop) { pick ->
        when (pick) {
            is MergedPick.ServerPick -> {
                val album = pick.album
                val cover = server?.let { rememberCover(it, album.coverId) }
                ShowcaseSlide(
                    title = album.name,
                    subtitle = album.artist,
                    facts = albumFacts(album.year, album.songCount, album.durationMs),
                    onOpen = { onServerAlbum(album) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = { playServerAlbum(album, false) }),
                    secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { playServerAlbum(album, true) }),
                    favorite = rememberShowcaseAlbumFavorite(server, album),
                    art = cover,
                ) { ArtImage(cover, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
            }
            is MergedPick.LocalPick -> {
                val album = pick.album
                val art = localArtUrl(album.songs.first())
                ShowcaseSlide(
                    title = album.name,
                    subtitle = album.artist,
                    facts = albumFacts(album.year, album.songs.size, album.songs.sumOf { it.durationMs ?: 0L }),
                    onOpen = { onLocalAlbum(album) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.cd_play), onClick = { coordinator.playLocal(album.songs, 0, shuffle = false) }),
                    secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { coordinator.playLocal(album.songs, album.songs.indices.random(), shuffle = true) }),
                    favorite = rememberShowcaseAlbumFavorite(album),
                    art = art,
                ) { ArtImage(art, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
            }
            is MergedPick.EpisodePick -> {
                val podcast = pick.podcast
                val episode = pick.episode
                val share = LocalShareLink.current
                val art = podcast.imageUrl ?: episode.imageUrl
                ShowcaseSlide(
                    title = podcast.title,
                    subtitle = episode.title,
                    facts = listOfNotNull(
                        episode.publishedMs?.let { ShowcaseFact(formatShortDate(it), ShowcaseFactKind.Date) },
                        ShowcaseFact.duration(episode.durationMs),
                        podcast.author.takeIf { it.isNotBlank() }?.let { ShowcaseFact(it, ShowcaseFactKind.Author) },
                    ),
                    onOpen = { onPodcast(podcast) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.showcase_latest_episode), onClick = {
                        coordinator.podcasts?.play(listOf(podcast to episode), 0)
                    }),
                    secondary = share?.let { s -> ShowcaseAction(Symbols.Outlined.Share, stringResource(Res.string.cd_share), onClick = { s(podcast.feedUrl) }) },
                    art = art,
                ) {
                    ArtImage(art, ShowcaseCoverShape) {
                        Icon(Symbols.Outlined.Podcasts, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    }
                }
            }
        }
    }
}
