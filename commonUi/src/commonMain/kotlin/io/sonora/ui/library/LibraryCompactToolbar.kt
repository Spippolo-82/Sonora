package io.sonora.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSheet
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.ui.AppChip
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.SortState
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.drawer_sources
import io.ymusic.ui.resources.home_all_sources
import io.ymusic.ui.resources.library_favorites_only
import io.ymusic.ui.resources.library_filter
import io.ymusic.ui.resources.library_filters
import io.ymusic.ui.resources.library_sort_again
import io.ymusic.ui.resources.library_sort_title
import io.ymusic.ui.resources.library_view
import io.ymusic.ui.resources.library_view_grid
import io.ymusic.ui.resources.library_view_list
import org.jetbrains.compose.resources.stringResource

/**
 * A narrow window's one row over a list: the source and the order as chips opening their sheets, the filter lens, the
 * shown sources' own [actions] and what is [adding] to the list. [sort] is null for a list that keeps its own order,
 * [favorites] where no source can narrow to them, [minStars] where nothing listed can have stars.
 */
@Composable
internal fun LibraryCompactToolbar(
    sources: List<LibrarySource>,
    only: String?,
    onOnly: (String?) -> Unit,
    kind: SearchKind,
    sort: SortState?,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    favorites: Boolean?,
    onFavorites: (Boolean) -> Unit,
    minStars: Int?,
    onMinStars: (Int) -> Unit,
    filtering: Boolean,
    onFiltering: (Boolean) -> Unit,
    actions: @Composable () -> Unit,
    adding: @Composable () -> Unit,
) {
    var pickingSource by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sources.size > 1) {
                val picked = sources.firstOrNull { it.key == only }
                Box(Modifier.weight(1f, fill = false)) {
                    AppChip(
                        picked?.label ?: stringResource(Res.string.home_all_sources),
                        selected = picked != null,
                        icon = picked?.icon ?: Symbols.Outlined.LibraryMusic,
                        trailingIcon = Symbols.Default.KeyboardArrowDown,
                        shrinks = true,
                    ) { pickingSource = true }
                }
            }
            AppChip(
                if (sort != null) stringResource((MergedSortChipLabels + MergedSortSheetLabels)[sort.mergedIndex(kind)] ?: MergedSortLabels[sort.mergedIndex(kind)]) else viewLabel(grid),
                selected = favorites == true || (minStars ?: 0) > 0,
                icon = when {
                    favorites == true -> Symbols.Filled.Favorite
                    (minStars ?: 0) > 0 -> Symbols.Filled.Star
                    sort != null -> directionIcon(sort.descending)
                    else -> viewIcon(grid)
                },
                trailingIcon = Symbols.Default.KeyboardArrowDown,
            ) { arranging = true }
        }
        actions()
        FilledTonalIconToggleButton(filtering, onFiltering, Modifier.size(36.dp)) {
            Icon(Symbols.Default.Search, stringResource(Res.string.library_filter), Modifier.size(20.dp))
        }
        adding()
    }
    if (pickingSource) {
        LibrarySourceSheet(sources, only, onDismiss = { pickingSource = false }) {
            pickingSource = false
            onOnly(it)
        }
    }
    if (arranging) LibraryArrangeSheet(kind, sort, grid, onGrid, favorites, onFavorites, minStars, onMinStars) { arranging = false }
}

@Composable
private fun LibrarySourceSheet(sources: List<LibrarySource>, only: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    SonoraSheet(onDismiss, title = stringResource(Res.string.drawer_sources)) {
        SegmentedList(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).fillMaxWidth()) {
            PickTile(stringResource(Res.string.home_all_sources), Symbols.Outlined.LibraryMusic, selected = only == null) { onPick(null) }
            sources.forEach { source -> PickTile(source.label, source.icon, selected = source.key == only) { onPick(source.key) } }
        }
    }
}

/** The order (a second tap on the picked one turns it around), the filters and grid or list; it stays open over the list it changes. */
@Composable
private fun LibraryArrangeSheet(
    kind: SearchKind,
    sort: SortState?,
    grid: Boolean,
    onGrid: (Boolean) -> Unit,
    favorites: Boolean?,
    onFavorites: (Boolean) -> Unit,
    minStars: Int?,
    onMinStars: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    SonoraSheet(onDismiss, title = stringResource(Res.string.library_sort_title)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (sort != null) {
                val shown = sort.mergedIndex(kind)
                SegmentedList(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    mergedSortsFor(kind).forEach { index ->
                        val picked = index == shown
                        PickTile(
                            stringResource(MergedSortSheetLabels[index] ?: MergedSortLabels[index]),
                            if (picked) directionIcon(sort.descending) else mergedSortIcon(index),
                            selected = picked,
                            supporting = if (picked) stringResource(Res.string.library_sort_again, stringResource(mergedSortDirection(index, sort.descending))) else null,
                        ) {
                            sort.descending = if (picked) !sort.descending else index in MergedSortDescendingFirst
                            sort.index = index
                        }
                    }
                }
            }
            if (favorites != null || minStars != null) {
                SheetSectionLabel(stringResource(Res.string.library_filters))
                SegmentedList(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    if (favorites != null) ToggleTile(stringResource(Res.string.library_favorites_only), favorites, onFavorites, icon = Symbols.Outlined.FavoriteBorder)
                    if (minStars != null) LibraryRatingTile(minStars, onMinStars)
                }
            }
            SheetSectionLabel(stringResource(Res.string.library_view))
            ConnectedChoice(
                listOf(false, true),
                grid,
                { viewLabel(it) },
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                icon = ::viewIcon,
                onSelect = onGrid,
            )
        }
    }
}

@Composable
private fun PickTile(title: String, icon: ImageVector, selected: Boolean, supporting: String? = null, onClick: () -> Unit) {
    ListTile(
        title,
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        supporting = supporting,
        icon = icon,
        trailing = if (selected) ({ Icon(Symbols.Default.Check, null, tint = MaterialTheme.colorScheme.primary) }) else null,
    )
}

private fun directionIcon(descending: Boolean): ImageVector = if (descending) Symbols.Default.ArrowDownward else Symbols.Default.ArrowUpward

private fun viewIcon(grid: Boolean): ImageVector = if (grid) Symbols.Outlined.GridView else Symbols.AutoMirrored.Outlined.List

@Composable
private fun viewLabel(grid: Boolean): String = stringResource(if (grid) Res.string.library_view_grid else Res.string.library_view_list)
