package io.sonora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import io.sonora.ui.playlists.imports.ImportResultPage
import io.sonora.ui.playlists.imports.PlaylistImportPage
import io.sonora.ui.sources.pages.SourceEntityPage
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ChannelDetailScreen
import io.ymusic.ui.FeedDetailScreen
import io.ymusic.ui.GoToRequest
import io.ymusic.ui.LibrarySearchScreen
import io.ymusic.ui.MixedPlaylistScreen
import io.ymusic.ui.MusicBrowsePrefix
import io.ymusic.ui.MusicDetailScreen
import io.ymusic.ui.Pager
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaylistDetailScreen
import io.ymusic.ui.PlaylistDownloadScreen
import io.ymusic.ui.SearchScreen
import io.ymusic.ui.SmartPlaylistScreen
import io.ymusic.ui.YtLoginScreen
import io.ymusic.ui.YtVerifyScreen
import kotlin.concurrent.Volatile

/**
 * Hands a [GoToRequest] synchronously to the composed app shell, which always handles it with
 * its current state. Dropped while no shell is composed.
 */
internal class GoToRouter {
    @Volatile
    private var handler: ((GoToRequest) -> Unit)? = null

    fun tryEmit(request: GoToRequest): Boolean {
        val current = handler ?: return false
        current(request)
        return true
    }

    fun bind(handle: (GoToRequest) -> Unit): () -> Unit {
        handler = handle
        return { if (handler === handle) handler = null }
    }
}

/** Binds [handle] to [router] for as long as this composes, always calling its latest version. */
@Composable
internal fun GoToHandler(router: GoToRouter, handle: (GoToRequest) -> Unit) {
    val latest by rememberUpdatedState(handle)
    DisposableEffect(router) {
        val unbind = router.bind { latest(it) }
        onDispose { unbind() }
    }
}

/** What the pushed pages call back into the shell for. */
internal class LayerActions(
    val graph: AppGraph,
    val coordinator: PlaybackCoordinator,
    val routes: LegacyRouteBridge,
    val onBack: () -> Unit,
    val onPlaylistDownload: ((title: String, pager: Pager) -> Unit)?,
    val onSearchOnline: (String) -> Unit,
    /** Opens the one Search on YouTube's results. */
    val onSearch: () -> Unit,
    /** The sign-in browser's gate passed; the account switcher never calls it, its closing is its signal. */
    val onLoginComplete: () -> Unit,
)

/** The screen of a pushed [layer], keyed by the layer so its state goes with it. */
@Composable
internal fun LayerScreen(layer: AppLayer, actions: LayerActions) {
    val graph = actions.graph
    val coordinator = actions.coordinator
    val routes = actions.routes
    val onBack = actions.onBack
    val openSearch: () -> Unit = actions.onSearch
    val openMusicSearch: () -> Unit = routes::openMusicSearch
    val openItem = routes::openItem
    val openDeeplink: (String, String?) -> Unit = { link, title -> routes.openDeeplink(link, title) }
    key(layer) {
        when (layer) {
            is AppLayer.Search -> SearchScreen(
                graph,
                coordinator,
                onBack = onBack,
                onOpen = openItem,
                session = layer.session,
                onDeeplink = openDeeplink,
            )
            is AppLayer.LibrarySearch -> LibrarySearchScreen(layer.session, coordinator, onBack = onBack, onSearchOnline = actions.onSearchOnline)
            is AppLayer.Playlist -> PlaylistDetailScreen(
                coordinator,
                layer.session,
                onBack = onBack,
                onSearch = openSearch,
                onDownload = actions.onPlaylistDownload,
            )
            is AppLayer.MixedPlaylist -> MixedPlaylistScreen(graph, coordinator, layer.id, onBack = onBack)
            is AppLayer.SmartPlaylist -> SmartPlaylistScreen(graph, coordinator, layer.id, onBack = onBack)
            is AppLayer.SourceEntity -> SourceEntityPage(
                graph,
                coordinator,
                layer.entity,
                open = routes::openSourceEntity,
                onEdited = { layer.entity = it },
                onBack = onBack,
            )
            is AppLayer.PlaylistImport -> PlaylistImportPage(graph, onOpen = routes::openImportResult, onPlaylist = routes::openMixedPlaylist, onBack = onBack)
            is AppLayer.ImportResult -> ImportResultPage(
                graph,
                layer.index,
                onCreated = { id ->
                    onBack()
                    routes.openMixedPlaylist(id)
                },
                onBack = onBack,
            )
            is AppLayer.PlaylistDownload -> PlaylistDownloadScreen(graph, layer.session, onBack = onBack)
            is AppLayer.Channel -> ChannelDetailScreen(
                coordinator,
                layer.session,
                onBack = onBack,
                // A music artist page's search is music search, not YouTube.
                onSearch = if (layer.session.url.startsWith(MusicBrowsePrefix)) openMusicSearch else openSearch,
                onOpen = openItem,
                onDeeplink = openDeeplink,
            )
            is AppLayer.Feed -> FeedDetailScreen(
                coordinator,
                layer.session,
                onBack = onBack,
                onSearch = openSearch,
                onOpen = openItem,
                onDeeplink = openDeeplink,
            )
            is AppLayer.MusicBrowse -> MusicDetailScreen(
                coordinator,
                layer.session,
                onBack = onBack,
                onSearch = openMusicSearch,
                onOpen = openItem,
                onDeeplink = openDeeplink,
                onDownload = actions.onPlaylistDownload,
            )
            is AppLayer.Login -> YtLoginScreen(
                graph,
                layer.state,
                onBack = onBack,
                onComplete = actions.onLoginComplete,
                switchAccount = layer.switchAccount,
            )
            is AppLayer.Verify -> YtVerifyScreen(graph, layer.state, onDone = onBack)
        }
    }
}
