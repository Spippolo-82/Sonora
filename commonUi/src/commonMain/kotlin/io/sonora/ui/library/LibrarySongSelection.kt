package io.sonora.ui.library

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.LocalSource
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.put
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LocalAddToPlaylist
import io.ymusic.ui.LocalGoToLibraryGroup
import io.ymusic.ui.LocalLibraryDelete
import io.ymusic.ui.LocalLibraryReveal
import io.ymusic.ui.LocalPlaylistRemove
import io.ymusic.ui.LocalRemoveFromPlayHistory
import io.ymusic.ui.LocalRevealInFileManager
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SelectionBar
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.rememberLocalRadio
import io.ymusic.ui.rememberTrackActions
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_add_to_playlist
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.downloads_action_select
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.menu_remove
import io.ymusic.ui.resources.menu_remove_from_disk
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.menu_show_in_folder
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.playlist_remove_selected_message
import io.ymusic.ui.resources.playlist_remove_selected_title
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.toLocalMedia
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A selection action waiting on its dialog, over the songs it was opened for; [onDone] ends that selection. */
internal sealed interface SongSelectionDialog {
    val onDone: () -> Unit

    class AddToPlaylist(val songs: List<MediaStoreItem>, override val onDone: () -> Unit) : SongSelectionDialog
    class Delete(val targets: Map<Long, MediaStoreItem>, override val onDone: () -> Unit) : SongSelectionDialog
}

/**
 * The Songs tab's and an opened folder's selection bar, in the tab row's place: close · "N selected" · Select all · Add to playlist ·
 * Remove from disk · ⋮ (Play, Queue next, Queue last). Each acts on the selected [songs] in their listed order.
 */
@Composable
internal fun SongSelectionBar(
    selection: MultiSelection<Long>,
    songs: List<MediaStoreItem>,
    coordinator: PlaybackCoordinator,
    onAddToPlaylist: (List<MediaStoreItem>) -> Unit,
    onDelete: ((List<MediaStoreItem>) -> Unit)?,
) {
    val selected = songs.filter { it.id in selection.selected }
    val ids = songs.map { it.id }
    SelectionBar(selected.size, selection.allSelected(ids), selection::end, { selection.toggleAll(ids) }) {
        ActionIcon(Symbols.AutoMirrored.Filled.PlaylistAdd, stringResource(Res.string.cd_add_to_playlist)) { onAddToPlaylist(selected) }
        onDelete?.let { delete ->
            ActionIcon(Symbols.Outlined.Delete, stringResource(Res.string.menu_remove_from_disk)) { delete(selected) }
        }
        SelectionPlayMenu(selection, selected, coordinator)
    }
}

/**
 * An opened playlist's selection bar, in the tab row's place: close · "N selected" · Select all · Remove from
 * playlist (the user's own alone) · Remove from disk · Add to playlist · ⋮ (Play, Queue next, Queue last). Each acts on the selected
 * [songs] in their listed order.
 */
@Composable
internal fun PlaylistSelectionBar(
    selection: MultiSelection<Long>,
    songs: List<MediaStoreItem>,
    coordinator: PlaybackCoordinator,
    onRemoveFromPlaylist: ((List<MediaStoreItem>) -> Unit)?,
    onDelete: ((List<MediaStoreItem>) -> Unit)?,
    onAddToPlaylist: (List<MediaStoreItem>) -> Unit,
) {
    val selected = songs.filter { it.id in selection.selected }
    val ids = songs.map { it.id }
    SelectionBar(selected.size, selection.allSelected(ids), selection::end, { selection.toggleAll(ids) }) {
        onRemoveFromPlaylist?.let { remove ->
            ActionIcon(Symbols.Default.PlaylistRemove, stringResource(Res.string.menu_remove_from_playlist)) { remove(selected) }
        }
        onDelete?.let { delete ->
            ActionIcon(Symbols.Outlined.Delete, stringResource(Res.string.menu_remove_from_disk)) { delete(selected) }
        }
        ActionIcon(Symbols.AutoMirrored.Filled.PlaylistAdd, stringResource(Res.string.cd_add_to_playlist)) { onAddToPlaylist(selected) }
        SelectionPlayMenu(selection, selected, coordinator)
    }
}

/** Confirms removing [count] selected songs from the opened playlist; their files stay. */
@Composable
internal fun RemoveFromPlaylistDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ElevatedBarDialog(
        title = pluralStringResource(Res.plurals.playlist_remove_selected_title, count, count),
        onDismiss = onDismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss)
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.menu_remove), color = MaterialTheme.colorScheme.error) }
        },
    ) {
        Text(
            stringResource(Res.string.playlist_remove_selected_message),
            style = MaterialTheme.typography.bodyMedium,
            color = DesignColors.Ink,
            modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
        )
    }
}

/** A selection bar's ⋮: Play, Queue next, Queue last over [selected], each ending [selection]. */
@Composable
private fun SelectionPlayMenu(selection: MultiSelection<Long>, selected: List<MediaStoreItem>, coordinator: PlaybackCoordinator) {
    val play = stringResource(Res.string.menu_play)
    val next = stringResource(Res.string.queue_next)
    val last = stringResource(Res.string.queue_last)
    MoreMenu(
        ItemActions(
            listOf(
                MenuEntry(play, MenuIcons.Play) {
                    coordinator.playLocal(selected, 0)
                    selection.end()
                },
                MenuEntry(next, MenuIcons.PlayNext) {
                    coordinator.queueLocalNext(selected)
                    selection.end()
                },
                MenuEntry(last, MenuIcons.AddToQueue) {
                    coordinator.queueLocalLast(selected)
                    selection.end()
                },
            ),
            marks = selected.mapNotNull { coordinator.graph.markUriOf(it.toLocalMedia())?.let(::MarkedItem) },
        ),
        inFocusableItem = false,
    )
}

