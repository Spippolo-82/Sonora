package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractTrendingMusicFeed
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.podcast.Episode
import io.ymusic.ui.podcast.EpisodeCard
import io.ymusic.ui.podcast.EpisodeState
import io.ymusic.ui.podcast.Podcast
import io.ymusic.ui.podcast.rememberLatestEpisodes
import io.ymusic.ui.podcast.toPlayable
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.merged_home_open_source
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_see_all
import io.ymusic.ui.resources.showcase_episodes
import io.ymusic.ui.resources.showcase_latest_episode
import io.ymusic.ui.resources.tab_music
import io.ymusic.ui.server.AlbumShelf
import io.ymusic.ui.server.AlbumSort
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerAlbum
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.rememberCover
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One active source on the merged Home; [key] is its menu key (youtube, local, podcasts, server:<id>). */
internal class MergedHomeSource(val key: String, val icon: ImageVector, val title: String)

private sealed interface MergedPick {
    class ServerPick(val album: ServerAlbum) : MergedPick
    class LocalPick(val album: LocalAlbum) : MergedPick
    class EpisodePick(val podcast: Podcast, val episode: Episode) : MergedPick
}

private const val PICKS_PER_SOURCE = 4
private const val YOUTUBE_SHELF_SIZE = 12

/**
 * The Home of every active source at once: a showcase drawing from all of them, then each source's own shelves
 * under its name: servers, the device, podcasts, then YouTube. A source's name opens its own Home.
 */
