package io.sonora.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.ui.widgets.LocalPlayingItem
import io.sonora.ui.widgets.PlayingBandPadding
import io.sonora.ui.widgets.playingBand
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.InlineMarks
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SelectionCheck
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.a11yRowLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemList
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.multiSelectGesture
import io.ymusic.ui.railStableWidth
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberMarkUri
import io.ymusic.ui.selectedItemFill
import io.ymusic.ui.spokenDuration
import io.ymusic.ui.toLocalMedia
import kotlinx.coroutines.flow.map

@Composable
internal fun SongList(
    songs: List<MediaStoreItem>,
    coordinator: PlaybackCoordinator,
    modifier: Modifier = Modifier,
    selection: MultiSelection<Long>? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val songIds = remember(songs) { songs.map { it.id } }
    val currentSongs by rememberUpdatedState(songs)
    TrackScroll { listState.canScrollBackward || gridState.canScrollBackward }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Same min-width sizing as the Folders tab's songs: as many columns as keep each song
        // ≥ LibrarySongMinWidth, dropping to a single full-width column when that's all that fits.
        val layoutWidth = railStableWidth(maxWidth)
        val asGrid = layoutWidth >= LibraryGridMinWidth
        if (selection != null) {
            MultiSelectionEffects(selection, songIds) { index ->
                val item = index + if (header != null) 1 else 0
                if (asGrid) {
                    if (gridState.layoutInfo.visibleItemsInfo.none { it.index == item }) gridState.scrollToItem(item)
                } else if (listState.layoutInfo.visibleItemsInfo.none { it.index == item }) {
                    listState.scrollToItem(item)
                }
            }
        }
        if (asGrid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(librarySongColumns(layoutWidth)),
                modifier = Modifier.fillMaxSize().itemList(),
                state = gridState,
                contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current),
            ) {
                if (header != null) item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
                items(songs.size, key = { songs[it].id }, contentType = { "song" }) { index ->
                    SongRow(songs[index], coordinator, selection) { coordinator.playLocal(currentSongs, index) }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().itemList(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                if (header != null) item(contentType = "header") { header() }
                itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { index, song ->
                    SongRow(song, coordinator, selection) { coordinator.playLocal(currentSongs, index) }
                }
            }
        }
    }
}

/** A device song; one with a [number], on its album's page, is led by it and not by its art. */
@Composable
internal fun SongRow(
    song: MediaStoreItem,
    coordinator: PlaybackCoordinator? = null,
    selection: MultiSelection<Long>? = null,
    number: Int? = null,
    onPlay: () -> Unit,
) {
    val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val onSelect = selection?.let { { it.startKeepingFocus(song.id, keyboardMode) } }
    val actions = coordinator?.let { songActions(song, it, onSelect) }
    SwipeActionsRow(actions.takeUnless { selection?.active == true }) { SongRowContent(song, selection, actions, coordinator?.graph, number, onPlay) }
}

@Composable
private fun SongRowContent(song: MediaStoreItem, selection: MultiSelection<Long>?, actions: ItemActions?, graph: AppGraph?, number: Int?, onPlay: () -> Unit) {
    val marks = rememberCoverMark(graph?.let { rememberMarkUri(it, remember(song) { song.toLocalMedia() }) })
    val sub = listOfNotNull(song.artist, song.album).joinToString(" · ")
    val length = song.durationMs?.takeIf { it > 0 }?.let { spokenDuration(it) }
    val selecting = selection?.active == true
    val selected = selection != null && song.id in selection.selected
    val playing = (LocalPlayingItem.current as? PlayableItem.LocalMedia)?.mediaId == song.id
    val gesture = if (selection == null) {
        Modifier.playingBand(playing).clickable(onClick = onPlay)
    } else {
        val shape = RoundedCornerShape(SongRowCorner)
        // Inset so the fill and the focus ring sit inside the list's edges; [contentPadding] keeps the content in place.
        Modifier
            .padding(start = DesignSpacing.Space8, end = DesignSpacing.Space4, top = DesignSpacing.Space2, bottom = DesignSpacing.Space2)
            .clip(shape)
            .then(
                when {
                    selected -> Modifier.background(selectedItemFill())
                    playing -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                    else -> Modifier
                },
            )
            .multiSelectGesture(
                selecting = selecting,
                selected = selected,
                shape = shape,
                requestFocus = selection.focusTarget == song.id,
                onFocusRequested = selection::focusHandled,
                onToggle = { selection.toggle(song.id) },
                onStartSelection = { selection.start(song.id) },
                onClick = onPlay,
            )
    }
    val contentPadding = if (selection == null) {
        if (playing) PlayingBandPadding else MediaRowPadding
    } else {
        PaddingValues(start = DesignSpacing.Space8, top = SelectableSongRowVertical, bottom = SelectableSongRowVertical)
    }
    MediaRow(
        title = song.title,
        modifier = Modifier.then(gesture).a11yRowLabel(listOfNotNull(song.title, length, sub.ifEmpty { null }).joinToString(", ")),
        subtitle = sub.takeIf { number == null },
        lead = number?.let { MediaRowLead.Number(it) } ?: MediaRowLead.Art(marks = { RowBadgeMarks(marks) }) { shape -> ArtImage(localArtUrl(song), shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) } },
        playing = playing,
        duration = song.durationMs?.takeIf { it > 0 }?.let(::formatDuration),
        marks = { if (number != null) InlineMarks(marks) },
        contentPadding = contentPadding,
        contentModifier = Modifier.a11ySilent(),
    ) {
        if (selecting) {
            SelectionCheck(selected)
        } else if (actions != null) {
            MoreMenu(actions)
        }
    }
}

private val SongRowCorner = 10.dp
private val SelectableSongRowVertical = 6.dp // 8dp less the 2dp inset: the same row height as elsewhere
