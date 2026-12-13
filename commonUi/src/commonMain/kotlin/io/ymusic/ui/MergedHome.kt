package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractTrendingMusicFeed
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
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
import io.ymusic.ui.resources.home_customize
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.merged_home_open_source
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.resources.server_see_all
import io.ymusic.ui.resources.showcase_episodes
import io.ymusic.ui.resources.showcase_latest_episode
import io.ymusic.ui.server.AlbumShelf
import io.ymusic.ui.server.AlbumSort
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerAlbum
import io.ymusic.ui.server.ServerArtist
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.SongSort
import io.ymusic.ui.server.recentlyPlayedAlbums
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

private const val PICKS_PER_SOURCE = 4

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
    onServerArtist: (ServerArtist) -> Unit = {},
    onLocalArtist: (MediaStoreItem) -> Unit = {},
    onSearchOnline: ((String) -> Unit)? = null,
    onSmartPlaylist: (Long) -> Unit = {},
    onMixedPlaylist: (Long) -> Unit = {},
    onDevicePlaylist: (Long, String) -> Unit = { _, _ -> },
    onPlaylists: () -> Unit = {},
) {
    val log = remember { graph.logger?.fork("merged-home") }
    val keys = sources.map { it.key }
    val showServer = server != null && serverSourceKey(server.account) in keys
    val showLocal = AppSource.Local.key in keys && graph.mediaStore != null
    val showPodcasts = AppSource.Podcasts.key in keys
    val showYouTube = AppSource.YouTube.key in keys
    val refresh = remember { ShelfRefresh() }
    LaunchedEffect(refresh) { graph.refreshRequests.collect { refresh.attempt++ } }
    val openYouTubeItem: (YtFeedItem) -> Unit = { item ->
        if (item.kind == YtFeedItem.KIND_VIDEO) coordinator.playNow(item) else onYouTubeItem(item)
    }
    CompositionLocalProvider(LocalShelfRefresh provides refresh) {
        val serverPicks = if (server != null && showServer) {
            val sort = listOf(AlbumSort.Random, AlbumSort.Recent).firstOrNull { it in server.albumSorts }
            // The server's shelves below ask the same server and show its error with a retry.
            val loaded = rememberCachedLoad("showcase:${server.account.id}", ServerAlbumsCodec, 0) {
                sort?.let { server.albums(it, start = 0, count = PICKS_PER_SOURCE) }.orEmpty()
            }
            loaded.value ?: if (loaded.error != null) emptyList() else null
        } else {
            emptyList()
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
            if (loadedServer == null && loadedLocal == null && latest == null) {
                null
            } else {
                val lanes = listOf(
                    loadedServer.orEmpty().map { MergedPick.ServerPick(it) },
                    loadedLocal.orEmpty().shuffled().take(PICKS_PER_SOURCE).map { MergedPick.LocalPick(it) },
                    latest.orEmpty().distinctBy { it.first.feedUrl }.shuffled().take(PICKS_PER_SOURCE).map { (p, e) -> MergedPick.EpisodePick(p, e) },
                )
                (0 until PICKS_PER_SOURCE).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            TrackScroll { false }
            StaleShelvesNotice(refresh)
            val layout by remember(graph) { graph.settings.flow(AppSettings.homeLayout) }.collectAsStateWithLifecycle()
            val sourceOf: (HomeBlockSource) -> MergedHomeSource? = { kind ->
                when (kind) {
                    HomeBlockSource.Mixed -> null
                    HomeBlockSource.Server -> server?.let { s -> sources.firstOrNull { it.key == serverSourceKey(s.account) } }
                    HomeBlockSource.Local -> sources.firstOrNull { it.key == AppSource.Local.key }
                    HomeBlockSource.Podcasts -> sources.firstOrNull { it.key == AppSource.Podcasts.key }
                    HomeBlockSource.YouTube -> sources.firstOrNull { it.key == AppSource.YouTube.key }
                }
            }
            val available = buildMap {
                put(HomeBlockSource.Mixed, null)
                if (showServer) put(HomeBlockSource.Server, sourceOf(HomeBlockSource.Server)?.title)
                if (showLocal) put(HomeBlockSource.Local, sourceOf(HomeBlockSource.Local)?.title)
                if (showPodcasts) put(HomeBlockSource.Podcasts, sourceOf(HomeBlockSource.Podcasts)?.title)
                if (showYouTube) put(HomeBlockSource.YouTube, sourceOf(HomeBlockSource.YouTube)?.title)
            }
            val scrobbleAccounts by coordinator.scrobbling.accounts.collectAsState(emptyMap())
            val listenBrainz = io.ymusic.ui.scrobble.ScrobbleService.ListenBrainz in scrobbleAccounts
            val offered: (HomeBlock) -> Boolean = { block ->
                when (block) {
                    HomeBlock.ListenBrainz, HomeBlock.ListenBrainzArtists -> listenBrainz
                    HomeBlock.ServerRecent -> server != null && AlbumSort.Recent in server.albumSorts
                    HomeBlock.ServerMostPlayed -> server != null && AlbumSort.MostPlayed in server.albumSorts
                    HomeBlock.ServerStarred -> server != null && AlbumSort.Starred in server.albumSorts
                    HomeBlock.ServerRandom -> server != null && AlbumSort.Random in server.albumSorts
                    HomeBlock.ServerRecentlyPlayed -> server != null && SongSort.RecentlyPlayed in server.songSorts
                    else -> true
                }
            }
            val shown = remember(layout, available, server, listenBrainz) {
                parseHomeLayout(layout).filter { it.shown && it.block.source in available.keys && offered(it.block) }
            }
            val size by remember(graph) { graph.settings.flow(AppSettings.homeSize) }.collectAsStateWithLifecycle()
            val spacing by remember(graph) { graph.settings.flow(AppSettings.homeSpacing) }.collectAsStateWithLifecycle()
            var previous: HomeBlockSource? = null
            shown.forEach { entry ->
                val block = entry.block
                val source = sourceOf(block.source)
                val visible = when (block) {
                    HomeBlock.Showcase -> !picks.isNullOrEmpty()
                    HomeBlock.LocalRecent -> loadedLocal?.isEmpty() != true
                    HomeBlock.PodcastLatest -> subscriptions.isNotEmpty()
                    else -> true
                }
                if (!visible) return@forEach
                if (source != null && block.source != previous) SourceHeader(source) { onOpenSource(source.key) }
                previous = block.source
                val openSource = { source?.let { onOpenSource(it.key) } ?: Unit }
                val count = entry.items
                val shelf = ShelfLayout(count, entry.rows, HomeSize.of(size).scale, HomeSpacing.of(spacing).gap)
                CompositionLocalProvider(LocalShelfLayout provides shelf) {
                    when (block) {
                        HomeBlock.Showcase -> picks?.let { MergedShowcase(graph, coordinator, server, it, onServerAlbum, onLocalAlbum, onPodcast) }
                        HomeBlock.QuickMixes -> QuickMixesRow(graph, coordinator, server, showServer, showLocal)
                        HomeBlock.Playlists -> HomePlaylistsShelf(graph, onSmartPlaylist, onMixedPlaylist, onDevicePlaylist, onPlaylists)
                        HomeBlock.ListenBrainzArtists -> ListenBrainzArtistsShelf(
                            graph,
                            coordinator,
                            LbArtistActions(server.takeIf { showServer }, showLocal, onServerArtist, onLocalArtist, onSearchOnline.takeIf { showYouTube }),
                        )
                        HomeBlock.ListenBrainz -> ListenBrainzShelf(graph, coordinator, LbSources(server.takeIf { showServer }, showLocal, showYouTube))
                        HomeBlock.ServerRecent -> server?.let { AlbumShelf(it, AlbumSort.Recent, Res.string.server_home_recent, onServerAlbum, count, openSource) }
                        HomeBlock.ServerMostPlayed -> server?.let { AlbumShelf(it, AlbumSort.MostPlayed, Res.string.server_home_most_played, onServerAlbum, count, openSource) }
                        HomeBlock.ServerStarred -> server?.let { AlbumShelf(it, AlbumSort.Starred, Res.string.server_home_starred, onServerAlbum, count, openSource) }
                        HomeBlock.ServerRandom -> server?.let { AlbumShelf(it, AlbumSort.Random, Res.string.server_home_random, onServerAlbum, count, openSource) }
                        HomeBlock.ServerRecentlyPlayed -> server?.let { s ->
                            AlbumShelf(s, block to count, Res.string.lib_recently_played, { recentlyPlayedAlbums(s, count) }, onServerAlbum, openSource)
                        }
                        HomeBlock.LocalRecent -> {
                            val recent = remember(loadedLocal) { loadedLocal?.sortedByDescending { it.addedAt }?.take(HomeItemChoices.last()) }
                            if (recent == null) {
                                ShelfLoading()
                            } else {
                                LocalAlbumShelf(stringResource(Res.string.local_home_recent), recent, onLocalAlbum, openSource)
                            }
                        }
                        HomeBlock.PodcastLatest -> LatestEpisodesShelf(coordinator, latest, latestFailed, onPodcast)
                        HomeBlock.YouTubeShortcuts -> LazyRow(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(youtubeTabs.size, key = { youtubeTabs[it].key }) { index ->
                                val tab = youtubeTabs[index]
                                AppChip(stringResource(tab.label), selected = false) { onYouTubeTab(tab) }
                            }
                        }
                        else -> block.youtubeTab?.let { tab ->
                            YouTubeFeedShelf(graph, tab, stringResource(block.title), log, openYouTubeItem) { onYouTubeTab(tab) }
                        }
                    }
                }
            }
            var customizing by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                OutlinedButton(onClick = { customizing = true }) {
                    Icon(Symbols.Outlined.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.home_customize))
                }
            }
            if (customizing) HomeLayoutDialog(graph, available, offered) { customizing = false }
        }
    }
}

