package io.sonora.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.ui.sources.pages.rememberSourceActions
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArrangePlaylistDialog
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DetailHero
import io.ymusic.ui.GoToRequest
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalPlaylistRemove
import io.ymusic.ui.LocalRemoveFromPlayHistory
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.LocalSongActions
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaylistTransferDialogs
import io.ymusic.ui.ReplaceAppBar
import io.ymusic.ui.SortControl
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.hasArtSource
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.playhistory.PlayHistoryStore
import io.ymusic.ui.playlistTransferMenu
import io.ymusic.ui.rememberPlaylistTransferState
import io.ymusic.ui.rememberSortState
import io.ymusic.ui.toLocalMedia
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
internal fun PlaylistsTab(
    store: BetterMediaStore,
    graph: AppGraph,
    content: LibraryContent,
    coordinator: PlaybackCoordinator,
    playHistory: PlayHistoryStore?,
    reveal: Pair<Long, String>?,
    onRevealHandled: () -> Unit,
    openSelectionDialog: (SongSelectionDialog) -> Unit,
) {
    // (id, name) — saveable, so the opened playlist survives the tab leaving composition. Negative ids
    // are the system playlists; the name is the resolved display title.
    var selected by rememberSaveable(stateSaver = OpenPlaylistSaver) { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(reveal) {
        if (reveal != null) {
            selected = reveal
            onRevealHandled()
        }
    }
    NestedBackHandler(enabled = selected != null, last = true) { selected = null }
    val playlistSelection = remember(selected?.first) { MultiSelection<Long>() }
    val playlistSongSort = rememberSortState("playlist.songs", graph.settings, defaultIndex = PLAYLIST_MANUAL_SORT)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val rulePlaylists by remember(graph) { graph.smartPlaylists.playlists }.collectAsStateWithLifecycle(emptyList())
    val openRule = selected?.first?.let { id -> rulePlaylists.firstOrNull { it.id == id } }
    val loads = rememberPlaylistLoads(store, graph, content, selected?.first, playHistory, openRule)
    val userItems = loads.userItems

    val dialogs = remember { PlaylistDialogs() }
    PlaylistDialogsHost(dialogs, store, graph, content, loads, open = { selected }, onOpen = { selected = it })
    val openEntry: (Pair<Long, String>) -> Unit = { picked ->
        val rule = rulePlaylists.firstOrNull { it.id == picked.first }
        if (rule != null && !rule.onlyDevice) coordinator.goTo.tryEmit(GoToRequest.SmartPlaylist(rule.id)) else selected = picked
    }

    val transfer = rememberPlaylistTransferState(store, graph) { loads.refreshTick++ }
    PlaylistTransferDialogs(transfer, userPlaylistCount = loads.userLists.orEmpty().size)
    val transferMenu = playlistTransferMenu(transfer, hasUserPlaylists = !loads.userLists.isNullOrEmpty())
    val showEmptyHint = loads.userLists?.isEmpty() == true && (transfer.canImport || transfer.canRestore)

    val open = selected
    val isUser = open != null && open.first > 0
    val sort = rememberSortState("playlists", graph.settings)
    // Level content: system playlists (shown at once) + user playlists at the list level; the opened
    // playlist's songs at the detail level (user playlists sorted by the detail sort control).
    val entries: List<PlaylistEntry> =
        if (open != null) {
            emptyList()
        } else {
            smartPlaylists + rulePlaylists.map(::RuleEntry) +
                (loads.userLists?.let { sort.sort(it, playlistSortOptions).map { p -> UserEntry(p.first, p.second, loads.userArt[p.first.id]) } } ?: emptyList())
        }
    val allSongs: List<MediaStoreItem> = when {
        open == null -> emptyList()
        isUser -> playlistSongSort.sort(userItems.orEmpty(), playlistSongSortOptions).map { it.mediaItem }
        else -> loads.systemSongs.orEmpty()
    }
    val marked = rememberDeviceMarkFilter(graph, open?.first)
    val songs = remember(allSongs, marked) { allSongs.filter(marked::keeps) }
    val openEmpty = open != null && allSongs.isEmpty() && (if (isUser) userItems != null else loads.systemSongs != null)
    // The first item is always the header — the list-level toolbar, or the drill-down back-row. Both
    // use the same row padding/height, so it stays put across the drill-in. A user playlist carries a
    // sort control at the same end position as the list-level toolbar's (system playlists carry none).
    val header: @Composable () -> Unit = {
        Column {
            if (open == null) {
                PlaylistsToolbar(sort, transferMenu, onCreateSmart = dialogs::newRule) { dialogs.showCreate = true }
            } else {
                val entry = openRule?.let(::RuleEntry) ?: loads.userLists?.firstOrNull { it.first.id == open.first }?.let { UserEntry(it.first, it.second, null) }
                val own = entry?.let { entryActions(it, { p -> dialogs.renaming = p }, { p -> dialogs.deleting = p }, { r -> dialogs.editingRule = r }, { r -> dialogs.deletingRule = r }) }
                OpenPlaylistHeader(open.second, allSongs, songs, coordinator, own?.entries.orEmpty(), onBack = { selected = null })
                if (allSongs.isNotEmpty()) {
                    val order: @Composable () -> Unit = {
                        SortControl(
                            playlistSongSortOptions.map { it.label },
                            playlistSongSort,
                            manualIndex = PLAYLIST_MANUAL_SORT,
                            onArrange = { dialogs.arranging = true },
                        )
                    }
                    SongFilterRow(songs.size, marked.filter, marked.onFilter, order = order.takeIf { isUser })
                    if (songs.isEmpty()) NothingMarked()
                }
            }
        }
    }
    if (dialogs.arranging && open != null && isUser) {
        ArrangePlaylistDialog(store, open.first, userItems.orEmpty(), graph.logger, onDismiss = { dialogs.arranging = false })
    }
    // A user playlist offers "Remove from playlist" on each song row; Top tracks offers "Remove"
    // (drops the watch-time row). Other system lists and the playlist index have neither.
    val snackbar = LocalSnackbar.current
    val currentUserItems by rememberUpdatedState(userItems)
    val removeFromPlaylist: ((List<MediaStoreItem>) -> Unit)? = remember(open?.first, snackbar) {
        val id = open?.first
        if (id != null && id > 0) {
            { songs: List<MediaStoreItem> ->
                val ids = songs.mapTo(HashSet()) { it.id }
                // The rows' own codes: a file's current code moves once a rescan tags it with a video id.
                val codes = currentUserItems.orEmpty().filter { it.mediaItem.id in ids }.map { it.code }
                removeFromLocalPlaylist(graph, store, id, codes, snackbar)
            }
        } else {
            null
        }
    }
    val removeSongFromPlaylist: ((MediaStoreItem) -> Unit)? = remember(removeFromPlaylist) {
        removeFromPlaylist?.let { remove -> { song: MediaStoreItem -> remove(listOf(song)) } }
    }
    // Keyed on membership: a re-sort or rearrange keeps what Select all restores.
    val songIdSet = songs.mapTo(HashSet()) { it.id }
    LaunchedEffect(songIdSet) {
        playlistSelection.retain(songIdSet)
        playlistSelection.forgetSelectAll()
    }
    val selection = playlistSelection.takeIf { open != null }
    PlaylistSelectionHost(selection, playlistSelection, songs, coordinator, openSelectionDialog, removeFromPlaylist)
    val removeFromPlayHistory: ((MediaStoreItem) -> Unit)? = remember(open?.first, playHistory) {
        val history = playHistory
        if (open?.first == SMART_TOP_TRACKS && history != null) {
            { song: MediaStoreItem -> scope.launch { history.deleteLocal(song.playlistCode) } }
        } else {
            null
        }
    }

    TrackScroll { listState.canScrollBackward || gridState.canScrollBackward }
    CompositionLocalProvider(
        LocalPlaylistRemove provides removeSongFromPlaylist,
        LocalRemoveFromPlayHistory provides removeFromPlayHistory,
    ) {
        PlaylistsBody(
            PlaylistsLevel(open, entries, songs, openEmpty, showEmptyHint),
            header,
            selection,
            transfer,
            dialogs,
            coordinator,
            listState,
            gridState,
            onOpenEntry = openEntry,
        )
    }
}

/** An opened playlist's back-row, with the ⋮ of all its songs and its [own] entries, over its hero; what plays are the [shown] songs. */
@Composable
private fun OpenPlaylistHeader(
    title: String,
    songs: List<MediaStoreItem>,
    shown: List<MediaStoreItem>,
    coordinator: PlaybackCoordinator,
    own: List<MenuEntry>,
    onBack: () -> Unit,
) {
    Column {
        val together = if (songs.isEmpty()) emptyList() else songsTogether(rememberSourceActions(coordinator.graph, coordinator), download = null) { songs.map { it.toLocalMedia() } }
        val entries = together + own
        DrillDownHeader("", onBack = onBack, trailing = { if (entries.isNotEmpty()) MoreMenu(ItemActions(entries), inFocusableItem = false) })
        val playlistArt = songs.firstOrNull(::hasArtSource)?.let(::localArtUrl)
        DetailHero(
            title = title,
            cover = { shape -> ArtImage(playlistArt, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
            art = playlistArt,
            facts = songsFacts(songs),
            onPlay = shown.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, 0) } },
            onShuffle = shown.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, it.indices.random(), shuffle = true) } },
        )
    }
}

