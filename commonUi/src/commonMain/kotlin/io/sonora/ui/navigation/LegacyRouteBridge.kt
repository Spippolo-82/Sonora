package io.sonora.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.spi.AppRoute
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicBrowse
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSection
import io.ymusic.ui.ChannelSession
import io.ymusic.ui.Deeplink
import io.ymusic.ui.FeedDetailSession
import io.ymusic.ui.FeedSession
import io.ymusic.ui.LibrarySearchSession
import io.ymusic.ui.LoginWebViewState
import io.ymusic.ui.MusicBrowsePrefix
import io.ymusic.ui.MusicBrowseSession
import io.ymusic.ui.Pager
import io.ymusic.ui.PlaylistDownloadSession
import io.ymusic.ui.PlaylistSession
import io.ymusic.ui.SearchSession
import io.ymusic.ui.parseDeeplink
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope

/**
 * A page pushed over a section. Each layer OWNS its screen state (loaded feed, scroll position,
 * query…) so lower layers survive intact under pushed ones.
 */
internal sealed interface AppLayer : AppRoute {
    class Search(val session: SearchSession) : AppLayer

    class LibrarySearch(val session: LibrarySearchSession) : AppLayer

    class Playlist(val session: PlaylistSession) : AppLayer

    class Channel(val session: ChannelSession) : AppLayer

    /** A generic "/feed/…" page (account history / all playlists) — plain feed, no detail chrome. */
    class Feed(val session: FeedDetailSession) : AppLayer

    class MusicBrowse(val session: MusicBrowseSession) : AppLayer

    /** Shares the playlist page's pager, so it owns nothing to close. */
    class PlaylistDownload(val session: PlaylistDownloadSession) : AppLayer

    /** A playlist of songs from any source ([io.sonora.core.spi.playlists.MixedPlaylists]). */
    class MixedPlaylist(val id: Long) : AppLayer

    class SmartPlaylist(val id: Long) : AppLayer

    /** An album, artist or playlist of a source with no pages of its own ([io.sonora.ui.sources.pages.SourceEntityPage]). */
    class SourceEntity(entity: CanonicalEntity) : AppLayer {
        var entity by mutableStateOf(entity)
    }

    /** The playlist import under way; its search is the process's and goes on once this closes. */
    data object PlaylistImport : AppLayer

    /** What was found for the import's playlist at [index]. */
    class ImportResult(val index: Int) : AppLayer

    /**
     * The YouTube sign-in browser; back walks the page's own history before popping it.
     * [switchAccount] opens YouTube's channel switcher instead, whose completion is its closing.
     */
    class Login(val state: LoginWebViewState, val switchAccount: Boolean = false) : AppLayer

    /** The in-app browser where the user clears a "captcha" bot challenge; closing it runs every caller's [retries]. */
    class Verify(val state: LoginWebViewState, val retries: MutableList<() -> Unit>) : AppLayer
}

/** The parent for anything opened on top of this layer; null for the root. */
internal val AppLayer.log: Logger?
    get() = when (this) {
        is AppLayer.Search -> session.log
        is AppLayer.Playlist -> session.log
        is AppLayer.Channel -> session.log
        is AppLayer.Feed -> session.log
        is AppLayer.MusicBrowse -> session.log
        is AppLayer.LibrarySearch, is AppLayer.Login, is AppLayer.Verify, is AppLayer.PlaylistDownload,
        is AppLayer.MixedPlaylist, is AppLayer.SmartPlaylist, is AppLayer.PlaylistImport, is AppLayer.ImportResult,
        is AppLayer.SourceEntity,
        -> null
    }

private fun AppLayer.close() = when (this) {
    is AppLayer.Search -> session.close()
    is AppLayer.Playlist -> session.close()
    is AppLayer.Channel -> session.close()
    is AppLayer.Feed -> session.close()
    is AppLayer.MusicBrowse -> session.close()
    is AppLayer.LibrarySearch, is AppLayer.Login, is AppLayer.Verify, is AppLayer.PlaylistDownload,
    is AppLayer.MixedPlaylist, is AppLayer.SmartPlaylist, is AppLayer.PlaylistImport, is AppLayer.ImportResult,
    is AppLayer.SourceEntity,
    -> Unit
}

/**
 * Opens the legacy screens as [AppLayer]s on [navigator]'s stacks. Navigation is url-driven: every
 * openable target carries an engine-composed app link that is routed on and round-tripped verbatim.
 */
