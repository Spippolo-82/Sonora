package io.sonora.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.observeOffers
import io.sonora.core.spi.offers
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAccount
import io.sonora.ui.library.LibraryPlaylistEdits
import io.sonora.ui.library.YouTubeItemRoutes
import io.sonora.ui.library.localLibrarySource
import io.sonora.ui.library.podcastLibrarySource
import io.sonora.ui.library.serverLibrarySource
import io.sonora.ui.library.sourceLibrary
import io.sonora.ui.library.youtubeKinds
import io.sonora.ui.library.youtubeMusicLibrarySource
import io.sonora.ui.library.youtubeVideoLibrarySource
import io.sonora.ui.search.podcastSearchSource
import io.sonora.ui.search.youtubeSearchSource
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.OtherSource
import io.sonora.ui.sources.asks
import io.sonora.ui.sources.menuKeyOf
import io.sonora.ui.sources.pages.rememberSourceActions
import io.ymusic.download.DownloadTask
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.DrawerSource
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchSource
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.errorText
import io.ymusic.ui.icon
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.mixed_playlist_label
import io.ymusic.ui.resources.smart_desc
import io.ymusic.ui.serverSourceKey
import io.ymusic.ui.smartPlaylistSongs
import io.ymusic.ui.sourceTitle
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException

/** Where the merged Search and Library land when one of their hits is opened. */
internal class ShellSourceRoutes(
    val revealServer: (ServerReveal) -> Unit,
    val goToLocalGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
    val openDevicePlaylist: (Long, String) -> Unit,
    val openDeviceFolder: (Long) -> Unit,
    val openMixedPlaylist: (Long) -> Unit,
    val openSmartPlaylist: (Long) -> Unit,
    /** The common page of an album, artist or playlist whose source has none of its own. */
    val openEntity: (CanonicalEntity) -> Unit,
    val openItem: (YtFeedItem) -> Unit,
    val downloadPlaylist: ((YtFeedItem) -> Unit)?,
    val revealPodcast: (Podcast) -> Unit,
    val showPodcasts: (LibraryPage) -> Unit,
) {
    /** The same routes, each calling [leave] first: for what is drawn over the pages, such as Now Playing. */
    fun leaving(leave: () -> Unit) = ShellSourceRoutes(
        revealServer = { leave(); revealServer(it) },
        goToLocalGroup = { kind, song -> leave(); goToLocalGroup(kind, song) },
        openDevicePlaylist = { id, name -> leave(); openDevicePlaylist(id, name) },
        openDeviceFolder = { leave(); openDeviceFolder(it) },
        openMixedPlaylist = { leave(); openMixedPlaylist(it) },
        openSmartPlaylist = { leave(); openSmartPlaylist(it) },
        openEntity = { leave(); openEntity(it) },
        openItem = { leave(); openItem(it) },
        downloadPlaylist = downloadPlaylist?.let { download -> { leave(); download(it) } },
        revealPodcast = { leave(); revealPodcast(it) },
        showPodcasts = { leave(); showPodcasts(it) },
    )
}

/** The active server, as the merged Search and Library query it, with the title the menu gives it. */
internal class ShellServer(val server: MusicServer, val label: String) {
    val key: String get() = serverSourceKey(server.account)
}

@Composable
internal fun shellServer(server: MusicServer?, servers: List<ServerAccount>): ShellServer? =
    server?.let { ShellServer(it, sourceTitle(AppSource.Server, it.account, servers)) }

/** The menu's sources: the app's own, then every added server and the [others]; [currentKey] is the one whose pages are shown. */
@Composable
internal fun drawerSources(
    active: ActiveSources,
    servers: List<ServerAccount>,
    signedIn: Boolean,
    account: YtAccountInfo?,
    others: List<OtherSource>,
    currentKey: String?,
): List<DrawerSource> = buildList {
    active.appSources.forEach { entry ->
        val subtitle = if (AppSource.onYouTubeAccount(entry.key) && signedIn) account?.let { it.name ?: it.handle ?: it.email } else null
        add(DrawerSource(entry.key, entry.icon, stringResource(entry.label), subtitle, active.isOn(entry.key), entry.key == currentKey))
    }
    servers.forEach { account ->
        val key = serverSourceKey(account)
        add(
            DrawerSource(
                key, account.kind.icon, sourceTitle(AppSource.Server, account, servers),
                listOfNotNull(account.kind.label, account.username).joinToString(" · "),
                active.isOn(key), key == currentKey,
            ),
        )
    }
    others.forEach { add(DrawerSource(it.key, it.icon, it.name, null, active.isOn(it.key), it.key == currentKey)) }
}

/** The opener of what the fan-outs found, on the routes of the latest composition; a failure shows in the snackbar. */
@Composable
internal fun rememberCanonicalOpener(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    scope: CoroutineScope,
    servers: List<ServerAccount>,
    routes: ShellSourceRoutes,
): CanonicalOpener {
    val snackbar = LocalSnackbar.current
    val latest by rememberUpdatedState(routes)
    return remember(graph, coordinator, scope, servers, snackbar) { CanonicalOpener(graph, coordinator, scope, servers, { latest }, snackbar) }
}

/** Plays the downloaded episodes from the one with the id given; a failure shows in the snackbar. */
@Composable
private fun rememberPlayDownloads(graph: AppGraph, coordinator: PlaybackCoordinator, scope: CoroutineScope): (List<DownloadTask>, String) -> Unit {
    val snackbar = LocalSnackbar.current
    return { tasks, id ->
        scope.launch {
            try {
                coordinator.playDownloads(tasks, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = TechnicalException("E60095", "downloaded episodes failed to play from the Library", cause = e)
                graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, failure.message.orEmpty(), failure)
                snackbar(errorText(failure.code).load())
            }
        }
    }
}

