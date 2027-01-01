package io.sonora.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppBarSlot
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DeleteSelectedFilesDialog
import io.ymusic.ui.DesignColors
import io.ymusic.ui.ElevatedBarColumn
import io.ymusic.ui.GlobalShortcutActions
import io.ymusic.ui.LocalLibraryFolderReveal
import io.ymusic.ui.LocalLibraryGroupReveal
import io.ymusic.ui.LocalLibraryPlaylistReveal
import io.ymusic.ui.LocalLibraryReveal
import io.ymusic.ui.LocalOpenNavDrawer
import io.ymusic.ui.LocalSongActions
import io.ymusic.ui.NavDrawerEdgeReserve
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ScanController
import io.ymusic.ui.SwipeTabSwitcher
import io.ymusic.ui.rememberMultiSelection
import io.ymusic.ui.rememberSortState
import io.ymusic.ui.toLocalMedia

/** The Library tab row's [AppBarSlot]: a tab's selection bar takes the tab row's place, and holds the Library on that tab. */
internal val LocalLibraryTabRowSlot = staticCompositionLocalOf<AppBarSlot?> { null }

/** The loaded Library: the tab row (or the selection bar holding it), and the swipeable tabs under it. */
@Composable
internal fun LibraryPane(
    graph: AppGraph,
    store: BetterMediaStore,
    loaded: LibraryContent,
    coordinator: PlaybackCoordinator,
    holder: LibraryStateHolder,
    scanController: ScanController?,
) {
    val tab by holder.tab.collectAsStateWithLifecycle()
    // A multi-select (the Songs tab's, an opened playlist's or folder's) holds the Library on its tab until it ends.
    val songSelection = rememberMultiSelection<Long>()
    val tabRowSlot = remember { AppBarSlot() }
    val songsSort = rememberSortState("songs", graph.settings)
    val marked = rememberDeviceMarkFilter(graph)
    val shownSongs = remember(loaded.songs, marked) { if (marked.on) loaded.songs.filter { marked.keeps(it) } else loaded.songs }
    val songSorts = rememberSongSorts(marked)
    val sortedSongs by remember(shownSongs, songsSort, songSorts) { derivedStateOf { songsSort.sort(shownSongs, songSorts) } }
    // Keyed on membership: a re-sort keeps what Select all restores.
    val songIdSet = remember(shownSongs) { shownSongs.mapTo(HashSet()) { it.id } }
    LaunchedEffect(songIdSet) {
        songSelection.retain(songIdSet)
        songSelection.forgetSelectAll()
    }
    LaunchedEffect(tab) { if (tab != LibraryTab.Songs) songSelection.abandon() }
    val selectingSongs = tab == LibraryTab.Songs && songSelection.active
    val tabRowReplacement = tabRowSlot.replacement
    val holdingTab = selectingSongs || tabRowReplacement != null
    val selectTab: (LibraryTab) -> Unit = { if (!holdingTab) holder.showTab(it) }
    val currentSelectTab by rememberUpdatedState(selectTab)
    val currentHoldingTab by rememberUpdatedState(holdingTab)
    DisposableEffect(Unit) {
        val entries = LibraryTab.entries
        val remove = GlobalShortcutActions.pushTabHandler { i ->
            if (currentHoldingTab) return@pushTabHandler false
            entries.getOrNull(i - 1)?.let { currentSelectTab(it); true } ?: false
        }
        onDispose { remove() }
    }
    var songSelectionDialog by remember { mutableStateOf<SongSelectionDialog?>(null) }
    songSelectionDialog?.let { dialog ->
        val dismiss = { songSelectionDialog = null }
        val finish = {
            songSelectionDialog = null
            dialog.onDone()
        }
        when (dialog) {
            is SongSelectionDialog.AddToPlaylist -> {
                val adder = io.sonora.ui.playlists.LocalPlaylistAdder.current
                if (adder != null) {
                    LaunchedEffect(dialog) {
                        adder.open { dialog.songs.map { it.toLocalMedia() } }
                        finish()
                    }
                } else {
                    AddToPlaylistDialog(store, dialog.songs, onDismiss = dismiss, onAdded = dialog.onDone)
                }
            }
            is SongSelectionDialog.Delete -> DeleteSelectedFilesDialog(
                graph,
                dialog.targets,
                fallbackCode = "E50013",
                log = { itemId -> graph.logger?.fork("library", mapOf("itemId" to itemId.toString())) },
                afterDelete = {},
                onDismiss = dismiss,
                onDone = finish,
            )
        }
    }
    val reveal: (MediaStoreItem) -> Unit = { item ->
        songSelection.abandon()
        holder.revealFolder(item.bucketId)
    }
    LibraryRevealRequests(holder, onReveal = songSelection::abandon)
    // Keeps each tab's saveable state (folder path, scroll) while another tab is showing.
    val tabStateHolder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        // The tab row is pinned under the app bar and elevates with it (one continuous
        // surface); each tab's sort/breadcrumb scroll away with the content below.
        ElevatedBarColumn {
            if (selectingSongs) {
                val canDelete = LocalSongActions.current?.canDelete == true
                SongSelectionBar(
                    songSelection,
                    sortedSongs,
                    coordinator,
                    onAddToPlaylist = { selected ->
                        songSelectionDialog = SongSelectionDialog.AddToPlaylist(selected, songSelection::end)
                    },
                    onDelete = if (canDelete) {
                        { selected ->
                            val targets = selected.associateBy { it.id }
                            songSelectionDialog = SongSelectionDialog.Delete(targets) { songSelection.endRemoving(targets.keys) }
                        }
                    } else {
                        null
                    },
                )
            } else if (tabRowReplacement != null) {
                tabRowReplacement()
            } else {
                LibraryTabRow(tab, onSelect = selectTab)
            }
            HorizontalDivider(color = DesignColors.Divider)
        }
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalLibraryReveal provides reveal) {
                val openDrawer = LocalOpenNavDrawer.current
                SwipeTabSwitcher(
                    tab,
                    LibraryTab.entries,
                    onSelect = selectTab,
                    leadingEdgeReserve = NavDrawerEdgeReserve,
                    onLeadingEdgeSwipe = openDrawer,
                    swipeEnabled = !holdingTab,
                ) { current ->
                    tabStateHolder.SaveableStateProvider(current.name) {
                        LibraryTabContent(
                            current,
                            LibraryTabContext(graph, store, loaded, coordinator, holder, scanController, tabRowSlot, marked),
                            songSelection,
                            sortedSongs,
                            songsSort,
                            openSelectionDialog = { songSelectionDialog = it },
                        )
                    }
                }
            }
            ScanProgressLine(scanController, Modifier.align(Alignment.TopCenter))
        }
    }
}

/** Cross-section reveals (Downloads → "Reveal in Library", "Go to artist/album", a playlist): hands each request to
 *  [holder] once, then clears it. [onReveal] runs first, as a jump ends any selection. */
@Composable
private fun LibraryRevealRequests(holder: LibraryStateHolder, onReveal: () -> Unit) {
    val folderReveal = LocalLibraryFolderReveal.current
    LaunchedEffect(folderReveal?.value) {
        val bucketId = folderReveal?.value ?: return@LaunchedEffect
        onReveal()
        holder.revealFolder(bucketId)
        folderReveal.value = null
    }
    val groupReveal = LocalLibraryGroupReveal.current
    LaunchedEffect(groupReveal?.value) {
        val request = groupReveal?.value ?: return@LaunchedEffect
        onReveal()
        holder.revealGroup(request)
        groupReveal.value = null
    }
    val playlistReveal = LocalLibraryPlaylistReveal.current
    LaunchedEffect(playlistReveal?.value) {
        val request = playlistReveal?.value ?: return@LaunchedEffect
        onReveal()
        holder.revealPlaylist(request)
        playlistReveal.value = null
    }
}
