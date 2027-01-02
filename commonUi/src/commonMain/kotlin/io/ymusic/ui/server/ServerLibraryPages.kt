package io.ymusic.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerGenre
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.library.MarkFilter
import io.sonora.ui.library.RatingChip
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongPickBar
import io.sonora.ui.library.SongPicks
import io.sonora.ui.server.AlbumRow
import io.sonora.ui.server.ArtistsTab
import io.sonora.ui.server.Empty
import io.sonora.ui.server.GridAlbum
import io.sonora.ui.server.Loaded
import io.sonora.ui.server.Paged
import io.sonora.ui.server.PlayActions
import io.sonora.ui.server.SongRow
import io.sonora.ui.server.albumFilter
import io.sonora.ui.server.arranged
import io.sonora.ui.server.narrowedHere
import io.sonora.ui.server.rememberListedMarks
import io.sonora.ui.server.rememberPaged
import io.sonora.ui.widgets.GradientTile
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.hueTints
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.lib_genre
import io.ymusic.ui.resources.lib_genres
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.lib_sort_title
import io.ymusic.ui.resources.lib_view_grid
import io.ymusic.ui.resources.lib_view_list
import io.ymusic.ui.resources.library_rating
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_empty
import io.ymusic.ui.resources.nd_load_more
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_sort_artist
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_name
import io.ymusic.ui.resources.nd_sort_random
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.nd_sort_starred
import io.ymusic.ui.resources.nd_sort_year
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A tile of the library page, Rufin's way: a gradient square with a glyph that opens one list. */
internal class LibraryEntry(val icon: ImageVector, val label: StringResource, val open: () -> Unit)

