package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.design.MenuEntry
import io.sonora.ui.widgets.PlayingBandPadding
import io.sonora.ui.widgets.playingBand
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ArtImage
import io.ymusic.ui.AvailableOfflineMark
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LocalAddToPlaylist
import io.ymusic.ui.LocalAvailableOffline
import io.ymusic.ui.LocalDownloadLauncher
import io.ymusic.ui.LocalGoToLibraryGroup
import io.ymusic.ui.LocalQueueSwipeSetting
import io.ymusic.ui.LocalShareYoutube
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.LocalYtPlaylistActions
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ReorderDragState
import io.ymusic.ui.SelectionCheck
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.a11yRowLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.multiSelectGesture
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_downloaded
import io.ymusic.ui.resources.a11y_now_playing
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.downloads_action_select
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.queue_removed
import io.ymusic.ui.resources.remove_from_queue
import io.ymusic.ui.selectedItemFill
import io.ymusic.ui.spokenLength
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * One row of the play queue: the same [MediaRow] as a song list's, the playing one on a tonal band, the swipes the
 * settings give a queue's row, the song menu's actions in the user's order and a handle at the end to reorder.
 */
@Composable
internal fun QueueRow(
    coordinator: PlaybackCoordinator,
    index: Int,
    item: PlayableItem,
    current: Boolean,
    dragState: ReorderDragState,
    large: Boolean = false,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
    selection: MultiSelection<Int>? = null,
) {
    val dragging = dragState.draggingIndex == index
    val actions = queueItemActions(coordinator, index, item, current, onSelect = selection?.let { { it.start(index) } })
    SwipeActionsRow(
        if (selection?.active == true) emptyMap() else actions.swipe,
        modifier = Modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) dragState.dragOffset else 0f },
        setting = LocalQueueSwipeSetting.current,
        enabled = dragState.draggingIndex == null,
    ) {
        QueueRowContent(coordinator, index, item, current, actions, dragState, large, dragging, selection, focusRequester, modifier)
    }
}

@Composable
private fun QueueRowContent(
    coordinator: PlaybackCoordinator,
    index: Int,
    item: PlayableItem,
    current: Boolean,
    actions: ItemActions,
    dragState: ReorderDragState,
    large: Boolean,
    dragging: Boolean,
    selection: MultiSelection<Int>?,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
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
    val selecting = selection?.active == true
    val selected = selection != null && index in selection.selected
    val gesture = if (selection == null) {
        Modifier.clickable(role = Role.Button, onClickLabel = playLabel) { coordinator.player.playAt(index) }
    } else {
        Modifier.multiSelectGesture(
            selecting = selecting,
            selected = selected,
            shape = CurrentShape,
            requestFocus = selection.focusTarget == index,
            onFocusRequested = selection::focusHandled,
            onToggle = { selection.toggle(index) },
            onStartSelection = { selection.start(index) },
            onClick = { coordinator.player.playAt(index) },
        )
    }
    MediaRow(
        title = item.displayTitle,
        modifier = Modifier
            .then(if (dragging) Modifier.shadow(4.dp, CurrentShape).background(MaterialTheme.colorScheme.surfaceContainerHighest, CurrentShape) else Modifier)
            .then(
                if (selected) {
                    Modifier.padding(horizontal = 8.dp).clip(CurrentShape).background(selectedItemFill())
                } else {
                    Modifier.playingBand(current)
                },
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(modifier)
            .then(gesture)
            .a11yRowLabel(label),
        subtitle = item.displaySubtitle,
        lead = MediaRowLead.Art { shape ->
            ArtImage(item.displayThumbnailUrl, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) }
            if (offline) AvailableOfflineMark(Modifier.align(Alignment.TopStart))
        },
        playing = current,
        duration = item.displayDuration,
        contentPadding = if (current || selected) PlayingBandPadding else MediaRowPadding,
        contentModifier = Modifier.a11ySilent(),
    ) {
        if (selecting) {
            SelectionCheck(selected)
            return@MediaRow
        }
        MoreMenu(actions)
        Icon(
            Symbols.Default.DragHandle,
            null,
            Modifier
                .size(if (large) 48.dp else 40.dp)
                .pointerInput(dragState, index) {
                    detectDragGestures(
                        onDragStart = { dragState.start(index) },
                        onDragEnd = dragState::end,
                        onDragCancel = dragState::end,
                    ) { change, amount ->
                        change.consume()
                        dragState.drag(amount.y)
                    }
                }
                .padding(10.dp),
            tint = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        )
    }
}

private val CurrentShape = RoundedCornerShape(16.dp)

