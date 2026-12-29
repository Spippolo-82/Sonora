package io.sonora.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.TabPill
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortRoundButton
import io.ymusic.ui.SortState
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_favorites_only
import io.ymusic.ui.resources.library_source_page_local
import io.ymusic.ui.resources.library_source_page_podcasts
import io.ymusic.ui.resources.library_source_page_youtube
import io.ymusic.ui.resources.library_view_grid
import io.ymusic.ui.resources.library_view_list
import io.ymusic.ui.resources.search_all_sources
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
    val listState = rememberLazyListState()
    val picked = if (extra != null) kinds.size + extras.indexOfFirst { it.id == extra } else kinds.indexOf(kind)
    LaunchedEffect(picked) { listState.animateScrollToItem((picked - 1).coerceAtLeast(0)) }
    LazyRow(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(kinds) { entry -> TabPill(stringResource(entry.label), selected = entry == kind) { onPick(entry) } }
        items(extras) { entry -> TabPill(stringResource(entry.label), selected = entry.id == extra) { onExtra(entry.id) } }
    }
}

/**
 * A wide window's row over a list: how many items are listed, a field narrowing them by name, the [actions] of what is
 * shown, the favorites-only heart while [favorites] is not null, the stars asked for while
 * [minStars] is not null, Sort unless the list keeps its own order, and grid or
 * list. A narrow window has [LibraryCompactToolbar].
 */
@Composable
internal fun LibraryToolbar(
    count: String,
    kind: SearchKind,
    sort: SortState?,
    grid: Boolean,
    filter: String,
    onFilter: (String) -> Unit,
    favorites: Boolean?,
    onFavorites: (Boolean) -> Unit,
    minStars: Int?,
    onMinStars: (Int) -> Unit,
    onGrid: (Boolean) -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            count,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        LibraryFilterField(filter, onFilter, Modifier.width(220.dp))
        actions()
        if (favorites != null) {
            FilledTonalIconToggleButton(favorites, onFavorites, Modifier.size(36.dp)) {
                Icon(
                    if (favorites) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                    stringResource(Res.string.library_favorites_only),
                    Modifier.size(20.dp),
                )
            }
        }
        if (minStars != null) LibraryRatingButton(minStars, onMinStars)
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
