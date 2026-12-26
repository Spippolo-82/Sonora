package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.sonora.ui.youtube.ExploreFeed
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractAccountLibrary
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.yt_library_guest
import io.ymusic.ui.resources.ytmusic_library_empty
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

/**
 * The signed-in account's Library on YouTube, its playlists, likes and history, or with [music] on YouTube Music.
 * [sessions] is Discover's feed cache, cleared with it on a locale or login change.
 */
@Composable
internal fun YtLibraryScreen(
    music: Boolean,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sessions: MutableMap<String, FeedSession>,
    localeEpoch: Int,
    loginEpoch: Int,
    scope: CoroutineScope,
    signedIn: Boolean,
    profileReady: Boolean,
    account: YtAccountInfo?,
    onLogin: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchAccount: () -> Unit,
    onOpen: ((YtFeedItem) -> Unit)?,
    onDeeplink: ((link: String, title: String?) -> Unit)?,
) {
    when {
        graph.guest -> EmptyState(stringResource(Res.string.yt_library_guest), onReload = null)
        !profileReady -> CenteredBox { PageLoadingIndicator() }
        !signedIn -> LoginPreface(onLogin)
        else -> {
            val key = if (music) "MusicLibrary" else "AccountLibrary"
            val session = remember(key, localeEpoch, loginEpoch) {
                sessions.getOrPut(key) {
                    val log = graph.logger?.fork(key)
                    FeedSession(scope, log) { continuation ->
                        if (music) {
                            graph.engines.extractMusicLibrary(continuation, log)
                        } else {
                            graph.engines.extractAccountLibrary(continuation = continuation, logger = log)
                        }
                    }.also { it.pager.refresh() }
                }
            }
            if (music) {
                ExploreFeed(
                    session.pager,
                    coordinator,
                    emptyMessage = stringResource(Res.string.ytmusic_library_empty),
                    onOpen = onOpen,
                    listState = session.listState,
                    onDeeplink = onDeeplink,
                )
            } else {
                AccountLibraryScreen(session, coordinator, account, onSignOut, onSwitchAccount, onOpen, onDeeplink)
            }
        }
    }
}
