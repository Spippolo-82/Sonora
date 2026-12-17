package io.sonora.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.NoPlaylistsHint
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaylistTransferState
import io.ymusic.ui.itemList
import io.ymusic.ui.railStableWidth

/** What the Playlists tab lists: the playlists when [open] is null, else the opened playlist's [songs]. */
internal class PlaylistsLevel(
    val open: Pair<Long, String>?,
    val entries: List<PlaylistEntry>,
    val songs: List<MediaStoreItem>,
    val openEmpty: Boolean,
    val showEmptyHint: Boolean,
)

/** One list + one grid for BOTH levels (list of playlists / a playlist's songs). Because the same container is
 *  reused across the drill-in, only the header + rows change — the list never remounts, so opening a playlist
 *  doesn't jump. This mirrors how the Folders tab reuses one list root→subfolder. */
@Composable
internal fun PlaylistsBody(
    level: PlaylistsLevel,
    header: @Composable () -> Unit,
    selection: MultiSelection<Long>?,
    transfer: PlaylistTransferState,
    dialogs: PlaylistDialogs,
    coordinator: PlaybackCoordinator,
    listState: LazyListState,
    gridState: LazyGridState,
    onOpenEntry: (Pair<Long, String>) -> Unit,
) {
    val open = level.open
    val songs = level.songs
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layoutWidth = railStableWidth(maxWidth)
        val asGrid = layoutWidth >= LibraryGridMinWidth
        if (selection != null) {
            MultiSelectionEffects(selection, songs.map { it.id }) { index ->
                if (asGrid) {
                    val item = index / librarySongColumns(layoutWidth) + 1
                    if (gridState.layoutInfo.visibleItemsInfo.none { it.index == item }) gridState.scrollToItem(item)
                } else if (listState.layoutInfo.visibleItemsInfo.none { it.index == index + 1 }) {
                    listState.scrollToItem(index + 1)
                }
            }
        }
        if (asGrid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(libraryGridColumns(layoutWidth)),
                modifier = Modifier.fillMaxSize().itemList(),
                contentPadding = PaddingValues(start = LibraryGridPadding, end = LibraryGridPadding, top = 4.dp, bottom = 4.dp + LocalMiniPlayerInset.current),
                state = gridState,
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { Box(Modifier.bleedGridPadding()) { header() } }
                if (open == null) {
                    items(level.entries, key = { it.id }, contentType = { "playlist" }) { entry ->
                        PlaylistCard(
                            entry,
                            onOpen = onOpenEntry,
                            onRename = { dialogs.renaming = it },
                            onDelete = { dialogs.deleting = it },
                            onEditRule = { dialogs.editingRule = it },
                            onDeleteRule = { dialogs.deletingRule = it },
                        )
                    }
                    if (level.showEmptyHint) item("empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") { NoPlaylistsHint(transfer) }
                } else {
                    val perRow = librarySongColumns(layoutWidth)
                    items(
                        songs.indices.chunked(perRow),
                        key = { songs[it.first()].id },
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "song-row" },
                    ) { group ->
                        Row(Modifier.bleedGridPadding()) {
                            group.forEach { i -> Box(Modifier.weight(1f)) { SongRow(songs[i], coordinator, selection) { coordinator.playLocal(songs, i, from = open.second) } } }
                            repeat(perRow - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (level.openEmpty) item("empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") { EmptyPlaylist() }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().itemList(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                item(contentType = "header") { header() }
                if (open == null) {
                    items(level.entries, key = { it.id }, contentType = { "playlist" }) { entry ->
                        PlaylistRow(
                            entry,
                            onOpen = onOpenEntry,
                            onRename = { dialogs.renaming = it },
                            onDelete = { dialogs.deleting = it },
                            onEditRule = { dialogs.editingRule = it },
                            onDeleteRule = { dialogs.deletingRule = it },
                        )
                    }
                    if (level.showEmptyHint) item("empty", contentType = "empty") { NoPlaylistsHint(transfer) }
                } else {
                    itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                        SongRow(song, coordinator, selection) { coordinator.playLocal(songs, i, from = open.second) }
                    }
                    if (level.openEmpty) item("empty", contentType = "empty") { EmptyPlaylist() }
                }
            }
        }
    }
}
