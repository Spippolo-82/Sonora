package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ArtImage
import io.ymusic.ui.AvailableOfflineMark
import io.ymusic.ui.DesignColors
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LocalAddToMixedPlaylist
import io.ymusic.ui.LocalAddToPlaylist
import io.ymusic.ui.LocalAvailableOffline
import io.ymusic.ui.LocalDownloadLauncher
import io.ymusic.ui.LocalGoToLibraryGroup
import io.ymusic.ui.LocalShareYoutube
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.LocalYtPlaylistActions
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ReorderDragState
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.a11yRowLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.markTargetOf
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_downloaded
import io.ymusic.ui.resources.a11y_now_playing
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_mixed
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.queue_removed
import io.ymusic.ui.resources.remove_from_queue
import io.ymusic.ui.spokenLength
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QueueRow(
    coordinator: PlaybackCoordinator,
    index: Int,
    item: io.ymusic.player.PlayableItem,
    current: Boolean,
    dragState: ReorderDragState,
    large: Boolean = false,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val dragging = dragState.draggingIndex == index
    val swipeState = rememberSwipeToDismissBoxState()
    val currentIndex by rememberUpdatedState(index)
    val showUndo = LocalUndoSnackbar.current
    val removedLabel = stringResource(Res.string.queue_removed)
    // Rows are keyed by position: once the swiped row is gone its slot shows the next item, so the
    // state must be back at Settled in the same frame.
    LaunchedEffect(swipeState.currentValue) {
        if (swipeState.currentValue != SwipeToDismissBoxValue.Settled) {
            coordinator.removeFromQueueUndoable(currentIndex)?.let { showUndo(removedLabel, it) }
            swipeState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    SwipeToDismissBox(
        swipeState,
        backgroundContent = {
            if (swipeState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    Modifier.fillMaxSize().background(DesignColors.SurfaceDim).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(Symbols.Outlined.Delete, null, Modifier.size(20.dp), tint = DesignColors.InkSecondary)
                }
            }
        },
        modifier = Modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) dragState.dragOffset else 0f },
        enableDismissFromEndToStart = false,
        gesturesEnabled = dragState.draggingIndex == null,
    ) {
        val swiping = swipeState.dismissDirection != SwipeToDismissBoxValue.Settled
        QueueRowContent(coordinator, index, item, current, dragState, large, dragging, swiping, focusRequester, modifier)
    }
}

@Composable
private fun QueueRowContent(
    coordinator: PlaybackCoordinator,
    index: Int,
    item: io.ymusic.player.PlayableItem,
    current: Boolean,
    dragState: ReorderDragState,
    large: Boolean,
    dragging: Boolean,
    swiping: Boolean,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val sub = listOfNotNull(item.displayDuration, item.displaySubtitle).joinToString(" · ")
    val playLabel = stringResource(Res.string.cd_play)
    val videoId = (item as? PlayableItem.YtMedia)?.videoId
    val offline = videoId != null && videoId in LocalAvailableOffline.current
    val label = listOfNotNull(
        if (current) stringResource(Res.string.a11y_now_playing) else null,
        item.displayTitle,
        item.displayDuration?.let { spokenLength(item.durationMs, it) },
        item.displaySubtitle,
        if (offline) stringResource(Res.string.a11y_downloaded) else null,
    ).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                when {
                    dragging -> Modifier.shadow(4.dp).background(DesignColors.SurfaceElevated)
                    swiping -> Modifier.background(DesignColors.Surface)
                    else -> Modifier
                },
            )
            .then(if (current) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(modifier)
            .clickable(role = Role.Button, onClickLabel = playLabel) { coordinator.player.playAt(index) }
            .a11yRowLabel(label)
            .padding(horizontal = 16.dp, vertical = if (large) 10.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (large) 12.dp else 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Symbols.Default.DragHandle,
            null,
            Modifier
                .align(Alignment.CenterVertically)
                .size(18.dp)
                .pointerInput(dragState, index) {
                    detectDragGestures(
                        onDragStart = { dragState.start(index) },
                        onDragEnd = dragState::end,
                        onDragCancel = dragState::end,
                    ) { change, amount ->
                        change.consume()
                        dragState.drag(amount.y)
                    }
                },
            tint = if (current) DesignColors.Accent else DesignColors.Outline,
        )
        Box(
            Modifier.size(if (large) 60.dp else 48.dp).clip(RoundedCornerShape(10.dp)).a11ySilent(),
            contentAlignment = Alignment.Center,
        ) {
            ArtImage(item.displayThumbnailUrl, RoundedCornerShape(10.dp)) {
                ThumbPlaceholder(Symbols.Outlined.Image, 18.dp)
            }
            if (offline) AvailableOfflineMark(Modifier.align(Alignment.TopStart))
        }
        Column(Modifier.weight(1f).a11ySilent()) {
            Text(
                item.displayTitle,
                style = TextStyle(
                    fontSize = if (large) 14.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (current) DesignColors.Accent else DesignColors.Ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    style = TextStyle(fontSize = if (large) 12.5.sp else 11.sp, color = DesignColors.InkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (large) 4.dp else 2.dp),
                )
            }
        }
        MoreMenu(queueItemActions(coordinator, index, item, current))
    }
}

