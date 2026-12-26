package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.home.HomeLayoutSheet
import io.sonora.ui.home.HomeWelcome
import io.sonora.ui.home.MergedPick
import io.sonora.ui.home.MergedShowcase
import io.sonora.ui.home.ShelfLoading
import io.sonora.ui.home.ShelfPair
import io.sonora.ui.home.SourceFeedShelves
import io.sonora.ui.home.SourceHeader
import io.sonora.ui.home.YouTubeFeedShelf
import io.sonora.ui.home.homeRows
import io.sonora.ui.home.rememberSteady
import io.sonora.ui.library.MergedSort
import io.sonora.ui.server.AlbumShelf
import io.sonora.ui.server.recentlyPlayedAlbums
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.CanonicalOpener
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.mediaItemsByPlayHistoryCodes
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_customize
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.local_home_most_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

/** One active source on the merged Home; [key] is its menu key (youtube, youtube_music, local, podcasts, server:<id>). */
internal class MergedHomeSource(val key: String, val icon: ImageVector, val title: String)

private const val PICKS_PER_SOURCE = 4

/**
 * The Home of every active source at once: a showcase drawing from all of them, then each source's own shelves
 * under its name: servers, the device, podcasts, then YouTube and YouTube Music, then every other switched-on source's own Home feed.
 * A source's name opens its own Home.
 */
