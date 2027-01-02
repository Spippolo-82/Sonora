package io.sonora.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalSongActions
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ReplaceAppBar
import io.ymusic.ui.RescanAction
import io.ymusic.ui.ScanAction
import io.ymusic.ui.ScanController
import io.ymusic.ui.SortControl
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemList
import io.ymusic.ui.railStableWidth
import io.ymusic.ui.rememberSortState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_folder
import io.ymusic.ui.resources.library_folder
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Browse the bucket tree: breadcrumb + child folders + this folder's songs (root = orphan items).
 *  The root level carries the "+ Add folder" scan action; rescan is available at every depth and
 *  targets the folder currently open. */
@Composable
internal fun FoldersTab(
    store: BetterMediaStore,
    content: LibraryContent,
    coordinator: PlaybackCoordinator,
    scan: ScanAction?,
    rescan: RescanAction?,
    scanController: ScanController?,
    revealBucket: Long?,
    onRevealHandled: () -> Unit,
    downloadLocation: String?,
    onToggleDownloadLocation: ((MediaStoreBucket) -> Unit)?,
    settings: SettingsStore,
    marked: DeviceMarkFilter,
    openSelectionDialog: (SongSelectionDialog) -> Unit,
) {
    fun isDownloadLocation(bucket: MediaStoreBucket) =
        downloadLocation != null && bucket.uri.toString() == downloadLocation
    // (id, displayName) instead of the bucket itself so the browse position survives the section
    // leaving composition (saveable): coming back from Discover reopens the same folder.
    var path by rememberSaveable(stateSaver = CrumbPathSaver) { mutableStateOf(listOf<Pair<Long, String>>()) }
    // Until seeded from the setting or a reveal, nothing loads or writes back: root would overwrite the saved folder.
    var pathRestored by rememberSaveable { mutableStateOf(false) }
    NestedBackHandler(enabled = path.isNotEmpty(), last = path.size == 1) { path = path.dropLast(1) }
    val songSelection = remember(path.lastOrNull()?.first) { MultiSelection<Long>() }
    var folders by remember { mutableStateOf<List<MediaStoreBucket>?>(null) }
    var items by remember { mutableStateOf<List<MediaStoreItem>>(emptyList()) }
    val folderListState = rememberLazyListState()
    val folderGridState = rememberLazyGridState()

    // "Show in folder" opens the requested bucket and wins over the saved folder.
    LaunchedEffect(revealBucket) {
        val target = revealBucket
        if (target != null) {
            path = crumbChain(store, target).orEmpty()
            pathRestored = true
            onRevealHandled()
        } else if (!pathRestored) {
            val savedId = settings.flow(AppSettings.libraryFoldersOpen).value.toLongOrNull()
            path = savedId?.let { crumbChain(store, it) }.orEmpty()
            pathRestored = true
        }
    }

    LaunchedEffect(path, pathRestored) {
        if (pathRestored) settings.put(AppSettings.libraryFoldersOpen, path.lastOrNull()?.first?.toString().orEmpty())
    }

    LaunchedEffect(path, content, pathRestored) {
        if (!pathRestored) return@LaunchedEffect
        val currentId = path.lastOrNull()?.first
        if (currentId != null && store.findBucket(currentId) == null) {
            path = emptyList()
            return@LaunchedEffect
        }
        folders = store.childBuckets(currentId).reusing(folders) { it.id }
        items = store.itemsInBucket(currentId).reusing(items) { it.id }
    }

    Column(Modifier.fillMaxSize()) {
        val children = folders
        if (children == null) {
            CenteredBox { PageLoadingIndicator() }
            return@Column
        }
        // Excluded folders show but don't open; the three-dot menu removes a root or excludes/includes
        // a subfolder (each cascades in the store, then the change flow reloads this list).
        val openFolder = { bucket: MediaStoreBucket -> if (!bucket.excluded) path = path + (bucket.id to bucket.displayName) }
        val scope = rememberCoroutineScope()
        val onRemove: (MediaStoreBucket) -> Unit = { b -> scope.launch { store.deleteBucket(b.id) } }
        val onExclude: (MediaStoreBucket) -> Unit = { b -> scope.launch { store.setBucketExcluded(b.id, true) } }
        // Excluding deleted the folder's subfolders and tombstoned its items, so re-including clears
        // the flag and then rescans to bring the contents back (the scan skips the folder until the
        // flag is cleared, so order matters).
        val onInclude: (MediaStoreBucket) -> Unit = { b ->
            scope.launch {
                store.setBucketExcluded(b.id, false)
                if (rescan != null && scanController != null) {
                    scanController.start { onProgress -> rescan(b.uri.toString(), onProgress) }
                }
            }
        }
        val sort = rememberSortState("folders", settings)
        val sortedFolders by remember(children, sort) { derivedStateOf { sort.sort(children, folderSortOptions) } }
        // While selecting, folders stay in place but don't open: that would end the selection.
        val foldersInert = songSelection.active
        val sortedItems by remember(items, sort, marked) { derivedStateOf { sort.sort(items.filter(marked::keeps), songSortOptions) } }
        val currentSortedItems by rememberUpdatedState(sortedItems)
        val songIds = remember(sortedItems) { sortedItems.map { it.id } }
        // Keyed on membership: a re-sort keeps what Select all restores.
        val songIdSet = remember(items, marked) { items.filter(marked::keeps).mapTo(HashSet()) { it.id } }
        LaunchedEffect(songIdSet) {
            songSelection.retain(songIdSet)
            songSelection.forgetSelectAll()
        }
        val canDelete = LocalSongActions.current?.canDelete == true
        ReplaceAppBar(enabled = songSelection.active, slot = LocalLibraryTabRowSlot.current) {
            SongSelectionBar(
                songSelection,
                sortedItems,
                coordinator,
                onAddToPlaylist = { selected -> openSelectionDialog(SongSelectionDialog.AddToPlaylist(selected, songSelection::end)) },
                onDelete = if (canDelete) {
                    { selected ->
                        val targets = selected.associateBy { it.id }
                        openSelectionDialog(SongSelectionDialog.Delete(targets) { songSelection.endRemoving(targets.keys) })
                    }
                } else {
                    null
                },
            )
        }
        val folderId = path.lastOrNull()?.first
        val scopedRescan: ScanAction? = rescan?.let { action ->
            { onProgress ->
                val uri = folderId?.let { store.findBucket(it)?.uri?.toString() }
                action(uri, onProgress)
            }
        }
        val hasContent = children.isNotEmpty() || items.isNotEmpty()
        // The scan/sort toolbar scrolls away with the content (only the app bar and tab row stay
        // pinned). At root the left side holds add-folder + rescan; in a subfolder the breadcrumb
        // takes add-folder's place and rescan stays, targeting the open folder.
        val toolbar: @Composable () -> Unit = {
            if (path.isEmpty()) {
                if (scan != null || scopedRescan != null || hasContent) {
                    FoldersToolbar(
                        scan = scan,
                        rescan = scopedRescan,
                        scanController = scanController,
                        sort = if (hasContent && items.isEmpty()) sort else null,
                        sortLabels = folderSortOptions.map { it.label },
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // fill=false: a short trail shrinks so the icon hugs the last crumb; a long one scrolls.
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Breadcrumb(
                            path.map { it.second },
                            Modifier.weight(1f, fill = false),
                        ) { depth -> path = path.take(depth) }
                        if (scopedRescan != null && scanController != null) {
                            RescanButton(scopedRescan, scanController)
                        }
                    }
                    if (items.isEmpty()) SortControl(folderSortOptions.map { it.label }, sort)
                }
            }
        }
        val header: @Composable () -> Unit = {
            Column {
                toolbar()
                if (items.isNotEmpty()) {
                    SongFilterRow(sortedItems.size, marked.filter, marked.onFilter) { SortControl(folderSortOptions.map { it.label }, sort) }
                    if (sortedItems.isEmpty() && children.isEmpty()) NothingMarked()
                }
            }
        }
        TrackScroll { folderListState.canScrollBackward || folderGridState.canScrollBackward }
        if (path.isEmpty() && children.isEmpty() && items.isEmpty()) {
            EmptyLibrary(scan, scanController)
        } else if (children.isEmpty() && items.isEmpty()) {
            header()
            Text(
                stringResource(Res.string.library_empty_folder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Large screens: folders as an album-card grid (max-width cards), this folder's songs
                // as a wider list below them (see design/final/library.html). Songs are min-width
                // sized — full-width when tight, splitting as the screen grows — and rendered as
                // full-width weighted rows so they stay gap-free whatever the folder column count.
                val layoutWidth = railStableWidth(maxWidth)
                val asGrid = layoutWidth >= LibraryGridMinWidth
                // Items ahead of the songs: the header, then one per folder.
                val songsStart = 1 + sortedFolders.size
                MultiSelectionEffects(songSelection, songIds) { index ->
                    if (asGrid) {
                        val item = songsStart + index / librarySongColumns(layoutWidth)
                        if (folderGridState.layoutInfo.visibleItemsInfo.none { it.index == item }) folderGridState.scrollToItem(item)
                    } else if (folderListState.layoutInfo.visibleItemsInfo.none { it.index == songsStart + index }) {
                        folderListState.scrollToItem(songsStart + index)
                    }
                }
                if (asGrid) {
                    val columns = libraryGridColumns(layoutWidth)
                    val songsPerRow = librarySongColumns(layoutWidth)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize().itemList(),
                        contentPadding = PaddingValues(start = LibraryGridPadding, end = LibraryGridPadding, top = 4.dp, bottom = 4.dp + LocalMiniPlayerInset.current),
                        state = folderGridState,
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { Box(Modifier.bleedGridPadding()) { header() } }
                        items(sortedFolders, key = { "b${it.id}" }, contentType = { "folder" }) { bucket ->
                            LibraryGridCard(
                                icon = Symbols.Default.Folder,
                                artUrl = null,
                                title = bucket.displayName,
                                subtitle = stringResource(Res.string.library_folder),
                                dimmed = bucket.excluded || foldersInert,
                                marked = isDownloadLocation(bucket),
                                menu = if (foldersInert) {
                                    null
                                } else {
                                    folderActions(bucket, onRemove, onExclude, onInclude, isDownloadLocation(bucket), onToggleDownloadLocation)
                                },
                            ) { openFolder(bucket) }
                        }
                        // Full-span rows break the flow onto a fresh line below the folders.
                        items(
                            sortedItems.indices.chunked(songsPerRow),
                            key = { sortedItems[it.first()].id },
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = { "song-row" },
                        ) { group ->
                            Row(Modifier.bleedGridPadding()) {
                                group.forEach { i ->
                                    Box(Modifier.weight(1f)) {
                                        SongRow(sortedItems[i], coordinator, songSelection) { coordinator.playLocal(currentSortedItems, i) }
                                    }
                                }
                                repeat(songsPerRow - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize().itemList(), state = folderListState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                        item(contentType = "header") { header() }
                        items(sortedFolders, key = { "b${it.id}" }, contentType = { "folder" }) { bucket ->
                            FolderRow(
                                bucket,
                                folderActions(bucket, onRemove, onExclude, onInclude, isDownloadLocation(bucket), onToggleDownloadLocation),
                                isDownloadLocation = isDownloadLocation(bucket),
                                inert = foldersInert,
                            ) { openFolder(bucket) }
                        }
                        itemsIndexed(sortedItems, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { index, song ->
                            SongRow(song, coordinator, songSelection) { coordinator.playLocal(currentSortedItems, index) }
                        }
                    }
                }
            }
        }
    }
}