/** A queue row's menu (the legacy app's queue item menu): a local file gets the song actions, a YouTube
 *  video the video ones; both can jump next in line or leave the queue. */
@Composable
private fun queueItemActions(coordinator: PlaybackCoordinator, index: Int, item: PlayableItem, current: Boolean): ItemActions {
    val player = coordinator.player
    val showUndo = LocalUndoSnackbar.current
    val removedLabel = stringResource(Res.string.queue_removed)
    val playNext = stringResource(Res.string.queue_next)
    val removeFromQueue = stringResource(Res.string.remove_from_queue)
    val addToPlaylistLabel = stringResource(Res.string.menu_add_to_playlist)
    val shareLabel = stringResource(Res.string.cd_share)
    val song by produceState<MediaStoreItem?>(null, item) {
        val mediaId = (item as? PlayableItem.LocalMedia)?.mediaId ?: return@produceState
        value = coordinator.graph.mediaStore?.findItem(mediaId)
    }
    val addSongToPlaylist = LocalAddToPlaylist.current
    val addToMixed = LocalAddToMixedPlaylist.current
    val addToMixedLabel = stringResource(Res.string.menu_add_to_mixed)
    val serverPlaylists = io.ymusic.ui.server.LocalServerPlaylists.current
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val goToGroup = LocalGoToLibraryGroup.current
    val goToArtist = stringResource(Res.string.menu_go_to_artist)
    val goToAlbum = stringResource(Res.string.menu_go_to_album)
    val shareYoutube = LocalShareYoutube.current
    val ytPlaylists = LocalYtPlaylistActions.current
    val downloadLauncher = LocalDownloadLauncher.current
    val startRadio = stringResource(Res.string.menu_start_radio)
    val download = stringResource(Res.string.cd_download)
    return ItemActions(
        buildList {
            val video = coordinator.downloadable(item)
            if (video != null) add(MenuEntry(startRadio, MenuIcons.Radio) { coordinator.playNow(video) })
            if (!current) {
                add(MenuEntry(playNext, MenuIcons.PlayNext) { player.moveToPlayNext(index) })
            }
            when (item) {
                is PlayableItem.LocalMedia -> {
                    val onServer = server
                    val serverSongId = onServer?.songIdOf(item.uri)
                    if (serverPlaylists != null && onServer != null && serverSongId != null) {
                        add(MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist) { serverPlaylists.open(onServer, listOf(serverSongId)) })
                    }
                }
                is PlayableItem.YtMedia -> Unit
            }
            when (item) {
                is PlayableItem.LocalMedia -> song?.let { local ->
                    if (addSongToPlaylist != null) add(MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist) { addSongToPlaylist(local) })
                    if (goToGroup != null) {
                        add(MenuEntry(goToArtist, MenuIcons.GoToArtist) { goToGroup(LibraryGroupKind.Artist, local) })
                        add(MenuEntry(goToAlbum, MenuIcons.GoToAlbum) { goToGroup(LibraryGroupKind.Album, local) })
                    }
                }
                is PlayableItem.YtMedia -> {
                    if (ytPlaylists != null) add(MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist) { ytPlaylists.addToPlaylist(item.videoId) })
                    if (video != null && downloadLauncher != null) add(MenuEntry(download, MenuIcons.Download) { downloadLauncher.launch(video) })
                    if (shareYoutube != null) add(MenuEntry(shareLabel, MenuIcons.Share) { shareYoutube(YtFeedItem.KIND_VIDEO, item.videoId) })
                }
            }
            if (addToMixed != null) add(MenuEntry(addToMixedLabel, MenuIcons.AddToMixed) { addToMixed { listOf(item) } })
            add(MenuEntry(removeFromQueue, MenuIcons.Remove) { coordinator.removeFromQueueUndoable(index)?.let { showUndo(removedLabel, it) } })
        },
        title = item.displayTitle,
        mark = markTargetOf(item, server),
        art = { item.displayThumbnailUrl },
    )
}