/** A YouTube feed's first videos and playlists, loading itself; a failure with nothing saved leaves it out, its tab shows the error. */
@Composable
private fun YouTubeFeedShelf(
    graph: AppGraph,
    tab: DiscoverTab,
    title: String,
    log: Logger?,
    onItem: (YtFeedItem) -> Unit,
    onSeeAll: () -> Unit,
) {
    val loaded = rememberCachedLoad("youtube:${tab.key}", YtFeedItemsCodec, 0) {
        youTubeShelfItems(
            when (tab) {
                DiscoverTab.Home -> graph.engines.extractHomeFeed(logger = log)
                DiscoverTab.Music -> graph.engines.extractTrendingMusicFeed(logger = log)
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
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = ShelfTitleStyle, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
            }
            val noActions = remember { ItemActions(emptyList()) }
            val scale = LocalShelfLayout.current.scale
            ShelfItems(items, key = { it.id }, horizontalPadding = 12.dp, gapTrim = 8.dp) { item ->
                FeedGridCard(item, noActions, onClick = { onItem(item) }, modifier = Modifier.width(260.dp * scale))
            }
        }
    }
}

/** A YouTube feed's videos and playlists for a Home shelf. */
private fun youTubeShelfItems(page: YtFeedPage): List<YtFeedItem> = page.sections
    .flatMap { it.items }
    .filter { it.kind == YtFeedItem.KIND_VIDEO || it.kind == YtFeedItem.KIND_PLAYLIST }
    .distinctBy { it.id }
    .take(HomeItemChoices.last())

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
            ShelfItems(latest.withIndex().toList(), key = { it.value.second.audioUrl }) { (index, pair) ->
                val (podcast, episode) = pair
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
    Showcase(picks, busy, key = { it.key }) { pick ->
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