/** The library page: a tile per list the server can show, then its playlists. */
@Composable
internal fun ServerLibraryTiles(
    entries: List<LibraryEntry>,
    playlists: @Composable () -> Unit,
) {
    val accent = DesignColors.Accent
    val hues = remember(accent, entries.size) { hueTints(accent, entries.size.coerceAtLeast(1)) }
    LazyVerticalGrid(
        GridCells.Adaptive(156.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            GradientTile(accent, hues[index], stringResource(entry.label), onClick = entry.open) {
                Icon(entry.icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.fillMaxWidth().padding(top = 8.dp)) { playlists() } }
    }
}

internal val SongSort.label: StringResource
    get() = when (this) {
        SongSort.Title -> Res.string.lib_sort_title
        SongSort.Artist -> Res.string.nd_sort_artist
        SongSort.Album -> Res.string.nd_tab_albums
        SongSort.Recent -> Res.string.nd_sort_recent
        SongSort.Year -> Res.string.nd_sort_year
        SongSort.MostPlayed -> Res.string.nd_sort_most_played
        SongSort.RecentlyPlayed -> Res.string.lib_recently_played
        SongSort.Random -> Res.string.nd_sort_random
    }

internal val AlbumSort.label: StringResource
    get() = when (this) {
        AlbumSort.Recent -> Res.string.nd_sort_recent
        AlbumSort.Name -> Res.string.nd_sort_name
        AlbumSort.Artist -> Res.string.nd_sort_artist
        AlbumSort.Year -> Res.string.nd_sort_year
        AlbumSort.Random -> Res.string.nd_sort_random
        AlbumSort.MostPlayed -> Res.string.nd_sort_most_played
        AlbumSort.Starred -> Res.string.nd_sort_starred
    }

/** Albums or songs, the two lists a filtered page switches between. */
internal enum class BrowseKind { Albums, Songs, Artists }

/**
 * One list of the server's library with Rufin's tools: the order, Favorites, a genre, and for albums a grid or a
 * list. [lockedFilter] is the page's own filter (a genre's page, Favorites), which its chips don't undo.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ServerBrowsePage(
    server: MusicServer,
    initialKind: BrowseKind,
    initialSongSort: SongSort?,
    initialAlbumSort: AlbumSort?,
    lockedFilter: LibraryFilter,
    onAlbum: (ServerAlbum) -> Unit,
    onArtist: (ServerArtist) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
    offline: Set<String>,
    /** The album artists alone, with no other list to switch to. */
    albumArtists: Boolean = false,
) {
    val songsListed = server.songSorts.isNotEmpty()
    val kinds = if (albumArtists) listOf(BrowseKind.Artists) else listOfNotNull(
        BrowseKind.Albums,
        BrowseKind.Artists.takeIf { lockedFilter.genre == null },
        BrowseKind.Songs.takeIf { songsListed },
    )
    var kind by remember(server) { mutableStateOf(initialKind.takeIf { it in kinds } ?: kinds.first()) }
    var songSort by remember(server) { mutableStateOf(initialSongSort?.takeIf { it in server.songSorts } ?: server.songSorts.firstOrNull() ?: SongSort.Title) }
    // A server that cannot narrow its albums lists the favorite ones by their own order, the only one left here then.
    val starredByOrder = lockedFilter.starred && !server.filtersAlbums && AlbumSort.Starred in server.albumSorts
    val albumSorts = server.albumSorts.filter { if (starredByOrder) it == AlbumSort.Starred else it != AlbumSort.Starred }
    var albumSort by remember(server) { mutableStateOf(initialAlbumSort?.takeIf { it in albumSorts } ?: albumSorts.firstOrNull() ?: AlbumSort.Recent) }
    var starred by remember(server) { mutableStateOf(lockedFilter.starred) }
    var genre by remember(server) { mutableStateOf(lockedFilter.genre) }
    var minStars by remember(server) { mutableStateOf(0) }
    var grid by remember(server) { mutableStateOf(true) }
    val filters = kind == BrowseKind.Songs || server.filtersAlbums
    val filter = LibraryFilter(starred, genre)
    val narrow = server.narrowedHere(kind, starred, minStars, albumSort)
    // A random order never comes to an end, and a narrowed list reads it all.
    val offeredAlbumSorts = albumSorts.filter { !narrow.on || it != AlbumSort.Random }
    val offeredSongSorts = server.songSorts.filter { !narrow.on || it != SongSort.Random }
    var starOrdered by remember(server) { mutableStateOf(emptySet<BrowseKind>()) }
    val byStars = kind in starOrdered
    // By stars, equals keep the order the server lists them in.
    val albumOrder = AlbumSort.Name.takeIf { byStars && it in offeredAlbumSorts } ?: albumSort.takeIf { it in offeredAlbumSorts } ?: offeredAlbumSorts.firstOrNull() ?: albumSort
    val songOrder = SongSort.Title.takeIf { byStars && it in offeredSongSorts } ?: songSort.takeIf { it in offeredSongSorts } ?: offeredSongSorts.firstOrNull() ?: songSort

    val selection = remember(server, kind) { MultiSelection<String>() }
    Column(Modifier.fillMaxSize()) {
        if (kinds.size > 1) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                kinds.forEachIndexed { index, entry ->
                    ToggleButton(
                        checked = kind == entry,
                        onCheckedChange = { kind = entry },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                    ) {
                        Text(
                            stringResource(
                                when (entry) {
                                    BrowseKind.Albums -> Res.string.nd_tab_albums
                                    BrowseKind.Songs -> Res.string.nd_songs
                                    BrowseKind.Artists -> Res.string.nd_tab_artists
                                },
                            ),
                        )
                    }
                }
            }
        }
        if (!selection.active) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                when (kind) {
                    BrowseKind.Songs -> OrderChip(offeredSongSorts.map { it to it.label }, songOrder, byStars) { picked ->
                        starOrdered = if (picked == null) starOrdered + kind else starOrdered - kind
                        picked?.let { songSort = it }
                    }
                    BrowseKind.Albums -> OrderChip(offeredAlbumSorts.map { it to if (starredByOrder) Res.string.nd_sort_name else it.label }, albumOrder, byStars) { picked ->
                        starOrdered = if (picked == null) starOrdered + kind else starOrdered - kind
                        picked?.let { albumSort = it }
                    }
                    BrowseKind.Artists -> OrderChip(listOf(kind to Res.string.nd_sort_name), kind, byStars) { picked ->
                        starOrdered = if (picked == null) starOrdered + kind else starOrdered - kind
                    }
                }
            }
            if (!lockedFilter.starred) {
                item {
                    AppChip(
                        stringResource(Res.string.nd_sort_starred),
                        selected = starred,
                        icon = if (starred) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                    ) { starred = !starred }
                }
            }
            item { RatingChip(minStars) { minStars = it } }
            if (filters && kind != BrowseKind.Artists && lockedFilter.genre == null) item { GenreChip(server, genre) { genre = it } }
            if (kind == BrowseKind.Albums) {
                item {
                    FilledTonalIconButton(onClick = { grid = !grid }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (grid) Symbols.AutoMirrored.Outlined.QueueMusic else Symbols.Outlined.GridView,
                            stringResource(if (grid) Res.string.lib_view_list else Res.string.lib_view_grid),
                            Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        when (kind) {
            BrowseKind.Albums -> AlbumsList(server, albumOrder, server.albumFilter(filter), narrow, byStars, grid, onAlbum)
            BrowseKind.Songs -> SongsList(server, songOrder, filter, narrow, byStars, selection, onPlay, onDownload, offline)
            BrowseKind.Artists -> ArtistsTab(server, albumArtists, starred = starred && server.starsArtists, narrow = narrow, byStars = byStars, onOpen = onArtist)
        }
    }
}

/** The order of a list: the server's own [sorts], then by stars, which [onSelect] gets as null. */
@Composable
private fun <T : Any> OrderChip(sorts: List<Pair<T, StringResource>>, selected: T, byStars: Boolean, onSelect: (T?) -> Unit) {
    val options = sorts.map { (sort, label) -> sort to stringResource(label) } + (null to stringResource(Res.string.library_rating))
    val current = selected.takeUnless { byStars }
    ChoiceChip(options.first { it.first == current }.second, options, current, onSelect)
}

/** A chip naming the current choice that drops down the others. */
@Composable
private fun <T> ChoiceChip(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AppChip(label, selected = true, icon = Symbols.AutoMirrored.Filled.Sort, trailingIcon = Symbols.Default.KeyboardArrowDown) { open = true }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text, fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        open = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun GenreChip(server: MusicServer, genre: ServerGenre?, onSelect: (ServerGenre?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var genres by remember(server) { mutableStateOf<List<ServerGenre>?>(null) }
    LaunchedEffect(server, open) {
        if (!open || genres != null) return@LaunchedEffect
        genres = try {
            server.genres()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            open = false
            null
        }
    }
    Box {
        AppChip(
            genre?.name ?: stringResource(Res.string.lib_genre),
            selected = genre != null,
            trailingIcon = if (genre != null) Symbols.Default.Close else Symbols.Default.KeyboardArrowDown,
        ) { if (genre != null) onSelect(null) else open = true }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val list = genres
            if (list == null) {
                Box(Modifier.padding(16.dp)) { PageLoadingIndicator() }
            } else if (list.isEmpty()) {
                Text(stringResource(Res.string.nd_empty), Modifier.padding(16.dp))
            } else {
                list.forEach { entry ->
                    DropdownMenuItem(
                        text = { Text(entry.name) },
                        onClick = {
                            open = false
                            onSelect(entry)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PagedFooter(paged: Paged<*>, empty: Boolean, whole: Boolean) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            paged.loading -> PageLoadingIndicator()
            paged.error != null -> TextButton(onClick = { paged.page++ }) { Text(stringResource(Res.string.nd_retry)) }
            empty -> Text(stringResource(Res.string.nd_empty))
            !paged.end && !whole -> TextButton(onClick = { paged.page++ }) { Text(stringResource(Res.string.nd_load_more)) }
        }
    }
}

@Composable
private fun AlbumsList(server: MusicServer, sort: AlbumSort, filter: LibraryFilter, narrow: MarkFilter, byStars: Boolean, grid: Boolean, onAlbum: (ServerAlbum) -> Unit) {
    val whole = narrow.on || byStars
    val paged = rememberPaged(Triple(server, sort, filter), ServerAlbum::id, whole) { start, count -> server.albums(sort, filter, start, count) }
    val marks = rememberListedMarks()
    val albums by remember(paged, narrow, marks, byStars) {
        derivedStateOf {
            narrow.arranged(paged.items, marks, byStars) { it.of(ServerSource.uri(server.account, MediaEntityType.Album, id), starred.takeIf { server.starsAlbums }, rating) }.toList()
        }
    }
    val bottom = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = LocalMiniPlayerInset.current)
    if (grid) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp),
            Modifier.fillMaxSize(),
            contentPadding = bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.id }) { album -> GridAlbum(server, album, showArtist = true) { onAlbum(album) } }
            item(span = { GridItemSpan(maxLineSpan) }) { PagedFooter(paged, albums.isEmpty(), whole) }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
            items(albums, key = { it.id }) { album -> AlbumRow(server, album) { onAlbum(album) } }
            item { PagedFooter(paged, albums.isEmpty(), whole) }
        }
    }
}

