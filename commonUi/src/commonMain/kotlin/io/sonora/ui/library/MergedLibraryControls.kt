package io.sonora.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.TabPill
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.NewPlaylistSheet
import io.sonora.ui.playlists.PlaylistTarget
import io.sonora.ui.playlists.imports.PlaylistImportSheets
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PlaylistTransferDialogs
import io.ymusic.ui.PlaylistTransferState
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.SmartPlaylistSheet
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortRoundButton
import io.ymusic.ui.SortState
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playlistTransferMenu
import io.ymusic.ui.rememberPlaylistTransferState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_chip
import io.ymusic.ui.resources.library_favorites_only
import io.ymusic.ui.resources.library_filter
import io.ymusic.ui.resources.library_source_page_local
import io.ymusic.ui.resources.library_source_page_podcasts
import io.ymusic.ui.resources.library_source_page_youtube
import io.ymusic.ui.resources.library_view_grid
import io.ymusic.ui.resources.library_view_list
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_new
import io.ymusic.ui.resources.search_all_sources
import io.ymusic.ui.resources.smart_new
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The sources on a row of their own, All first; the picked one scrolls into view. */
@Composable
internal fun LibrarySourceChips(sources: List<LibrarySource>, only: String?, onOnly: (String?) -> Unit) {
    if (sources.size < 2) return
    val state = rememberLazyListState()
    val picked = sources.indexOfFirst { it.key == only }
    LaunchedEffect(picked) { state.animateScrollToItem(if (picked >= 0) picked + 1 else 0) }
    LazyRow(
        Modifier.fillMaxWidth(),
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") { AppChip(stringResource(Res.string.search_all_sources), selected = only == null) { onOnly(null) } }
        items(sources, key = { it.key }) { source ->
            val on = source.key == only
            AppChip(source.label, selected = on, icon = source.icon.takeUnless { on }) { onOnly(if (on) null else source.key) }
        }
    }
}

/** The kinds the shown sources have, then the picked source's own lists, as the page's tabs. */
@Composable
internal fun LibraryKindPills(
    kinds: List<SearchKind>,
    extras: List<LibraryExtra>,
    kind: SearchKind?,
    extra: String?,
    onExtra: (String) -> Unit,
    onPick: (SearchKind) -> Unit,
) {
    if (kinds.size + extras.size < 2) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        kinds.forEach { entry -> TabPill(stringResource(entry.label), selected = entry == kind) { onPick(entry) } }
        extras.forEach { entry -> TabPill(stringResource(entry.label), selected = entry.id == extra) { onExtra(entry.id) } }
    }
}

/**
 * How many items are listed, then a field narrowing them by name while [filter] is not null, the shown sources' own
 * actions, the favorites-only heart while [favorites] is not null, Sort unless the list keeps its own order, and grid
 * or list.
 */
@Composable
internal fun LibraryToolbar(
    count: String,
    shown: List<LibrarySource>,
    kind: SearchKind,
    sort: SortState?,
    grid: Boolean,
    filter: String?,
    onFilter: (String) -> Unit,
    favorites: Boolean?,
    onFavorites: (Boolean) -> Unit,
    /** Whether the narrow window's filter field is open; null where the field sits in this row. */
    filtering: Boolean? = null,
    onFiltering: (Boolean) -> Unit = {},
    onGrid: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (filtering != null) {
            FilledTonalIconToggleButton(filtering, onFiltering, Modifier.size(36.dp)) {
                Icon(Symbols.Default.Search, stringResource(Res.string.library_filter), Modifier.size(20.dp))
            }
        }
        if (filtering != null) {
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                count,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (filter != null) LibraryFilterField(filter, onFilter, Modifier.width(220.dp))
        shown.forEach { source -> source.actions?.invoke(kind) }
        if (favorites != null) {
            FilledTonalIconToggleButton(favorites, onFavorites, Modifier.size(36.dp)) {
                Icon(
                    if (favorites) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                    stringResource(Res.string.library_favorites_only),
                    Modifier.size(20.dp),
                )
            }
        }
        sort?.let { SortControl(MergedSortLabels, it, offered = mergedSortsFor(kind), chipLabels = MergedSortChipLabels, descendingFirst = MergedSortDescendingFirst) }
        SortRoundButton(
            if (grid) Symbols.AutoMirrored.Outlined.List else Symbols.Outlined.GridView,
            stringResource(if (grid) Res.string.library_view_list else Res.string.library_view_grid),
        ) { onGrid(!grid) }
    }
}