/** A queue row's menu (the legacy app's queue item menu): a local file gets the song actions, a YouTube
 *  video the video ones; both can jump next in line or leave the queue. */
@Composable
private fun queueItemActions(coordinator: PlaybackCoordinator, index: Int, item: PlayableItem, current: Boolean, onSelect: (() -> Unit)?): ItemActions {
    val selectLabel = stringResource(Res.string.downloads_action_select)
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
    val playlistAdder = io.sonora.ui.playlists.LocalPlaylistAdder.current
    val playlistEntries = io.sonora.ui.playlists.playlistMenuEntries { listOf(item) }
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
    val remove = { coordinator.removeFromQueueUndoable(index)?.let { showUndo(removedLabel, it) }; Unit }
    val onServer = server
    val localSong = song
    val addToPlaylistAction: (() -> Unit)? = if (playlistAdder != null) ({ playlistAdder.open { listOf(item) } }) else when (item) {
        is PlayableItem.LocalMedia -> {
            val serverSongId = onServer?.songIdOf(item.uri)
            when {
                serverPlaylists != null && onServer != null && serverSongId != null -> ({ serverPlaylists.open(onServer, listOf(serverSongId)) })
                localSong != null && addSongToPlaylist != null -> ({ addSongToPlaylist(localSong) })
                else -> null
            }
        }
        is PlayableItem.YtMedia -> ytPlaylists?.let { playlists -> { playlists.addToPlaylist(item.videoId) } }
    }
    val video = coordinator.downloadable(item)
    val source = rememberSourceSongActions(coordinator, item)
    val radioAction: (() -> Unit)? = if (video != null) ({ coordinator.playNow(video) }) else source.radio
    val downloadAction: (() -> Unit)? = if (video != null && downloadLauncher != null) ({ downloadLauncher.launch(video) }) else source.download
    val entries = buildList {
        radioAction?.let { add(MenuEntry(startRadio, MenuIcons.Radio, it)) }
        if (!current) {
            add(MenuEntry(playNext, MenuIcons.PlayNext) { player.moveToPlayNext(index) })
        }
        if (playlistAdder != null) {
            addAll(playlistEntries)
        } else {
            addToPlaylistAction?.let { add(MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist, it)) }
        }
        downloadAction?.let { add(MenuEntry(download, MenuIcons.Download, it)) }
        when (item) {
            is PlayableItem.LocalMedia -> song?.let { local ->
                if (goToGroup != null) {
                    add(MenuEntry(goToArtist, MenuIcons.GoToArtist) { goToGroup(LibraryGroupKind.Artist, local) })
                    add(MenuEntry(goToAlbum, MenuIcons.GoToAlbum) { goToGroup(LibraryGroupKind.Album, local) })
                }
            }
            is PlayableItem.YtMedia -> {
                if (shareYoutube != null) add(MenuEntry(shareLabel, MenuIcons.Share) { shareYoutube(YtFeedItem.KIND_VIDEO, item.videoId) })
            }
        }
    }
    val trackActions = io.ymusic.ui.rememberTrackActions(coordinator.graph, item, entries)
    return ItemActions(
        buildList {
            addAll(entries)
            addAll(trackActions)
            add(MenuEntry(removeFromQueue, MenuIcons.Remove) { remove() })
            if (onSelect != null) add(MenuEntry(selectLabel, MenuIcons.Select, onSelect))
        },
        title = item.displayTitle,
        subtitle = item.displaySubtitle,
        swipe = buildMap {
            put(SwipeAction.RemoveFromQueue, remove)
            if (!current) put(SwipeAction.PlayNext) { player.moveToPlayNext(index) }
            put(SwipeAction.AddToQueue) { player.move(index, player.queue.value.items.lastIndex) }
            radioAction?.let { put(SwipeAction.Radio, it) }
            downloadAction?.let { put(SwipeAction.Download, it) }
            addToPlaylistAction?.let { put(SwipeAction.AddToPlaylist, it) }
            if (item is PlayableItem.YtMedia && shareYoutube != null) put(SwipeAction.Share) { shareYoutube(YtFeedItem.KIND_VIDEO, item.videoId) }
        },
        kinds = mapOf(
            startRadio to SwipeAction.Radio,
            playNext to SwipeAction.PlayNext,
            addToPlaylistLabel to SwipeAction.AddToPlaylist,
            download to SwipeAction.Download,
            shareLabel to SwipeAction.Share,
        ),
        mark = coordinator.graph.tracks.uriOf(item),
        art = { item.displayThumbnailUrl },
    )
}
