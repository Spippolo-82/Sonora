package io.sonora.ui.library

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
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.marks.CoverMark
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource
import io.sonora.ui.widgets.GradientTile
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DetailHero
import io.ymusic.ui.GridSubStyle
import io.ymusic.ui.GridTitleStyle
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibraryGroupReveal
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SortBar
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortRoundButton
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.hasArtSource
import io.ymusic.ui.hueTints
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemList
import io.ymusic.ui.itemPress
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.railStableWidth
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.rememberSortState
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lib_view_grid
import io.ymusic.ui.resources.lib_view_list
import io.ymusic.ui.resources.menu_download_location
import io.ymusic.ui.resources.n_albums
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
    style: LibraryGroupStyle,
    marked: DeviceMarkFilter,
    reveal: LibraryGroupReveal? = null,
    onRevealHandled: () -> Unit = {},
    keyOf: (MediaStoreItem) -> String?,
) {
    var albumGrid by rememberSaveable { mutableStateOf(true) }
    // Saveable: the opened artist/album/genre survives the tab leaving composition.
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    NestedBackHandler(enabled = group != null, last = true) { group = null }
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
    val songSort = rememberSortState("$sortId.songs", settings, defaultIndex = if (style == LibraryGroupStyle.Albums) TRACK_NUMBER_SORT else 0)
    if (grouped == null) {
        CenteredBox { PageLoadingIndicator() }
        return
    }

    val selected = group
    val rated = style != LibraryGroupStyle.Genres
    val groupSorts = remember(marked, style) {
        if (rated) groupSortOptions + ratingOrder({ it.first }) { (name, _) -> if (name == unknownLabel) 0 else marked.starsOf(style.markUri(name)) } else groupSortOptions
    }
    val songSorts = rememberSongSorts(marked)
    val shown = remember(grouped, marked) { if (rated && marked.on) grouped.filter { (name, _) -> marked.keeps(style.markUri(name).takeIf { name != unknownLabel }) } else grouped }
    // Both levels sort: the group list by [groupSorts], a group's songs by [songSorts] —
    // the detail's control sits at the same end position as the list-level one, so it doesn't jump.
    val entries: List<Pair<String, List<MediaStoreItem>>> = if (selected == null) sort.sort(shown, groupSorts) else emptyList()
    val groupSongs: List<MediaStoreItem> =
        if (selected != null) songSort.sort(grouped.firstOrNull { it.first == selected }?.second.orEmpty(), songSorts) else emptyList()
    val numbered = style == LibraryGroupStyle.Albums && selected != unknownLabel && songSort.index == TRACK_NUMBER_SORT
    fun numberOf(index: Int): Int? = if (numbered) groupSongs[index].trackNumber ?: (index + 1) else null
    val header: @Composable () -> Unit = {
        if (selected == null) {
            Column {
                SortBar(
                    groupSorts.map { it.label },
                    sort,
                    descendingFirst = if (rated) setOf(groupSorts.lastIndex) else emptySet(),
                    beside = if (rated) ({ MarkFilterButtons(marked.filter, marked.onFilter) }) else null,
                ) {
                    if (style == LibraryGroupStyle.Albums) {
                        SortRoundButton(
                            if (albumGrid) Symbols.AutoMirrored.Outlined.QueueMusic else Symbols.Outlined.GridView,
                            stringResource(if (albumGrid) Res.string.lib_view_list else Res.string.lib_view_grid),
                        ) { albumGrid = !albumGrid }
                    }
                }
                if (shown.isEmpty()) NothingMarked()
            }
        } else {
            Column {
                val mark = rememberItemMark(coordinator, remember(selected, style) { if (selected == unknownLabel) null else style.markUri(selected) })
                val groupArt = groupSongs.firstOrNull(::hasArtSource)?.let(::localArtUrl)
                val menu = groupMenu(style, selected, groupSongs, groupArt, onPage = true)
                DrillDownHeader("", onBack = { group = null }, trailing = {
                    SortControl(songSorts.map { it.label }, songSort, descendingFirst = setOf(songSorts.lastIndex))
                    if (menu != null) MoreMenu(menu, inFocusableItem = false)
                })
                DetailHero(
                    title = selected,
                    cover = { shape -> ArtImage(groupArt, shape) { ThumbPlaceholder(icon, 64.dp) } },
                    art = groupArt,
                    subtitle = if (icon == Symbols.Default.Album) groupSongs.mapNotNull { it.artist?.takeIf(String::isNotBlank) }.distinct().singleOrNull() else null,
                    facts = songsFacts(groupSongs),
                    round = icon == Symbols.Default.Person,
                    liked = mark.liked,
                    onLike = mark.toggleLike,
                    rating = mark.rating,
                    onRate = mark.rate,
                    onPlay = groupSongs.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, 0) } },
                    onShuffle = groupSongs.takeIf { it.isNotEmpty() }?.let { { coordinator.playLocal(it, it.indices.random(), shuffle = true) } },
                )
            }
        }
    }

    TrackScroll { listState.canScrollBackward || gridState.canScrollBackward }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layoutWidth = railStableWidth(maxWidth)
        val wide = layoutWidth >= LibraryGridMinWidth
        val tiles = selected == null && style == LibraryGroupStyle.Genres
        val cards = selected == null && !tiles && (if (style == LibraryGroupStyle.Albums) albumGrid else wide)
        if (tiles || cards || (wide && selected != null)) {
            val accent = DesignColors.Accent
            val hues = remember(accent, entries.size) { hueTints(accent, entries.size.coerceAtLeast(1)) }
            LazyVerticalGrid(
                columns = when {
                    tiles -> GridCells.Adaptive(156.dp)
                    wide -> GridCells.Fixed(libraryGridColumns(layoutWidth))
                    else -> GridCells.Adaptive(150.dp)
                },
                modifier = Modifier.fillMaxSize().itemList(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp + LocalMiniPlayerInset.current),
                horizontalArrangement = Arrangement.spacedBy(if (tiles) 8.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (tiles) 8.dp else 0.dp),
                state = gridState,
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
                when {
                    tiles -> items(entries.size, key = { entries[it].first }, contentType = { "group-tile" }) { i ->
                        val (name, members) = entries[i]
                        GradientTile(accent, hues[i], name, pluralStringResource(Res.plurals.n_songs, members.size, members.size), onClick = { group = name })
                    }
                    selected == null -> items(entries, key = { it.first }, contentType = { "group" }) { (name, members) -> GroupCard(style, icon, name, members) { group = name } }
                    else -> {
                        val perRow = if (numbered) 1 else librarySongColumns(layoutWidth)
                        items(
                            groupSongs.indices.chunked(perRow),
                            key = { groupSongs[it.first()].id },
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = { "song-row" },
                        ) { g ->
                            Row(Modifier.fillMaxWidth()) {
                                g.forEach { i -> Box(Modifier.weight(1f)) { SongRow(groupSongs[i], coordinator, number = numberOf(i)) { coordinator.playLocal(groupSongs, i) } } }
                                repeat(perRow - g.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().itemList(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                item(contentType = "header") { header() }
                if (selected == null) {
                    items(entries, key = { it.first }, contentType = { "group" }) { (name, members) -> GroupRow(style, icon, name, members) { group = name } }
                } else {
                    itemsIndexed(groupSongs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                        SongRow(song, coordinator, number = numberOf(i)) { coordinator.playLocal(groupSongs, i) }
                    }
                }
            }
        }
    }
}

/** How a Library tab shows its groups: albums as cards or rows, artists as round rows, genres as tiles. */
internal enum class LibraryGroupStyle { Albums, Artists, Genres }

/** What the heart and stars of the group called [name] are kept under; a genre has none. */
private fun LibraryGroupStyle.markUri(name: String): MediaUri? = when (this) {
    LibraryGroupStyle.Albums -> LocalSource.markUri(MediaEntityType.Album, name)
    LibraryGroupStyle.Artists -> LocalSource.markUri(MediaEntityType.Artist, name)
    LibraryGroupStyle.Genres -> null
}

/** What a group's row or card says under its name: an album's artist, an artist's albums, then the songs. */
@Composable
private fun groupSubtitle(style: LibraryGroupStyle, members: List<MediaStoreItem>): String {
    val songs = pluralStringResource(Res.plurals.n_songs, members.size, members.size)
    val lead = when (style) {
        LibraryGroupStyle.Albums -> members.mapNotNull { it.artist?.takeIf(String::isNotBlank) }.distinct().singleOrNull()
        LibraryGroupStyle.Artists -> members.mapNotNull { it.album?.takeIf(String::isNotBlank) }.distinct().size.takeIf { it > 0 }
            ?.let { pluralStringResource(Res.plurals.n_albums, it, it) }
        LibraryGroupStyle.Genres -> null
    }
    return listOfNotNull(lead, songs).joinToString(" · ")
}

/** A group (artist/album/genre) as a list row. */
@Composable
private fun GroupRow(style: LibraryGroupStyle, icon: ImageVector, name: String, members: List<MediaStoreItem>, onOpen: () -> Unit) {
    val art = members.firstOrNull(::hasArtSource)?.let(::localArtUrl)
    val mark = rememberCoverMark(remember(style, name) { style.markUri(name) })
    val round = style == LibraryGroupStyle.Artists
    val menu = groupMenu(style, name, members, art)
    MediaRow(
        title = name,
        modifier = Modifier.itemPress(onOpen, menu),
        subtitle = groupSubtitle(style, members),
        lead = MediaRowLead.Art(round = round, marks = { RowBadgeMarks(mark, round) }) { shape -> ArtImage(art, shape) { ThumbPlaceholder(icon, 24.dp) } },
    ) {
        if (menu != null) MoreMenu(menu)
    }
}

/** A group (artist/album/genre) as a grid card. */
@Composable
private fun GroupCard(style: LibraryGroupStyle, icon: ImageVector, name: String, members: List<MediaStoreItem>, onOpen: () -> Unit) {
    val art = members.firstOrNull(::hasArtSource)?.let(::localArtUrl)
    LibraryGridCard(
        icon = icon,
        artUrl = art,
        title = name,
        subtitle = groupSubtitle(style, members),
        mark = rememberCoverMark(remember(style, name) { style.markUri(name) }),
        press = groupMenu(style, name, members, art),
        onClick = onOpen,
    )
}

/** The album's or artist's menu; none for a genre, nor for the songs that name no album or artist. */
@Composable
private fun groupMenu(style: LibraryGroupStyle, name: String, members: List<MediaStoreItem>, art: String?, onPage: Boolean = false): ItemActions? = entityMenu(
    when (style) {
        LibraryGroupStyle.Albums -> deviceAlbum(name, members.firstNotNullOfOrNull { it.artist?.takeIf(String::isNotBlank) }, art).takeIf { members.any { !it.album.isNullOrBlank() } }
        LibraryGroupStyle.Artists -> deviceArtist(name, art).takeIf { members.any { !it.artist.isNullOrBlank() } }
        LibraryGroupStyle.Genres -> null
    },
    onPage,
)

/** The grid form of a browse entry: square art tile (icon placeholder under the art) + title/count; [press] is its menu on a long press. */
@Composable
internal fun LibraryGridCard(
    icon: ImageVector,
    artUrl: String?,
    title: String,
    subtitle: String,
    dimmed: Boolean = false,
    marked: Boolean = false,
    menu: ItemActions? = null,
    mark: CoverMark? = null,
    press: ItemActions? = null,
    onClick: () -> Unit,
) {
    // Dim the art + labels for an excluded folder, but keep any overflow menu at full strength so it
    // stays legible and tappable (that's how the folder gets re-included).
    val contentAlpha = if (dimmed) 0.4f else 1f
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (dimmed) Modifier else Modifier.itemPress(onClick, press))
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
            mark?.let { CoverBadgeMarks(it) }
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