/**
 * What the Search tab queries, in the menu's order: every switched-on source offering search, asked together by
 * [SearchFanOut], and the podcasts, which search on their own.
 */
@Composable
internal fun shellSearchSources(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    active: ActiveSources,
    servers: List<ServerAccount>,
    others: List<OtherSource>,
    podcasts: PodcastFeature?,
    routes: ShellSourceRoutes,
): List<SearchSource> {
    val queries = graph.core.queries
    val searchable by remember(queries) { queries.observeOffers<SearchableCapability>() }
        .collectAsStateWithLifecycle(queries.offers<SearchableCapability>().map { it.source })
    val keys = searchable.filter { active.asks(it, servers) }.mapNotNull { menuKeyOf(it, servers) }.toSet()
    val localLabel = stringResource(AppSource.Local.label)
    val podcastsLabel = stringResource(AppSource.Podcasts.label)
    val playDownloads = rememberPlayDownloads(graph, coordinator, rememberCoroutineScope())
    val youtubeLabel = stringResource(AppSource.YouTube.label)
    val youtubeMusicLabel = stringResource(AppSource.YouTubeMusic.label)
    return buildList {
        servers.forEach { account ->
            val key = serverSourceKey(account)
            if (key in keys) add(SearchSource(key, account.kind.icon, sourceTitle(AppSource.Server, account, servers)))
        }
        others.filter { it.key in keys }.forEach { add(SearchSource(it.key, it.icon, it.name)) }
        if (AppSource.Local.key in keys) add(SearchSource(AppSource.Local.key, AppSource.Local.icon, localLabel))
        if (active.podcasts && podcasts != null) add(podcastSearchSource(podcastsLabel, podcasts, graph.downloads, graph.logger, playDownloads, routes.revealPodcast))
        if (AppSource.YouTubeMusic.key in keys) add(SearchSource(AppSource.YouTubeMusic.key, AppSource.YouTubeMusic.icon, youtubeMusicLabel))
        if (active.youtube) add(youtubeSearchSource(youtubeLabel, graph, coordinator))
    }
}

/** What the merged Library lists: every active source, in the menu's order. */
@Composable
internal fun shellLibrarySources(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    scope: CoroutineScope,
    active: ActiveSources,
    others: List<OtherSource>,
    server: ShellServer?,
    signedIn: Boolean,
    podcasts: PodcastFeature?,
    podcastsTab: LibraryTabSlot?,
    routes: ShellSourceRoutes,
    opener: CanonicalOpener,
): List<LibrarySource> {
    val localLabel = stringResource(AppSource.Local.label)
    val playlistEdits = remember { LibraryPlaylistEdits() }
    val snackbar = LocalSnackbar.current
    val playDownloads = rememberPlayDownloads(graph, coordinator, scope)
    val mixedLabel = stringResource(Res.string.mixed_playlist_label)
    val smartLabel = stringResource(Res.string.smart_desc)
    val podcastsLabel = stringResource(AppSource.Podcasts.label)
    val youtubeLabel = stringResource(AppSource.YouTube.label)
    val youtubeMusicLabel = stringResource(AppSource.YouTubeMusic.label)
    val scanning = LocalScanController.current?.running == true
    val localVideos by produceState(false, graph.mediaStore, scanning) {
        val store = graph.mediaStore ?: return@produceState
        value = withContext(Dispatchers.IO) { store.allItems().any { it.videoCodec != null } }
    }
    val markedYouTube by remember(graph) { graph.marks.changes().map { it.youtubeKinds() }.distinctUntilChanged() }.collectAsState(emptySet())
    val youtubeRoutes = YouTubeItemRoutes(routes.openItem, routes.downloadPlaylist, opener::youTubeItem)
    val actions = rememberSourceActions(graph, coordinator)
    val otherLibraries = others.map { other ->
        other.key to { sourceLibrary(other, graph, coordinator, playlistEdits, routes.openEntity) { tracks, index -> actions.play(tracks, index) } }
    }
    return active.build(
        server?.key to {
            server?.let { serverLibrarySource(it.key, it.label, it.server, graph, coordinator, scope, routes.revealServer, playlistEdits) }
        },
        AppSource.Local.key to {
            graph.mediaStore?.let { store ->
                localLibrarySource(
                    localLabel,
                    store,
                    coordinator,
                    mixed = graph.mixedPlaylists,
                    mixedLabel = mixedLabel,
                    onMixed = routes.openMixedPlaylist,
                    smart = graph.smartPlaylists,
                    smartLabel = smartLabel,
                    smartSongs = { id -> smartPlaylistSongs(graph, id)?.items.orEmpty() },
                    onSmart = routes.openSmartPlaylist,
                    onPlaylist = routes.openDevicePlaylist,
                    onGroup = routes.goToLocalGroup,
                    onFolder = routes.openDeviceFolder,
                    edits = playlistEdits,
                    serverRefs = graph.serverRefs,
                    listened = { graph.playHistory?.localStats()?.mapValues { it.value.watchTimeMs }.orEmpty() },
                    videos = localVideos,
                )
            }
        },
        AppSource.YouTubeMusic.key to { if (signedIn || markedYouTube.isNotEmpty()) youtubeMusicLibrarySource(youtubeMusicLabel, graph, youtubeRoutes, signedIn, markedYouTube) else null },
        AppSource.YouTube.key to { if (signedIn) youtubeVideoLibrarySource(youtubeLabel, graph, coordinator, routes.openItem, routes.downloadPlaylist) else null },
        AppSource.Podcasts.key to { podcasts?.let { podcastLibrarySource(podcastsLabel, it, podcastsTab, routes.showPodcasts, routes.revealPodcast, graph.downloads, playDownloads) } },
        *otherLibraries.toTypedArray(),
    )
}
