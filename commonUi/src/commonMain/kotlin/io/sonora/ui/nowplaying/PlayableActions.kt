package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.design.MenuEntry
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.playlistMenuEntries
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.LocalDownloadLauncher
import io.ymusic.ui.LocalShareYoutube
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.load
import io.ymusic.ui.rememberTrackActions
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.server.errorText
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What can be done with a song a list holds as the player queues it: menu entries, their kinds and the swipes. */
internal class PlayableActions(val entries: List<MenuEntry>, val kinds: Map<String, SwipeAction>, val swipe: Map<SwipeAction, () -> Unit>)

/** The actions of [item], a song or video of any source; [load] gives it as it plays now. */
@Composable
internal fun rememberPlayableActions(coordinator: PlaybackCoordinator, item: PlayableItem, load: suspend () -> PlayableItem): PlayableActions {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val adder = LocalPlaylistAdder.current
    val shareYoutube = LocalShareYoutube.current
    val downloadLauncher = LocalDownloadLauncher.current
    val source = rememberSourceSongActions(coordinator, item, keepPlaying = false)
    val nextLabel = stringResource(Res.string.queue_next)
    val lastLabel = stringResource(Res.string.queue_last)
    val radioLabel = stringResource(Res.string.menu_start_radio)
    val playlistLabel = stringResource(Res.string.menu_add_to_playlist)
    val downloadLabel = stringResource(Res.string.cd_download)
    val shareLabel = stringResource(Res.string.cd_share)

    fun queue(add: (List<PlayableItem>) -> Unit): () -> Unit = {
        scope.launch {
            try {
                add(listOf(load()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coordinator.graph.logger?.fork("playable-actions")?.log(Logger.Level.WARN, "a listed song could not be queued", e)
                snackbar(errorText(e).load())
            }
        }
    }

    val video = coordinator.downloadable(item)
    val next = queue { coordinator.player.addToPlayNext(it) }
    val last = queue { coordinator.player.add(it) }
    val radio = if (video != null) ({ coordinator.playNow(video) }) else source.radio
    val download = if (video != null) downloadLauncher?.let { { it.launch(video) } } else source.download
    val own = buildList {
        add(MenuEntry(nextLabel, MenuIcons.PlayNext, next))
        add(MenuEntry(lastLabel, MenuIcons.AddToQueue, last))
        radio?.let { add(MenuEntry(radioLabel, MenuIcons.Radio, it)) }
        addAll(playlistMenuEntries { listOf(load()) })
        download?.let { add(MenuEntry(downloadLabel, MenuIcons.Download, it)) }
        if (video != null && shareYoutube != null) add(MenuEntry(shareLabel, MenuIcons.Share) { shareYoutube(YtFeedItem.KIND_VIDEO, video.id) })
    }
    val entries = own + rememberTrackActions(coordinator.graph, item, own)
    return PlayableActions(
        entries,
        kinds = mapOf(
            nextLabel to SwipeAction.PlayNext,
            lastLabel to SwipeAction.AddToQueue,
            radioLabel to SwipeAction.Radio,
            playlistLabel to SwipeAction.AddToPlaylist,
            downloadLabel to SwipeAction.Download,
            shareLabel to SwipeAction.Share,
        ),
        swipe = buildMap {
            put(SwipeAction.PlayNext, next)
            put(SwipeAction.AddToQueue, last)
            radio?.let { put(SwipeAction.Radio, it) }
            adder?.let { put(SwipeAction.AddToPlaylist) { it.open { listOf(load()) } } }
            download?.let { put(SwipeAction.Download, it) }
            entries.firstOrNull { it.label == shareLabel }?.let { put(SwipeAction.Share, it.onClick) }
        },
    )
}