internal class LegacyRouteBridge(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    val navigator: SonoraNavigator,
) {
    private fun parentLog(): Logger? = (navigator.top() as? AppLayer)?.log ?: graph.logger

    private fun push(layer: AppLayer, of: AppSection = navigator.section) = navigator.navigateTo(layer, of)

    /** Pops the current section's top layer and closes what it owns. */
    fun pop(): AppLayer? = (navigator.pop() as? AppLayer)?.also { it.close() }

    /** The feed pages open in any section. */
    fun openFeeds(): List<FeedSession> =
        navigator.state.value.stacks.values.flatten().filterIsInstance<AppLayer.Feed>().map { it.session.feed }

    fun openItem(item: YtFeedItem) {
        val url = item.url ?: return
        if (url.startsWith(MusicBrowsePrefix)) {
            // A music artist reuses the channel screen, fetching through ytmusic/browse.
            if (item.kind == YtFeedItem.KIND_CHANNEL) {
                push(
                    AppLayer.Channel(
                        ChannelSession(graph, scope, item, initialUrl = url, parentLog = parentLog()) { u, c, l ->
                            graph.engines.extractMusicBrowse(u, c, logger = l)
                        },
                    ),
                )
            } else {
                push(AppLayer.MusicBrowse(MusicBrowseSession(graph, scope, url, item, parentLog())))
            }
            return
        }
        when (item.kind) {
            YtFeedItem.KIND_PLAYLIST -> push(AppLayer.Playlist(PlaylistSession(graph, scope, url, item, parentLog())))
            YtFeedItem.KIND_CHANNEL -> push(AppLayer.Channel(ChannelSession(graph, scope, item, initialUrl = url, parentLog = parentLog())))
        }
    }

    /** An engine-composed deeplink (a shelf's "View all"); [title] seeds the page header while it loads. */
    fun openDeeplink(link: String, title: String?, of: AppSection = navigator.section) {
        val seed = { kind: String -> YtFeedItem(kind = kind, id = link, title = title.orEmpty(), url = link) }
        if (link.startsWith(MusicBrowsePrefix)) {
            push(AppLayer.MusicBrowse(MusicBrowseSession(graph, scope, link, seed(YtFeedItem.KIND_PLAYLIST), parentLog())), of)
            return
        }
        when (val target = parseDeeplink(link)) {
            is Deeplink.Playlist ->
                push(AppLayer.Playlist(PlaylistSession(graph, scope, target.url, seed(YtFeedItem.KIND_PLAYLIST), parentLog())), of)
            is Deeplink.Channel -> push(
                AppLayer.Channel(
                    ChannelSession(graph, scope, seed(YtFeedItem.KIND_CHANNEL), initialUrl = target.url, parentLog = parentLog()),
                ),
                of,
            )
            is Deeplink.Feed -> push(AppLayer.Feed(FeedDetailSession(graph, scope, target.url, title, parentLog())), of)
            null -> Unit // an older app meeting a newer bundle's scheme — the CTA is inert
        }
    }

    /** Search is single-instance: reopening it raises the existing layer with its query, results and scroll. */
    fun raiseSearch(of: AppSection = navigator.section, music: Boolean = false): AppLayer.Search =
        navigator.bringToFront(of, { it is AppLayer.Search }) {
            AppLayer.Search(if (music) SearchSession.music(graph, scope) else SearchSession.youtube(graph, scope))
        } as AppLayer.Search

    fun openSearch() {
        raiseSearch()
    }

    fun openMusicSearch() {
        raiseSearch(music = true)
    }

    /** The Library's own filter-as-you-type search over local files; none without a media store. */
    fun openLibrarySearch() {
        val store = graph.mediaStore ?: return
        navigator.bringToFront(predicate = { it is AppLayer.LibrarySearch }) { AppLayer.LibrarySearch(LibrarySearchSession(store)) }
    }

    /** Sign-in and the account switcher share one single-instance slot. */
    fun openLogin(switchAccount: Boolean = false) {
        navigator.bringToFront(predicate = { it is AppLayer.Login }) { AppLayer.Login(LoginWebViewState(), switchAccount) }
    }

    fun openVerify(retry: () -> Unit) {
        val layer = navigator.bringToFront(predicate = { it is AppLayer.Verify }) {
            AppLayer.Verify(LoginWebViewState(), mutableListOf())
        } as AppLayer.Verify
        layer.retries += retry
    }

    fun openPlaylistDownload(title: String, pager: Pager) =
        push(AppLayer.PlaylistDownload(PlaylistDownloadSession(title, pager, graph.quickDownload.value)))

    fun openMixedPlaylist(id: Long) = push(AppLayer.MixedPlaylist(id))

    fun openSmartPlaylist(id: Long) = push(AppLayer.SmartPlaylist(id))

    fun openSourceEntity(entity: CanonicalEntity) = push(AppLayer.SourceEntity(entity))

    fun openPlaylistImport() = push(AppLayer.PlaylistImport)

    fun openImportResult(index: Int) = push(AppLayer.ImportResult(index))
}