/** [songActions] of a device song known by its [track]; null for any other, and until it is read. */
@Composable
internal fun deviceSongMenu(coordinator: PlaybackCoordinator, track: CanonicalTrack): ItemActions? {
    if (track.uri.sourceType != LocalSource.SOURCE_TYPE) return null
    val store = coordinator.graph.mediaStore ?: return null
    val song by produceState<MediaStoreItem?>(null, store, track.uri) { value = track.uri.entityId.toLongOrNull()?.let { store.findItem(it) } }
    return song?.let { songActions(it, coordinator, onSelect = null) }
}

/** The local song overflow menu (the legacy app's song menu): play, queue, playlist, go to artist /
 *  album, reveal in its folder and remove from disk — each shown only where its host provides it. */
@Composable
internal fun songActions(song: MediaStoreItem, coordinator: PlaybackCoordinator, onSelect: (() -> Unit)?): ItemActions {
    val play = stringResource(Res.string.menu_play)
    val next = stringResource(Res.string.queue_next)
    val last = stringResource(Res.string.queue_last)
    val addToPlaylistLabel = stringResource(Res.string.cd_add_to_playlist)
    val removeFromPlaylistLabel = stringResource(Res.string.menu_remove_from_playlist)
    val removeFromTopTracks = stringResource(Res.string.menu_remove)
    val showInFolder = stringResource(Res.string.menu_show_in_folder)
    val removeFromDisk = stringResource(Res.string.menu_remove_from_disk)
    val reveal = LocalLibraryReveal.current
    val revealInFileManager = LocalRevealInFileManager.current
    val revealInFileManagerLabel = revealInFileManager?.let { stringResource(it.label) }
    val requestDelete = LocalLibraryDelete.current
    val addToPlaylist = LocalAddToPlaylist.current
    val playlistAdder = io.sonora.ui.playlists.LocalPlaylistAdder.current
    val playlistEntries = io.sonora.ui.playlists.playlistMenuEntries { listOf(song.toLocalMedia()) }
    val removeFromPlaylist = LocalPlaylistRemove.current
    val trackActions = rememberTrackActions(coordinator.graph, song)
    val removeFromHistory = LocalRemoveFromPlayHistory.current
    val goToGroup = LocalGoToLibraryGroup.current
    val goToArtist = stringResource(Res.string.menu_go_to_artist)
    val goToAlbum = stringResource(Res.string.menu_go_to_album)
    val selectLabel = stringResource(Res.string.downloads_action_select)
    val radioLabel = stringResource(Res.string.menu_start_radio)
    val radio = rememberLocalRadio(coordinator)
    return ItemActions(
        buildList {
            add(MenuEntry(play, MenuIcons.Play) { coordinator.playLocalSingle(song) })
            add(MenuEntry(next, MenuIcons.PlayNext) { coordinator.queueLocalNext(listOf(song)) })
            add(MenuEntry(last, MenuIcons.AddToQueue) { coordinator.queueLocalLast(listOf(song)) })
            add(MenuEntry(radioLabel, MenuIcons.Radio) { radio(song, false) })
            if (playlistAdder != null) {
                addAll(playlistEntries)
            } else if (addToPlaylist != null) {
                add(MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist) { addToPlaylist(song) })
            }
            if (removeFromPlaylist != null) add(MenuEntry(removeFromPlaylistLabel, MenuIcons.RemoveFromPlaylist) { removeFromPlaylist(song) })
            if (removeFromHistory != null) add(MenuEntry(removeFromTopTracks, MenuIcons.Remove) { removeFromHistory(song) })
            if (goToGroup != null) {
                add(MenuEntry(goToArtist, MenuIcons.GoToArtist) { goToGroup(LibraryGroupKind.Artist, song) })
                add(MenuEntry(goToAlbum, MenuIcons.GoToAlbum) { goToGroup(LibraryGroupKind.Album, song) })
            }
            if (reveal != null && song.bucketId != null) add(MenuEntry(showInFolder, MenuIcons.ShowInFolder) { reveal(song) })
            if (revealInFileManager != null && revealInFileManagerLabel != null) {
                add(MenuEntry(revealInFileManagerLabel, MenuIcons.RevealInFileManager) { revealInFileManager.reveal(song.uri.toString()) })
            }
            addAll(trackActions)
            if (requestDelete != null) add(MenuEntry(removeFromDisk, MenuIcons.Delete) { requestDelete(song) })
            if (onSelect != null) add(MenuEntry(selectLabel, MenuIcons.Select, onSelect))
        },
        title = song.title,
        subtitle = listOfNotNull(song.artist, song.album).joinToString(" · ").ifEmpty { null },
        art = { localArtUrl(song) },
        swipe = buildMap {
            put(SwipeAction.PlayNext) { coordinator.queueLocalNext(listOf(song)) }
            put(SwipeAction.AddToQueue) { coordinator.queueLocalLast(listOf(song)) }
            put(SwipeAction.Radio) { radio(song, false) }
            if (playlistAdder != null) {
                put(SwipeAction.AddToPlaylist) { playlistAdder.open { listOf(song.toLocalMedia()) } }
            } else if (addToPlaylist != null) {
                put(SwipeAction.AddToPlaylist) { addToPlaylist(song) }
            }
        },
        kinds = mapOf(
            next to SwipeAction.PlayNext,
            last to SwipeAction.AddToQueue,
            radioLabel to SwipeAction.Radio,
            addToPlaylistLabel to SwipeAction.AddToPlaylist,
        ),
        mark = coordinator.graph.markUriOf(song.toLocalMedia()),
    )
}