@Composable
private fun SongsList(
    server: MusicServer,
    sort: SongSort,
    filter: LibraryFilter,
    narrow: MarkFilter,
    byStars: Boolean,
    selection: MultiSelection<String>,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
    offline: Set<String>,
) {
    val whole = narrow.on || byStars
    val paged = rememberPaged(Triple(server, sort, filter), ServerSong::id, whole) { start, count -> server.songs(sort, filter, start, count) }
    val marks = rememberListedMarks()
    val songs by remember(paged, narrow, marks, byStars) {
        derivedStateOf {
            narrow.arranged(paged.items, marks, byStars) { it.of(ServerSource.uri(server.account, MediaEntityType.Track, id), starred.takeIf { server.starsSongs }, rating) }.toList()
        }
    }
    val ids = remember(songs) { songs.map { it.id } }
    val listState = rememberLazyListState()
    LaunchedEffect(selection, ids) {
        selection.retain(ids.toSet())
        selection.forgetSelectAll()
    }
    MultiSelectionEffects(selection, ids) { index ->
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index + 1 }) listState.scrollToItem(index + 1)
    }
    val coordinator = LocalPlayback.current
    if (selection.active && coordinator != null) {
        val picked = songs.filter { it.id in selection.selected }
        val picks = SongPicks(
            marks = picked.map { MarkedItem(ServerSource.uri(server.account, MediaEntityType.Track, it.id), it.starred.takeIf { server.starsSongs }, it.rating) },
            download = onDownload?.let { { it(picked) } },
            play = { onPlay(picked, 0, null) },
        ) { server.playable(picked) }
        SongPickBar(coordinator, selection, ids, picks)
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
        item { PlayActions({ songs }, onPlay, onDownload) }
        itemsIndexed(songs, key = { index, song -> "$index:${song.id}" }) { index, song ->
            SongRow(server, song, showArt = true, downloaded = song.id in offline, pick = RowPick(selection, song.id)) { onPlay(songs, index, null) }
        }
        item { PagedFooter(paged, songs.isEmpty(), whole) }
    }
}

