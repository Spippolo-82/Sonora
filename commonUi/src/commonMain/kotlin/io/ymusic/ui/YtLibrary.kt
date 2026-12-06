package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractAccountLibrary
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.discover_yt_music
import io.ymusic.ui.resources.yt_library_guest
import io.ymusic.ui.resources.yt_library_youtube
import io.ymusic.ui.resources.ytmusic_library_empty
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

/**
 * The YouTube source's Library: the signed-in account's playlists, likes and history, and its YouTube Music library
 * beside them. [sessions] is Discover's feed cache, cleared with it on a locale or login change.
 */
@Composable
internal fun YtLibraryScreen(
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
        !profileReady -> CenteredBox { CircularProgressIndicator() }
        !signedIn -> LoginPreface(onLogin)
        else -> {
            var music by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeedChip(stringResource(Res.string.yt_library_youtube), selected = !music) { music = false }
                    FeedChip(stringResource(Res.string.discover_yt_music), selected = music) { music = true }
                }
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
                    FeedList(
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
}