/** The opened playlist's selection bar in the tab row's place, and its remove confirm. */
@Composable
private fun PlaylistSelectionHost(
    selection: MultiSelection<Long>?,
    playlistSelection: MultiSelection<Long>,
    songs: List<MediaStoreItem>,
    coordinator: PlaybackCoordinator,
    openSelectionDialog: (SongSelectionDialog) -> Unit,
    removeFromPlaylist: ((List<MediaStoreItem>) -> Unit)?,
) {
    val canDelete = LocalSongActions.current?.canDelete == true
    var confirmingRemove by remember(playlistSelection) { mutableStateOf<List<MediaStoreItem>?>(null) }
    confirmingRemove?.let { doomed ->
        RemoveFromPlaylistDialog(
            doomed.size,
            onDismiss = { confirmingRemove = null },
            onConfirm = {
                confirmingRemove = null
                // The selection ends as the removed rows leave the list, so focus never returns to one of them.
                removeFromPlaylist?.invoke(doomed)
            },
        )
    }
    ReplaceAppBar(enabled = selection?.active == true, slot = LocalLibraryTabRowSlot.current) {
        PlaylistSelectionBar(
            playlistSelection,
            songs,
            coordinator,
            onRemoveFromPlaylist = removeFromPlaylist?.let { { selected -> confirmingRemove = selected } },
            onDelete = if (canDelete) {
                { selected ->
                    val targets = selected.associateBy { it.id }
                    openSelectionDialog(SongSelectionDialog.Delete(targets) { playlistSelection.endRemoving(targets.keys) })
                }
            } else {
                null
            },
            onAddToPlaylist = { selected -> openSelectionDialog(SongSelectionDialog.AddToPlaylist(selected, playlistSelection::end)) },
        )
    }
}