/** The server's genres, largest first by albums; a tap opens the genre's albums and songs. */
@Composable
internal fun ServerGenresPage(server: MusicServer, onGenre: (ServerGenre) -> Unit) {
    Loaded(server, { server.genres() }) { genres ->
        if (genres.isEmpty()) {
            Empty()
            return@Loaded
        }
        val accent = MaterialTheme.colorScheme.primary
        val hues = remember(accent, genres.size) { hueTints(accent, genres.size) }
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(genres.size, key = { genres[it].id }) { index ->
                val genre = genres[index]
                val counts = listOfNotNull(
                    genre.albumCount?.let { pluralStringResource(Res.plurals.n_albums, it, it) },
                    genre.songCount?.let { pluralStringResource(Res.plurals.n_songs, it, it) },
                ).joinToString(" · ").ifEmpty { null }
                GradientTile(accent, hues[index], genre.name, counts, onClick = { onGenre(genre) })
            }
        }
    }
}

/** The tiles the library page shows for [server]. */
internal fun libraryEntries(
    server: MusicServer,
    onFavorites: () -> Unit,
    onAlbums: () -> Unit,
    onSongs: () -> Unit,
    onArtists: () -> Unit,
    onAlbumArtists: () -> Unit,
    onGenres: () -> Unit,
    onRecentlyPlayed: () -> Unit,
    onPlaylists: () -> Unit,
): List<LibraryEntry> = buildList {
    if (server.filtersAlbums || AlbumSort.Starred in server.albumSorts) add(LibraryEntry(Symbols.Outlined.FavoriteBorder, Res.string.nd_sort_starred, onFavorites))
    add(LibraryEntry(Symbols.Outlined.Album, Res.string.nd_tab_albums, onAlbums))
    if (server.songSorts.isNotEmpty()) add(LibraryEntry(Symbols.Outlined.MusicNote, Res.string.nd_songs, onSongs))
    add(LibraryEntry(Symbols.Outlined.Person, Res.string.nd_tab_artists, onArtists))
    if (server.listsAlbumArtists) add(LibraryEntry(Symbols.Outlined.Groups, Res.string.lib_album_artists, onAlbumArtists))
    if (server.filtersAlbums) add(LibraryEntry(Symbols.Default.Category, Res.string.lib_genres, onGenres))
    if (SongSort.RecentlyPlayed in server.songSorts) add(LibraryEntry(Symbols.Outlined.History, Res.string.lib_recently_played, onRecentlyPlayed))
    add(LibraryEntry(Symbols.AutoMirrored.Outlined.QueueMusic, Res.string.nd_tab_playlists, onPlaylists))
}