@Composable
internal fun MergedHomeScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sources: List<MergedHomeSource>,
    active: ActiveSources,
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
    onSeeAll: (String, LibraryAsk) -> Unit = { key, _ -> onOpenSource(key) },
    onOpenSources: () -> Unit = {},
    onAddServer: () -> Unit = onOpenSources,
    onPickFolder: () -> Unit = {},
    servers: List<ServerAccount> = emptyList(),
    opener: CanonicalOpener? = null,
) {
    val log = remember { graph.logger?.fork("merged-home") }
    val showServer = server != null && active.isOn(server.account)
    val showLocal = active.local && graph.mediaStore != null
    val podcasts = coordinator.podcasts
    val showPodcasts = active.podcasts && podcasts != null
    val showYouTube = active.youtube
    val showYouTubeMusic = active.youtubeMusic
    val playsYouTube = showYouTube || showYouTubeMusic
    val refresh = remember { ShelfRefresh() }
    LaunchedEffect(refresh) { graph.refreshRequests.collect { asked -> refresh.follow(asked) } }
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
        var localTop by remember(showLocal) { mutableStateOf(emptyList<LocalAlbum>()) }
        val scanning = LocalScanController.current?.running == true
        LaunchedEffect(showLocal, scanning) {
            val store = graph.mediaStore?.takeIf { showLocal && !scanning } ?: return@LaunchedEffect
            localAlbums = try {
                withContext(Dispatchers.IO) {
                    val songs = store.allItems()
                    val albums = localAlbums(songs)
                    val byName = albums.associateBy { it.name }
                    val top = graph.playHistory?.localTopChart()?.let { mediaItemsByPlayHistoryCodes(songs, it) }.orEmpty()
                    localTop = top.mapNotNull { it.album?.let(byName::get) }.distinct().take(HomeItemChoices.last())
                    albums
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "the merged home could not read the local albums", e)
                emptyList()
            }
        }
        val subscriptions by remember(podcasts) { podcasts?.subscriptions ?: flowOf(emptyList()) }
            .collectAsState(podcasts?.subscriptionsNow().orEmpty())
        val latest = if (podcasts != null && showPodcasts && subscriptions.isNotEmpty()) {
            val loaded = rememberCachedLoad("showcase:podcasts", LatestEpisodesCodec, subscriptions.map { it.feedUrl }.hashCode()) {
                val found = podcasts.latest()
                found.error?.takeIf { found.episodes.isEmpty() }?.let { throw it }
                found.episodes
            }
            loaded.value ?: if (loaded.error != null) emptyList() else null
        } else {
            emptyList()
        }

        val loadedServer = serverPicks
        val loadedLocal = localAlbums
        // One shuffle per Home: coming back to it, or the same lists read again, give the same picks.
        val shuffleSeed = rememberSaveable { Random.nextInt() }
        val newestPicks = remember(loadedServer, loadedLocal, latest) {
            if (loadedServer == null && loadedLocal == null && latest == null) {
                null
            } else {
                val lanes = listOf(
                    loadedServer.orEmpty().map { MergedPick.ServerPick(it) },
                    loadedLocal.orEmpty().shuffled(Random(shuffleSeed)).take(PICKS_PER_SOURCE).map { MergedPick.LocalPick(it) },
                    latest.orEmpty().distinctBy { it.first.feedUrl }.shuffled(Random(shuffleSeed)).take(PICKS_PER_SOURCE)
                        .map { (p, e) -> MergedPick.EpisodePick(p, e) },
                )
                (0 until PICKS_PER_SOURCE).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }
            }
        }
        val picksSettled = loadedServer != null && loadedLocal != null && latest != null
        val picks = rememberSteady(newestPicks, picksSettled, listOf(refresh.asked, showServer, showLocal, showPodcasts)) { it.key }

        val welcome = !playsYouTube && sources.all { it.key == AppSource.Local.key || it.key == AppSource.Podcasts.key } &&
            (!showLocal || loadedLocal?.isEmpty() == true) && (!showPodcasts || subscriptions.isEmpty())
        if (welcome) {
            HomeWelcome(graph.scanLibraryFolder, onAddServer, onPickFolder, onOpenSources, Modifier.padding(bottom = LocalMiniPlayerInset.current))
            return@CompositionLocalProvider
        }
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            TrackScroll { scroll.value > 0 }
            StaleShelvesNotice(refresh)
            val layout by remember(graph) { graph.settings.flow(AppSettings.homeLayout) }.collectAsStateWithLifecycle()
            val sourceOf: (HomeBlockSource) -> MergedHomeSource? = { kind ->
                when (kind) {
                    HomeBlockSource.Mixed -> null
                    HomeBlockSource.Server -> server?.let { s -> sources.firstOrNull { it.key == serverSourceKey(s.account) } }
                    HomeBlockSource.Local -> sources.firstOrNull { it.key == AppSource.Local.key }
                    HomeBlockSource.Podcasts -> sources.firstOrNull { it.key == AppSource.Podcasts.key }
                    HomeBlockSource.YouTube -> sources.firstOrNull { it.key == AppSource.YouTube.key }
                    HomeBlockSource.YouTubeMusic -> sources.firstOrNull { it.key == AppSource.YouTubeMusic.key }
                }
            }
            val available = buildMap {
                put(HomeBlockSource.Mixed, null)
                if (showServer) put(HomeBlockSource.Server, sourceOf(HomeBlockSource.Server)?.title)
                if (showLocal) put(HomeBlockSource.Local, sourceOf(HomeBlockSource.Local)?.title)
                if (showPodcasts) put(HomeBlockSource.Podcasts, sourceOf(HomeBlockSource.Podcasts)?.title)
                if (showYouTube) put(HomeBlockSource.YouTube, sourceOf(HomeBlockSource.YouTube)?.title)
                if (showYouTubeMusic) put(HomeBlockSource.YouTubeMusic, sourceOf(HomeBlockSource.YouTubeMusic)?.title)
            }
            val scrobbleAccounts by rememberScrobbleAccounts(graph)
            val listenBrainz = io.sonora.core.spi.ScrobbleService.ListenBrainz in scrobbleAccounts
            val offered: (HomeBlock) -> Boolean = { block ->
                when (block) {
                    HomeBlock.ListenBrainz, HomeBlock.ListenBrainzArtists -> listenBrainz
                    HomeBlock.ServerRecent -> server != null && AlbumSort.Recent in server.albumSorts
                    HomeBlock.ServerMostPlayed -> server != null && AlbumSort.MostPlayed in server.albumSorts
                    HomeBlock.Favorites -> showServer && server != null && AlbumSort.Starred in server.albumSorts
                    // The Favorites shelf shows the same albums.
                    HomeBlock.ServerStarred -> false
                    HomeBlock.ServerRandom -> server != null && AlbumSort.Random in server.albumSorts
                    HomeBlock.ServerRecentlyPlayed -> server != null && SongSort.RecentlyPlayed in server.songSorts
                    else -> block.youtubeTab?.let { it in youtubeTabs } ?: true
                }
            }
            val shown = remember(layout, available, server, listenBrainz, youtubeTabs) {
                parseHomeLayout(layout).filter { it.shown && it.block.source in available.keys && offered(it.block) }
            }
            val size by remember(graph) { graph.settings.flow(AppSettings.homeSize) }.collectAsStateWithLifecycle()
            val spacing by remember(graph) { graph.settings.flow(AppSettings.homeSpacing) }.collectAsStateWithLifecycle()
            var previous: HomeBlockSource? = null
            var first = true
            val visible = shown.filter { entry ->
                when (entry.block) {
                    HomeBlock.Showcase -> !picks.isNullOrEmpty()
                    HomeBlock.LocalRecent -> loadedLocal?.isEmpty() != true
                    HomeBlock.LocalMostPlayed -> localTop.isNotEmpty()
                    HomeBlock.PodcastLatest -> subscriptions.isNotEmpty()
                    else -> true
                }
            }
            val drawBlock: @Composable (HomeLayoutEntry, Boolean) -> Unit = { entry, atTop ->
                val block = entry.block
                val source = sourceOf(block.source)
                val seeAll: (LibraryAsk) -> () -> Unit = { ask -> { source?.let { onSeeAll(it.key, ask) } ?: Unit } }
                val openSource = seeAll(LibraryAsk(SearchKind.Albums))
                val openRecent = seeAll(LibraryAsk(SearchKind.Albums, sort = MergedSort.ADDED))
                val openMostPlayed = seeAll(LibraryAsk(SearchKind.Albums, sort = MergedSort.PLAYS))
                val count = entry.items
                val shelf = ShelfLayout(count, entry.rows, HomeSize.of(size).scale, HomeSpacing.of(spacing).gap)
                key(block) {
                    CompositionLocalProvider(LocalShelfLayout provides shelf) {
                        when (block) {
                            HomeBlock.Showcase -> picks?.let { MergedShowcase(graph, coordinator, server, it, onServerAlbum, onLocalAlbum, onPodcast, atTop) }
                            HomeBlock.QuickMixes -> QuickMixesRow(graph, coordinator, server, showServer, showLocal)
                            HomeBlock.Playlists -> HomePlaylistsShelf(graph, onSmartPlaylist, onMixedPlaylist, onDevicePlaylist, onPlaylists)
                            HomeBlock.ListenBrainzArtists -> ListenBrainzArtistsShelf(
                                graph,
                                coordinator,
                                LbArtistActions(server.takeIf { showServer }, showLocal, onServerArtist, onLocalArtist, onSearchOnline.takeIf { playsYouTube }),
                                onOpenSources,
                            )
                            HomeBlock.ListenBrainz -> ListenBrainzShelf(graph, coordinator, LbSources(server.takeIf { showServer }, showLocal, playsYouTube), onOpenSources)
                            HomeBlock.ServerRecent -> server?.let { AlbumShelf(it, AlbumSort.Recent, Res.string.server_home_recent, onServerAlbum, count, openRecent) }
                            HomeBlock.ServerMostPlayed -> server?.let { AlbumShelf(it, AlbumSort.MostPlayed, Res.string.server_home_most_played, onServerAlbum, count, openMostPlayed) }
                            HomeBlock.Favorites -> server?.let { s ->
                                AlbumShelf(s, AlbumSort.Starred, Res.string.server_home_starred, onServerAlbum, count) {
                                    onSeeAll(serverSourceKey(s.account), LibraryAsk(SearchKind.Albums, favorites = true))
                                }
                            }
                            HomeBlock.ServerStarred -> Unit
                            HomeBlock.ServerRandom -> server?.let { AlbumShelf(it, AlbumSort.Random, Res.string.server_home_random, onServerAlbum, count, openSource) }
                            HomeBlock.ServerRecentlyPlayed -> server?.let { s ->
                                AlbumShelf(s, block to count, Res.string.lib_recently_played, { recentlyPlayedAlbums(s, count) }, onServerAlbum, openSource)
                            }
                            HomeBlock.LocalRecent -> {
                                val recent = remember(loadedLocal) { loadedLocal?.sortedByDescending { it.addedAt }?.take(HomeItemChoices.last()) }
                                if (recent == null) {
                                    ShelfLoading()
                                } else {
                                    LocalAlbumShelf(stringResource(Res.string.local_home_recent), recent, onLocalAlbum, openRecent)
                                }
                            }
                            HomeBlock.LocalMostPlayed -> LocalAlbumShelf(stringResource(Res.string.local_home_most_played), localTop.take(count), onLocalAlbum, openMostPlayed)
                            HomeBlock.PodcastLatest -> FeatureHomeSection(graph, PODCAST_LATEST_SECTION)
                            HomeBlock.YouTubeShortcuts -> LazyRow(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val tabs = youtubeTabs.filter { it.music }
                                items(tabs.size, key = { tabs[it].key }) { index ->
                                    val tab = tabs[index]
                                    AppChip(stringResource(tab.label), selected = false) { onYouTubeTab(tab) }
                                }
                            }
                            else -> block.youtubeTab?.let { tab ->
                                YouTubeFeedShelf(graph, tab, stringResource(block.title), log, openYouTubeItem) { onYouTubeTab(tab) }
                            }
                        }
                    }
                }
            }
            homeRows(visible).forEach { row ->
                val block = row.first().block
                val source = sourceOf(block.source)
                if (source != null && block.source != previous) SourceHeader(source) { onOpenSource(source.key) }
                previous = block.source
                val atTop = first
                first = false
                if (row.size == 1) {
                    drawBlock(row.single(), atTop)
                } else {
                    // The playlists always have something to show, the favorites may turn out empty.
                    ShelfPair(row.indexOfFirst { it.block == HomeBlock.Playlists }, { drawBlock(row[0], false) }, { drawBlock(row[1], false) })
                }
            }
            if (opener != null) {
                val shownElsewhere = setOfNotNull(AppSource.YouTubeMusic.key, server?.takeIf { showServer }?.let { serverSourceKey(it.account) })
                SourceFeedShelves(graph, sources, shownElsewhere, servers, opener, onOpenSource)
            }
            var customizing by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                OutlinedButton(onClick = { customizing = true }) {
                    Icon(Symbols.Outlined.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.home_customize))
                }
            }
            if (customizing) HomeLayoutSheet(graph, available, { sourceOf(it)?.icon }, offered) { customizing = false }
        }
    }
}