@Composable
internal fun MergedHomeScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sources: List<MergedHomeSource>,
    server: MusicServer?,
    youtubeTabs: List<DiscoverTab>,
    onOpenSource: (String) -> Unit,
    onServerAlbum: (ServerAlbum) -> Unit,
    onLocalAlbum: (LocalAlbum) -> Unit,
    onPodcast: (Podcast) -> Unit,
    onYouTubeTab: (DiscoverTab) -> Unit,
    onYouTubeItem: (YtFeedItem) -> Unit,
) {
    val log = remember { graph.logger?.fork("merged-home") }
    val keys = sources.map { it.key }
    val showServer = server != null && serverSourceKey(server.account) in keys
    val showLocal = AppSource.Local.key in keys && graph.mediaStore != null
    val showPodcasts = AppSource.Podcasts.key in keys
    val showYouTube = AppSource.YouTube.key in keys
    var forYou by remember(showYouTube) { mutableStateOf(if (showYouTube) null else emptyList<YtFeedItem>()) }
    var trending by remember(showYouTube) { mutableStateOf(if (showYouTube) null else emptyList<YtFeedItem>()) }
    LaunchedEffect(showYouTube) {
        if (!showYouTube) return@LaunchedEffect
        forYou = youTubeShelf("the merged home could not load YouTube's home feed", log) {
            graph.engines.extractHomeFeed(logger = log)
        }
    }
    LaunchedEffect(showYouTube) {
        if (!showYouTube) return@LaunchedEffect
        trending = youTubeShelf("the merged home could not load YouTube's trending music", log) {
            graph.engines.extractTrendingMusicFeed(logger = log)
        }
    }

    var serverPicks by remember(server, showServer) { mutableStateOf(if (showServer) null else emptyList<ServerAlbum>()) }
    LaunchedEffect(server, showServer) {
        val s = server?.takeIf { showServer } ?: return@LaunchedEffect
        val sort = listOf(AlbumSort.Random, AlbumSort.Recent).firstOrNull { it in s.albumSorts }
        serverPicks = try {
            sort?.let { s.albums(it, start = 0, count = PICKS_PER_SOURCE) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The server's shelves below ask the same server and show its error with a retry.
            log?.log(Logger.Level.WARN, "the merged showcase could not list server albums", e)
            emptyList()
        }
    }
    var localAlbums by remember(showLocal) { mutableStateOf(if (showLocal) null else emptyList<LocalAlbum>()) }
    LaunchedEffect(showLocal) {
        val store = graph.mediaStore?.takeIf { showLocal } ?: return@LaunchedEffect
        localAlbums = try {
            withContext(Dispatchers.IO) { localAlbums(store.allItems()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the merged home could not read the local albums", e)
            emptyList()
        }
    }
    val podcastStore = coordinator.podcasts
    val subscriptions by podcastStore.subscriptions.collectAsState(podcastStore.subscriptionsNow())
    val (latest, latestFailed) = if (showPodcasts) rememberLatestEpisodes(graph, subscriptions) else (emptyList<Pair<Podcast, Episode>>() to null)

    val loadedServer = serverPicks
    val loadedLocal = localAlbums
    val picks = remember(loadedServer, loadedLocal, latest) {
        if (loadedServer == null || loadedLocal == null || latest == null) {
            null
        } else {
            val lanes = listOf(
                loadedServer.map { MergedPick.ServerPick(it) },
                loadedLocal.shuffled().take(PICKS_PER_SOURCE).map { MergedPick.LocalPick(it) },
                latest.distinctBy { it.first.feedUrl }.shuffled().take(PICKS_PER_SOURCE).map { (p, e) -> MergedPick.EpisodePick(p, e) },
            )
            (0 until PICKS_PER_SOURCE).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
        TrackScroll { false }
        if (picks != null) MergedShowcase(graph, coordinator, server, picks, onServerAlbum, onLocalAlbum, onPodcast)
        sources.sortedBy { source ->
            when (source.key) {
                AppSource.Local.key -> 1
                AppSource.Podcasts.key -> 2
                AppSource.YouTube.key -> 3
                else -> 0
            }
        }.forEach { source ->
            when {
                server != null && source.key == serverSourceKey(server.account) -> {
                    SourceHeader(source) { onOpenSource(source.key) }
                    listOf(AlbumSort.Recent to Res.string.server_home_recent, AlbumSort.MostPlayed to Res.string.server_home_most_played)
                        .filter { it.first in server.albumSorts }
                        .forEach { (sort, title) -> AlbumShelf(server, sort, title, onServerAlbum) { onOpenSource(source.key) } }
                }
                source.key == AppSource.Local.key && showLocal && loadedLocal?.isEmpty() != true -> {
                    SourceHeader(source) { onOpenSource(source.key) }
                    val recent = remember(loadedLocal) { loadedLocal?.sortedByDescending { it.addedAt }?.take(LOCAL_SHELF_SIZE) }
                    if (recent == null) {
                        ShelfLoading()
                    } else {
                        LocalAlbumShelf(stringResource(Res.string.local_home_recent), recent, onLocalAlbum) { onOpenSource(source.key) }
                    }
                }
                source.key == AppSource.Podcasts.key && subscriptions.isNotEmpty() -> {
                    SourceHeader(source) { onOpenSource(source.key) }
                    LatestEpisodesShelf(coordinator, latest, latestFailed, onPodcast)
                }
                source.key == AppSource.YouTube.key -> {
                    SourceHeader(source) { onOpenSource(source.key) }
                    if (forYou == null && trending == null) {
                        ShelfLoading()
                    } else {
                        YouTubeShelf(stringResource(Res.string.discover_for_you), forYou, onYouTubeItem) { onYouTubeTab(DiscoverTab.Home) }
                        YouTubeShelf(stringResource(Res.string.tab_music), trending, onYouTubeItem) { onYouTubeTab(DiscoverTab.Music) }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(youtubeTabs.size, key = { youtubeTabs[it].key }) { index ->
                            val tab = youtubeTabs[index]
                            AppChip(stringResource(tab.label), selected = false) { onYouTubeTab(tab) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeShelf(title: String, items: List<YtFeedItem>?, onItem: (YtFeedItem) -> Unit, onSeeAll: () -> Unit) {
    when {
        items.isNullOrEmpty() -> Unit
        else -> {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = ShelfTitleStyle, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
            }
            val noActions = remember { ItemActions(emptyList()) }
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(items.size, key = { items[it].id }) { index ->
                    val item = items[index]
                    FeedGridCard(item, noActions, onClick = { onItem(item) }, modifier = Modifier.width(260.dp))
                }
            }
        }
    }
}

/** A YouTube feed's videos and playlists for a Home shelf; a failure leaves the shelf out, its tab shows the error. */
private suspend fun youTubeShelf(failure: String, log: Logger?, load: suspend () -> YtFeedPage): List<YtFeedItem> = try {
    load().sections
        .flatMap { it.items }
        .filter { it.kind == YtFeedItem.KIND_VIDEO || it.kind == YtFeedItem.KIND_PLAYLIST }
        .distinctBy { it.id }
        .take(YOUTUBE_SHELF_SIZE)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, failure, e)
    emptyList()
}

/** A source's name over its shelves: its icon on a tonal circle, the name as a heading; a tap opens the source. */
@Composable
private fun SourceHeader(source: MergedHomeSource, onOpen: () -> Unit) {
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
private fun ShelfLoading() {
    Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
}

@Composable
private fun LatestEpisodesShelf(
    coordinator: PlaybackCoordinator,
    latest: List<Pair<Podcast, Episode>>?,
    failed: String?,
    onPodcast: (Podcast) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val progress by coordinator.podcasts.progress.collectAsState(emptyMap())
    when {
        latest == null -> ShelfLoading()
        latest.isEmpty() -> failed?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        }
        else -> {
            Text(
                stringResource(Res.string.podcast_latest),
                style = ShelfTitleStyle,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val shown = latest.take(LOCAL_SHELF_SIZE)
                items(shown.size, key = { shown[it].second.audioUrl }) { index ->
                    val (podcast, episode) = shown[index]
                    EpisodeCard(
                        podcast,
                        episode,
                        progress[episode.audioUrl],
                        onPlay = {
                            val queue = latest.drop(index).map { (p, e) -> e.toPlayable(p) }
                            coordinator.podcastProgress.track(queue.map { it.uri })
                            coordinator.playServer(queue, 0)
                        },
                        onOpenPodcast = { onPodcast(podcast) },
                        onTogglePlayed = { played ->
                            scope.launch { coordinator.podcasts.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MergedShowcase(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    server: MusicServer?,
    picks: List<MergedPick>,
    onServerAlbum: (ServerAlbum) -> Unit,
    onLocalAlbum: (LocalAlbum) -> Unit,
    onPodcast: (Podcast) -> Unit,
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
                snackbar(org.jetbrains.compose.resources.getString(io.ymusic.ui.server.errorText(e)))
            } finally {
                busy = false
            }
        }
    }
    Showcase(picks, busy) { pick ->
        when (pick) {
            is MergedPick.ServerPick -> {
                val album = pick.album
                val cover = server?.let { rememberCover(it, album.coverId) }
                ShowcaseSlide(
                    title = album.name,
                    subtitle = album.artist,
                    facts = listOfNotNull(album.year?.toString(), stringResource(Res.string.nd_song_count, album.songCount)).joinToString(" · "),
                    onOpen = { onServerAlbum(album) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = { playServerAlbum(album, false) }),
                    secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { playServerAlbum(album, true) }),
                ) { ArtImage(cover, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
            }
            is MergedPick.LocalPick -> {
                val album = pick.album
                ShowcaseSlide(
                    title = album.name,
                    subtitle = album.artist,
                    facts = listOfNotNull(album.year?.toString(), pluralStringResource(Res.plurals.n_songs, album.songs.size, album.songs.size)).joinToString(" · "),
                    onOpen = { onLocalAlbum(album) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.cd_play), onClick = { coordinator.playLocal(album.songs, 0, shuffle = false) }),
                    secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { coordinator.playLocal(album.songs, album.songs.indices.random(), shuffle = true) }),
                ) { ArtImage(localArtUrl(album.songs.first()), ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
            }
            is MergedPick.EpisodePick -> {
                val podcast = pick.podcast
                val episode = pick.episode
                ShowcaseSlide(
                    title = podcast.title,
                    subtitle = episode.title,
                    facts = podcast.author.takeIf { it.isNotBlank() },
                    onOpen = { onPodcast(podcast) },
                    primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.showcase_latest_episode), onClick = {
                        val queue = listOf(episode.toPlayable(podcast))
                        coordinator.podcastProgress.track(queue.map { it.uri })
                        coordinator.playServer(queue, 0)
                    }),
                    secondary = ShowcaseAction(Symbols.AutoMirrored.Outlined.List, stringResource(Res.string.showcase_episodes), onClick = { onPodcast(podcast) }),
                ) {
                    ArtImage(podcast.imageUrl ?: episode.imageUrl, ShowcaseCoverShape) {
                        Icon(Symbols.Outlined.Podcasts, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    }
                }
            }
        }
    }
}
