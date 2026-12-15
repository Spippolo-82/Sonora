package io.ymusic.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerGenre
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.server.AlbumRow
import io.sonora.ui.server.ArtistsTab
import io.sonora.ui.server.Empty
import io.sonora.ui.server.ErrorBox
import io.sonora.ui.server.GridAlbum
import io.sonora.ui.server.PlayActions
import io.sonora.ui.server.SongRow
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.hueTints
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.lib_genre
import io.ymusic.ui.resources.lib_genre_counts
import io.ymusic.ui.resources.lib_genres
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.lib_sort_title
import io.ymusic.ui.resources.lib_view_grid
import io.ymusic.ui.resources.lib_view_list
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

/** A library or genre tile: a gradient from the accent to [hue], [top] above the bold [title] and its [detail]. */
@Composable
private fun GradientTile(accent: Color, hue: Color, title: String, detail: String? = null, onClick: () -> Unit, top: @Composable () -> Unit = { Spacer(Modifier) }) {
    Column(
        Modifier.fillMaxWidth().aspectRatio(1.6f).clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), hue.copy(alpha = 0.85f))))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        top()
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
) {
    val songsListed = server.songSorts.isNotEmpty()
    val kinds = listOfNotNull(
        BrowseKind.Albums,
        BrowseKind.Artists.takeIf { lockedFilter.genre == null && (!lockedFilter.starred || server.starsArtists) },
        BrowseKind.Songs.takeIf { songsListed },
    )
    var kind by remember(server) { mutableStateOf(initialKind.takeIf { it in kinds } ?: BrowseKind.Albums) }
    var songSort by remember(server) { mutableStateOf(initialSongSort?.takeIf { it in server.songSorts } ?: server.songSorts.firstOrNull() ?: SongSort.Title) }
    val albumSorts = server.albumSorts.filter { it != AlbumSort.Starred || !server.filtersAlbums }
    var albumSort by remember(server) { mutableStateOf(initialAlbumSort?.takeIf { it in albumSorts } ?: albumSorts.firstOrNull() ?: AlbumSort.Recent) }
    var starred by remember(server) { mutableStateOf(lockedFilter.starred) }
    var genre by remember(server) { mutableStateOf(lockedFilter.genre) }
    var grid by remember(server) { mutableStateOf(true) }
    val filters = kind == BrowseKind.Songs || server.filtersAlbums
    val filter = if (filters) LibraryFilter(starred, genre) else LibraryFilter()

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
        val artistFavorites = kind == BrowseKind.Artists && server.starsArtists && !lockedFilter.starred
        if (kind != BrowseKind.Artists || artistFavorites) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (kind != BrowseKind.Artists) item {
                if (kind == BrowseKind.Songs) {
                    ChoiceChip(stringResource(songSort.label), server.songSorts.map { it to stringResource(it.label) }, songSort) { songSort = it }
                } else {
                    ChoiceChip(stringResource(albumSort.label), albumSorts.map { it to stringResource(it.label) }, albumSort) { albumSort = it }
                }
            }
            if ((filters || kind == BrowseKind.Artists) && !lockedFilter.starred) {
                item {
                    AppChip(
                        stringResource(Res.string.nd_sort_starred),
                        selected = starred,
                        icon = if (starred) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                    ) { starred = !starred }
                }
            }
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
            BrowseKind.Albums -> AlbumsList(server, albumSort, filter, grid, onAlbum)
            BrowseKind.Songs -> SongsList(server, songSort, filter, onPlay, onDownload, offline)
            BrowseKind.Artists -> ArtistsTab(server, starred = starred, onOpen = onArtist)
        }
    }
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

/** A list loaded a page at a time by [load], restarted whenever [key] changes. */
private class Paged<T>(val items: MutableList<T>) {
    var end by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<Throwable?>(null)
    var page by mutableStateOf(0)
}

@Composable
private fun <T> rememberPaged(key: Any, load: suspend (start: Int) -> List<T>): Paged<T> {
    val paged = remember(key) { Paged(mutableStateListOf<T>()) }
    LaunchedEffect(paged, paged.page) {
        paged.loading = true
        paged.error = null
        try {
            val next = load(paged.items.size)
            paged.items.addAll(next)
            paged.end = next.size < MusicServer.PAGE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            paged.error = e
        } finally {
            paged.loading = false
        }
    }
    return paged
}

@Composable
private fun PagedFooter(paged: Paged<*>) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            paged.loading -> PageLoadingIndicator()
            paged.error != null -> TextButton(onClick = { paged.page++ }) { Text(stringResource(Res.string.nd_retry)) }
            paged.items.isEmpty() -> Text(stringResource(Res.string.nd_empty))
            !paged.end -> TextButton(onClick = { paged.page++ }) { Text(stringResource(Res.string.nd_load_more)) }
        }
    }
}

@Composable
private fun AlbumsList(server: MusicServer, sort: AlbumSort, filter: LibraryFilter, grid: Boolean, onAlbum: (ServerAlbum) -> Unit) {
    val paged = rememberPaged(Triple(server, sort, filter)) { start -> server.albums(sort, filter, start, MusicServer.PAGE) }
    val bottom = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = LocalMiniPlayerInset.current)
    if (grid) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp),
            Modifier.fillMaxSize(),
            contentPadding = bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(paged.items, key = { it.id }) { album -> GridAlbum(server, album, showArtist = true) { onAlbum(album) } }
            item(span = { GridItemSpan(maxLineSpan) }) { PagedFooter(paged) }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
            items(paged.items, key = { it.id }) { album -> AlbumRow(server, album) { onAlbum(album) } }
            item { PagedFooter(paged) }
        }
    }
}

@Composable
private fun SongsList(
    server: MusicServer,
    sort: SongSort,
    filter: LibraryFilter,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
    offline: Set<String>,
) {
    val paged = rememberPaged(Triple(server, sort, filter)) { start -> server.songs(sort, filter, start, MusicServer.PAGE) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
        item { PlayActions({ paged.items.toList() }, onPlay, onDownload) }
        itemsIndexed(paged.items, key = { index, song -> "$index:${song.id}" }) { index, song ->
            SongRow(server, song, showArt = true, downloaded = song.id in offline) { onPlay(paged.items.toList(), index, null) }
        }
        item { PagedFooter(paged) }
    }
}

/** The server's genres, largest first by albums; a tap opens the genre's albums and songs. */
@Composable
internal fun ServerGenresPage(server: MusicServer, onGenre: (ServerGenre) -> Unit) {
    var attempt by remember(server) { mutableStateOf(0) }
    var result by remember(server) { mutableStateOf<Result<List<ServerGenre>>?>(null) }
    LaunchedEffect(server, attempt) {
        result = try {
            Result.success(server.genres())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val current = result
    when {
        current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        current.isFailure -> ErrorBox(errorText(current.exceptionOrNull()!!)) { attempt++ }
        current.getOrThrow().isEmpty() -> Empty()
        else -> {
            val genres = current.getOrThrow()
            val accent = DesignColors.Accent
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
                    val counts = if (genre.albumCount != null || genre.songCount != null) {
                        stringResource(Res.string.lib_genre_counts, genre.albumCount ?: 0, genre.songCount ?: 0)
                    } else {
                        null
                    }
                    GradientTile(accent, hues[index], genre.name, counts, onClick = { onGenre(genre) })
                }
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