/** The picked source's own page, for what the lists leave out: scanning, the account, adding a podcast. A server has none. */
@Composable
internal fun LibrarySourceTile(graph: AppGraph, source: LibrarySource, wide: Boolean = false, onOpen: () -> Unit) {
    val hint = when (source.key) {
        AppSource.Local.key -> Res.string.library_source_page_local
        AppSource.YouTube.key -> Res.string.library_source_page_youtube
        AppSource.Podcasts.key -> Res.string.library_source_page_podcasts
        else -> return
    }
    SegmentedList(Modifier.padding(horizontal = 16.dp).then(if (wide) Modifier.widthIn(max = 440.dp) else Modifier).fillMaxWidth()) {
        val scans = LocalScanController.current
        val rescan = graph.rescanLibrary
        val trailing: @Composable () -> Unit = if (source.key == AppSource.Local.key && scans != null && rescan != null) {
            { LibraryScanButton(scans, rescan) }
        } else {
            { ListTileChevron() }
        }
        ListTile(source.label, supporting = stringResource(hint), icon = source.icon, trailing = trailing, onClick = onOpen)
    }
}

/** New playlist (wherever it is kept) and smart: their chips, while [showChips], and the sheets they open. */
@Composable
internal fun MergedPlaylistActions(graph: AppGraph, showChips: Boolean, onMixedPlaylist: (Long) -> Unit, onPlaylistImport: () -> Unit, onPlainCreated: () -> Unit) {
    var creatingPlain by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    val store = graph.mediaStore
    val adder = LocalPlaylistAdder.current
    if (creatingPlain && adder != null) {
        NewPlaylistSheet(adder, songs = null, onDismiss = { creatingPlain = false }) { created ->
            if (created is PlaylistTarget.Sonora) onMixedPlaylist(created.id) else onPlainCreated()
        }
    } else if (creatingPlain && store != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = emptyList(),
            onDismiss = { creatingPlain = false },
            onConfirm = { name ->
                store.createPlaylist(name)
                onPlainCreated()
            },
        )
    }
    if (creatingSmart) SmartPlaylistSheet(graph, initial = null, onDismiss = { creatingSmart = false })
    val import = graph.playlistImport
    var importing by remember { mutableStateOf(false) }
    val transfer = store?.let { rememberPlaylistTransferState(it, graph) { onPlainCreated() } }
    if (importing) {
        PlaylistImportSheets(
            graph,
            onDeviceApps = transfer?.takeIf { it.canImport }?.let { state ->
                {
                    importing = false
                    state.openImport()
                }
            },
            onStarted = {
                importing = false
                onPlaylistImport()
            },
            onDismiss = { importing = false },
        )
    }
    if (showChips) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (adder != null || store != null) LibraryChip(stringResource(Res.string.playlist_new), selected = false) { creatingPlain = true }
            LibraryChip(stringResource(Res.string.smart_new), selected = false) { creatingSmart = true }
            if (import.available) {
                LibraryChip(stringResource(Res.string.import_chip), selected = false, icon = Symbols.Outlined.Download) {
                    if (import.lists.any { it.createdId == null }) onPlaylistImport() else importing = true
                }
            }
            if (store != null && transfer != null) PlaylistTransferMenu(store, transfer, importInMenu = !import.available)
        }
    }
}

/** The device playlists' ⋮: back them up, restore a backup, and import the phone's where no chip does, with the dialogs they open. */
@Composable
private fun PlaylistTransferMenu(store: BetterMediaStore, transfer: PlaylistTransferState, importInMenu: Boolean) {
    val count by produceState(0, store, transfer.changes) { value = withContext(Dispatchers.IO) { store.playlists().size } }
    PlaylistTransferDialogs(transfer, userPlaylistCount = count)
    playlistTransferMenu(transfer, hasUserPlaylists = count > 0, importInMenu = importInMenu)?.let { MoreMenu(it) }
}
