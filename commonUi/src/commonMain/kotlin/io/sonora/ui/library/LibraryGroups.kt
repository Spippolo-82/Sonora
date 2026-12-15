package io.sonora.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DetailHero
import io.ymusic.ui.GridSubStyle
import io.ymusic.ui.GridTitleStyle
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibraryGroupReveal
import io.ymusic.ui.ListSubStyle
import io.ymusic.ui.ListTitleStyle
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SortBar
import io.ymusic.ui.SortControl
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.hasArtSource
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemList
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.railStableWidth
import io.ymusic.ui.rememberSortState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_download_location
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.spokenAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Group rows (artist/album/genre) with a one-level drill-down into the group's songs. Like the
 *  Folders/Playlists tabs, the group list and a group's songs share one scrolling container (only the
 *  header + rows change), so drilling in/out doesn't jump. */
@Composable
internal fun GroupedList(
    songs: List<MediaStoreItem>,
    icon: ImageVector,
    unknownLabel: String,
    coordinator: PlaybackCoordinator,
    sortId: String,
    settings: SettingsStore,
    reveal: LibraryGroupReveal? = null,
    onRevealHandled: () -> Unit = {},
    keyOf: (MediaStoreItem) -> String?,
) {
    // Saveable: the opened artist/album/genre survives the tab leaving composition.
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    NestedBackHandler(enabled = group != null) { group = null }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    LaunchedEffect(reveal) {
        if (reveal == null) return@LaunchedEffect
        group = reveal.name.takeIf(String::isNotBlank) ?: unknownLabel
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
        onRevealHandled()
    }
    // Grouping 10k songs is real CPU work — done off-main, with the previous grouping (or nothing
    // on first entry) showing until the fresh one lands.
    var groups by remember { mutableStateOf<List<Pair<String, List<MediaStoreItem>>>?>(null) }
    LaunchedEffect(songs) {
        groups = withContext(Dispatchers.Default) {
            songs.groupBy { keyOf(it)?.takeIf(String::isNotBlank) ?: unknownLabel }
                .toList()
                .sortedBy { (name, _) -> name.lowercase() }
        }
    }
    val grouped = groups
    val sort = rememberSortState(sortId, settings)
    val songSort = rememberSortState("$sortId.songs", settings)
    if (grouped == null) {
        CenteredBox { PageLoadingIndicator() }
        return
    }

    val selected = group
    // Both levels sort: the group list by [groupSortOptions], a group's songs by [songSortOptions] —
    // the detail's control sits at the same end position as the list-level one, so it doesn't jump.
    val entries: List<Pair<String, List<MediaStoreItem>>> = if (selected == null) sort.sort(grouped, groupSortOptions) else emptyList()
    val groupSongs: List<MediaStoreItem> =
        if (selected != null) songSort.sort(grouped.firstOrNull { it.first == selected }?.second.orEmpty(), songSortOptions) else emptyList()
    val header: @Composable () -> Unit = {
        if (selected == null) {
            SortBar(groupSortOptions.map { it.label }, sort)
        } else {
            Column {
                DrillDownHeader("", onBack = { group = null }, trailing = { SortControl(songSortOptions.map { it.label }, songSort) })
                val groupArt = groupSongs.firstOrNull(::hasArtSource)?.let(::localArtUrl)
                DetailHero(
                    title = selected,
                    cover = { shape -> ArtImage(groupArt, shape) { ThumbPlaceholder(icon, 64.dp) } },
                    art = groupArt,
                    subtitle = if (icon == Symbols.Default.Album) groupSongs.mapNotNull { it.artist?.takeIf(String::isNotBlank) }.distinct().singleOrNull() else null,
                    facts = songsFacts(groupSongs),
                    round = icon == Symbols.Default.Person,
                    onPlay = groupSongs.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, 0) } },
                    onShuffle = groupSongs.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, it.indices.random(), shuffle = true) } },
                )
            }
        }
    }

    TrackScroll { listState.canScrollBackward || gridState.canScrollBackward }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layoutWidth = railStableWidth(maxWidth)
        if (layoutWidth >= LibraryGridMinWidth) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(libraryGridColumns(layoutWidth)),
                modifier = Modifier.fillMaxSize().itemList(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp + LocalMiniPlayerInset.current),
                state = gridState,
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { header() }
                if (selected == null) {
                    items(entries, key = { it.first }) { (name, members) -> GroupCard(icon, name, members) { group = name } }
                } else {
                    val perRow = librarySongColumns(layoutWidth)
                    items(
                        groupSongs.indices.chunked(perRow),
                        key = { groupSongs[it.first()].id },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { g ->
                        Row(Modifier.fillMaxWidth()) {
                            g.forEach { i -> Box(Modifier.weight(1f)) { SongRow(groupSongs[i], coordinator) { coordinator.playLocal(groupSongs, i) } } }
                            repeat(perRow - g.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().itemList(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                item { header() }
                if (selected == null) {
                    items(entries, key = { it.first }) { (name, members) -> GroupRow(icon, name, members) { group = name } }
                } else {
                    itemsIndexed(groupSongs, key = { _, s -> s.id }) { i, song ->
                        SongRow(song, coordinator) { coordinator.playLocal(groupSongs, i) }
                    }
                }
            }
        }
    }
}

/** A group (artist/album/genre) as a list row. */
@Composable
private fun GroupRow(icon: ImageVector, name: String, members: List<MediaStoreItem>, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LibraryThumb(icon, badge = null, artUrl = members.firstOrNull(::hasArtSource)?.let(::localArtUrl))
        Column(Modifier.weight(1f)) {
            Text(name, style = ListTitleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(Res.plurals.n_songs, members.size, members.size),
                style = ListSubStyle,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** A group (artist/album/genre) as a grid card. */
@Composable
private fun GroupCard(icon: ImageVector, name: String, members: List<MediaStoreItem>, onOpen: () -> Unit) {
    LibraryGridCard(
        icon = icon,
        artUrl = members.firstOrNull(::hasArtSource)?.let(::localArtUrl),
        title = name,
        subtitle = pluralStringResource(Res.plurals.n_songs, members.size, members.size),
        onClick = onOpen,
    )
}

/** The grid form of a browse entry: square art tile (icon placeholder under the art) + title/count. */
@Composable
internal fun LibraryGridCard(
    icon: ImageVector,
    artUrl: String?,
    title: String,
    subtitle: String,
    dimmed: Boolean = false,
    marked: Boolean = false,
    menu: ItemActions? = null,
    onClick: () -> Unit,
) {
    // Dim the art + labels for an excluded folder, but keep any overflow menu at full strength so it
    // stays legible and tappable (that's how the folder gets re-included).
    val contentAlpha = if (dimmed) 0.4f else 1f
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !dimmed, onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .alpha(contentAlpha)
                    .clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                ArtImage(artUrl, RoundedCornerShape(16.dp)) {
                    ThumbPlaceholder(icon, 28.dp)
                }
            }
            if (marked) {
                Icon(
                    Symbols.Default.Download,
                    contentDescription = null,
                    tint = DesignColors.Accent,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp)
                        .spokenAs(stringResource(Res.string.menu_download_location)),
                )
            }
            if (menu != null) MoreMenu(menu, Modifier.align(Alignment.TopEnd), inFocusableItem = !dimmed)
        }
        Text(
            title,
            style = GridTitleStyle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp).alpha(contentAlpha),
        )
        Text(subtitle, style = GridSubStyle, maxLines = 1, modifier = Modifier.padding(top = 3.dp).alpha(contentAlpha))
    }
}
