@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.ymusic.ui.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ServerPage
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.hasUsableDownloadLocation
import io.ymusic.ui.pickDownloadFolder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_album_count
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_connection_error
import io.ymusic.ui.resources.nd_download
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.resources.nd_downloaded
import io.ymusic.ui.resources.nd_empty
import io.ymusic.ui.resources.nd_load_more
import io.ymusic.ui.resources.nd_password
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_search_hint
import io.ymusic.ui.resources.nd_server_url
import io.ymusic.ui.resources.nd_server_url_hint
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.resources.nd_sign_in
import io.ymusic.ui.resources.nd_sign_out
import io.ymusic.ui.resources.nd_signed_in_as
import io.ymusic.ui.resources.nd_song_count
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
import io.ymusic.ui.resources.nd_tab_search
import io.ymusic.ui.resources.nd_username
import io.ymusic.ui.resources.server_add_cancel
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.resources.server_kind
import io.ymusic.ui.resources.server_login_title
import io.ymusic.ui.resources.server_plex_hint
import io.ymusic.ui.resources.server_see_all
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private sealed interface ServerRoute {
    /** Every album, in [sort] (the server's first order when null). */
    data class Albums(val sort: AlbumSort?) : ServerRoute
    data object Artists : ServerRoute
    data object Playlists : ServerRoute
    data class Album(val album: ServerAlbum) : ServerRoute
    data class Artist(val artist: ServerArtist) : ServerRoute
    data class Playlist(val playlist: ServerPlaylist) : ServerRoute
}

private enum class ServerTab(val label: StringResource) {
    Albums(Res.string.nd_tab_albums),
    Artists(Res.string.nd_tab_artists),
    Playlists(Res.string.nd_tab_playlists),
    Search(Res.string.nd_tab_search),
}

private val sortLabels = mapOf(
    AlbumSort.Recent to Res.string.nd_sort_recent,
    AlbumSort.Name to Res.string.nd_sort_name,
    AlbumSort.Artist to Res.string.nd_sort_artist,
    AlbumSort.Year to Res.string.nd_sort_year,
    AlbumSort.Random to Res.string.nd_sort_random,
    AlbumSort.MostPlayed to Res.string.nd_sort_most_played,
    AlbumSort.Starred to Res.string.nd_sort_starred,
)

/** What went wrong, in the words the screen shows. */
private fun errorText(error: Throwable): StringResource =
    if (error is ServerAuthException) Res.string.nd_bad_credentials else Res.string.nd_connection_error

@Composable
fun ServerScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    page: ServerPage? = null,
    /** Shows the sign-in form for another server, over the active one. */
    adding: Boolean = false,
    onAddFinished: () -> Unit = {},
) {
    val settings = graph.settings
    LaunchedEffect(settings) { ServerSettings.migrate(settings) }
    val flow = remember(settings) { ServerSettings.accountFlow(settings) }
    val account by flow.collectAsState(ServerSettings.account(settings))
    val scope = rememberCoroutineScope()

    val signedIn = account
    if (signedIn == null || adding) {
        ServerLogin(settings, onCancel = if (signedIn != null) onAddFinished else null) {
            ServerSettings.save(settings, it)
            onAddFinished()
        }
        return
    }
    val server = remember(signedIn) { MusicServer.create(signedIn, settings) }
    ServerBrowser(
        graph = graph,
        server = server,
        coordinator = coordinator,
        page = page,
        onSignOut = { scope.launch { ServerSettings.signOut(settings) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerLogin(settings: SettingsStore, onCancel: (() -> Unit)?, onSignedIn: suspend (ServerAccount) -> Unit) {
    val last = remember(settings) { ServerSettings.lastServer(settings) }
    var kind by remember { mutableStateOf(last.first) }
    var url by remember { mutableStateOf(last.second) }
    var user by remember { mutableStateOf(last.third) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.server_login_title), style = MaterialTheme.typography.headlineSmall)
        var picking by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = picking, onExpandedChange = { picking = it }) {
            OutlinedTextField(
                value = kind.label,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(Res.string.server_kind)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = picking) },
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                ServerKind.entries.forEach { k ->
                    DropdownMenuItem(
                        text = { Text(k.label) },
                        onClick = {
                            kind = k
                            picking = false
                        },
                    )
                }
            }
        }
        if (kind == ServerKind.Plex) {
            Text(stringResource(Res.string.server_plex_hint), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.trim() },
            label = { Text(stringResource(Res.string.nd_server_url)) },
            placeholder = { Text(stringResource(Res.string.nd_server_url_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = user,
            onValueChange = { user = it.trim() },
            label = { Text(stringResource(Res.string.nd_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(Res.string.nd_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !busy && url.isNotEmpty() && user.isNotEmpty() && password.isNotEmpty(),
            onClick = {
                busy = true
                error = null
                val account = ServerAccount(kind, normalizeBaseUrl(url), user, password)
                scope.launch {
                    try {
                        MusicServer.create(account, settings).signIn()
                        onSignedIn(account)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = errorText(e)
                    } finally {
                        busy = false
                    }
                }
            },
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(Res.string.nd_sign_in))
        }
        if (onCancel != null) {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.server_add_cancel)) }
        }
    }
}

@Composable
private fun ServerBrowser(
    graph: AppGraph,
    server: MusicServer,
    coordinator: PlaybackCoordinator,
    page: ServerPage?,
    onSignOut: () -> Unit,
) {
    val stack = remember(server, page) { mutableStateListOf<ServerRoute>() }
    var tab by remember(server) { mutableStateOf(ServerTab.Albums) }
    NestedBackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

    val scope = rememberCoroutineScope()
    var playError by remember(server) { mutableStateOf<StringResource?>(null) }
    val play: (List<ServerSong>, Int, Boolean?) -> Unit = { songs, index, shuffle ->
        scope.launch {
            playError = null
            try {
                val (items, start) = ServerOffline.queue(server, songs, index.coerceIn(0, songs.lastIndex), graph.downloads)
                coordinator.playServer(items, start, shuffle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }

    val downloads = graph.downloads
    var offline by remember(server) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(downloads) {
        if (downloads == null) return@LaunchedEffect
        offline = ServerOffline.downloaded(downloads).keys
        downloads.changes.collect { offline = ServerOffline.downloaded(downloads).keys }
    }
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val download: ((List<ServerSong>) -> Unit)? = downloads?.let { service ->
        { songs ->
            scope.launch {
                val gated = graph.mediaStore != null && graph.libraryFolderPicker != null
                if (gated && !hasUsableDownloadLocation(graph) && !pickDownloadFolder(graph, snackbar, scans)) return@launch
                val queued = try {
                    ServerOffline.download(service, server, songs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    playError = errorText(e)
                    return@launch
                }
                snackbar(
                    if (queued > 0) getString(Res.string.nd_download_queued, queued) else getString(Res.string.nd_download_none),
                )
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        playError?.let {
            Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        val search: @Composable () -> Unit = {
            SearchTab(
                server,
                onAlbum = { stack.add(ServerRoute.Album(it)) },
                onArtist = { stack.add(ServerRoute.Artist(it)) },
                onPlay = play,
            )
        }
        val route = stack.lastOrNull()
        if (route == null && page != null) {
            when (page) {
                ServerPage.Home -> ServerHome(
                    server,
                    onAlbum = { stack.add(ServerRoute.Album(it)) },
                    onSeeAll = { stack.add(ServerRoute.Albums(it)) },
                )
                ServerPage.Library -> ServerLibrary(server) { stack.add(it) }
                ServerPage.Search -> search()
            }
        } else when (route) {
            null -> {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.nd_signed_in_as, server.account.username, server.account.baseUrl.substringAfter("://")),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, stringResource(Res.string.nd_sign_out))
                    }
                }
                PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                    ServerTab.entries.forEach { t ->
                        Tab(selected = tab == t, onClick = { tab = t }, text = { Text(stringResource(t.label)) })
                    }
                }
                when (tab) {
                    ServerTab.Albums -> AlbumsTab(server) { stack.add(ServerRoute.Album(it)) }
                    ServerTab.Artists -> ArtistsTab(server) { stack.add(ServerRoute.Artist(it)) }
                    ServerTab.Playlists -> PlaylistsTab(server) { stack.add(ServerRoute.Playlist(it)) }
                    ServerTab.Search -> search()
                }
            }
            is ServerRoute.Albums -> {
                DetailHeader(stringResource(route.sort?.let(sortLabels::getValue) ?: Res.string.nd_tab_albums), null) { stack.removeAt(stack.lastIndex) }
                AlbumsTab(server, initialSort = route.sort) { stack.add(ServerRoute.Album(it)) }
            }
            ServerRoute.Artists -> {
                DetailHeader(stringResource(Res.string.nd_tab_artists), null) { stack.removeAt(stack.lastIndex) }
                ArtistsTab(server) { stack.add(ServerRoute.Artist(it)) }
            }
            ServerRoute.Playlists -> {
                DetailHeader(stringResource(Res.string.nd_tab_playlists), null) { stack.removeAt(stack.lastIndex) }
                PlaylistsTab(server) { stack.add(ServerRoute.Playlist(it)) }
            }
            is ServerRoute.Album -> {
                DetailHeader(route.album.name, route.album.artist) { stack.removeAt(stack.lastIndex) }
                SongList(server, key = route.album.id, load = { server.albumSongs(route.album.id) }, onPlay = play, offline = offline, onDownload = download)
            }
            is ServerRoute.Playlist -> {
                DetailHeader(route.playlist.name, null) { stack.removeAt(stack.lastIndex) }
                SongList(server, key = route.playlist.id, load = { server.playlistSongs(route.playlist.id) }, onPlay = play, offline = offline, onDownload = download)
            }
            is ServerRoute.Artist -> {
                DetailHeader(route.artist.name, null) { stack.removeAt(stack.lastIndex) }
                Loaded(key = route.artist.id, load = { server.artistAlbums(route.artist.id) }) { albums ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(albums, key = { it.id }) { album -> AlbumRow(server, album) { stack.add(ServerRoute.Album(album)) } }
                    }
                }
            }
        }
    }
}

/** A server's Home: shelves of its albums, newest, most played, random and favorites, as far as it can sort. */
@Composable
private fun ServerHome(server: MusicServer, onAlbum: (ServerAlbum) -> Unit, onSeeAll: (AlbumSort) -> Unit) {
    val shelves = listOf(
        AlbumSort.Recent to Res.string.server_home_recent,
        AlbumSort.MostPlayed to Res.string.server_home_most_played,
        AlbumSort.Random to Res.string.server_home_random,
        AlbumSort.Starred to Res.string.server_home_starred,
    ).filter { it.first in server.albumSorts }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = LocalMiniPlayerInset.current + 16.dp)) {
        shelves.forEach { (sort, title) -> AlbumShelf(server, sort, title, onAlbum) { onSeeAll(sort) } }
    }
}

@Composable
private fun AlbumShelf(server: MusicServer, sort: AlbumSort, title: StringResource, onAlbum: (ServerAlbum) -> Unit, onSeeAll: () -> Unit) {
    var attempt by remember(server, sort) { mutableStateOf(0) }
    var result by remember(server, sort) { mutableStateOf<Result<List<ServerAlbum>>?>(null) }
    LaunchedEffect(server, sort, attempt) {
        result = try {
            Result.success(server.albums(sort, start = 0, count = SHELF_SIZE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val albums = result?.getOrNull()
    if (albums != null && albums.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
    when {
        result == null -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        albums == null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums, key = { it.id }) { album -> AlbumCard(server, album) { onAlbum(album) } }
        }
    }
}

@Composable
private fun AlbumCard(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    Column(Modifier.width(CARD_SIZE).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Box(Modifier.size(CARD_SIZE).clip(RoundedCornerShape(8.dp))) {
            ArtImage(cover, RoundedCornerShape(8.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 40.dp) }
        }
        Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        album.artist?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A server's Library: one entry per way into the collection, as Rufin lists its routes. */
@Composable
private fun ServerLibrary(server: MusicServer, onOpen: (ServerRoute) -> Unit) {
    val entries = buildList {
        add(Triple(Icons.Outlined.Album, Res.string.nd_tab_albums, ServerRoute.Albums(null)))
        add(Triple(Icons.Outlined.Person, Res.string.nd_tab_artists, ServerRoute.Artists))
        add(Triple(Icons.AutoMirrored.Outlined.QueueMusic, Res.string.nd_tab_playlists, ServerRoute.Playlists))
        if (AlbumSort.Starred in server.albumSorts) add(Triple(Icons.Outlined.FavoriteBorder, Res.string.server_home_starred, ServerRoute.Albums(AlbumSort.Starred)))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = LocalMiniPlayerInset.current)) {
        items(entries) { (icon, label, route) ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(route) }.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private const val SHELF_SIZE = 12
private val CARD_SIZE = 140.dp
private val SHELF_HEIGHT = 190.dp

@Composable
private fun DetailHeader(title: String, subtitle: String?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Runs [load] once per [key] and shows a spinner, the error with Retry, or [content]. */
@Composable
private fun <T> Loaded(key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember(key) { mutableStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val current = result
    when {
        current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        current.isFailure -> ErrorBox(errorText(current.exceptionOrNull()!!)) { attempt++ }
        else -> content(current.getOrThrow())
    }
}

@Composable
private fun ErrorBox(message: StringResource, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(message))
        Spacer(Modifier.size(8.dp))
        OutlinedButton(onClick = onRetry) { Text(stringResource(Res.string.nd_retry)) }
    }
}

@Composable
private fun Empty() {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(stringResource(Res.string.nd_empty)) }
}

@Composable
private fun AlbumsTab(server: MusicServer, initialSort: AlbumSort? = null, onOpen: (ServerAlbum) -> Unit) {
    var sort by remember(server) { mutableStateOf(initialSort ?: server.albumSorts.first()) }
    val albums = remember(server, sort) { mutableStateListOf<ServerAlbum>() }
    var end by remember(server, sort) { mutableStateOf(false) }
    var loading by remember(server, sort) { mutableStateOf(false) }
    var error by remember(server, sort) { mutableStateOf<Throwable?>(null) }
    var page by remember(server, sort) { mutableStateOf(0) }

    LaunchedEffect(server, sort, page) {
        loading = true
        error = null
        try {
            val next = server.albums(sort, start = albums.size, count = MusicServer.PAGE)
            albums.addAll(next)
            end = next.size < MusicServer.PAGE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(server.albumSorts) { s ->
                FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(stringResource(sortLabels.getValue(s))) })
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(albums, key = { it.id }) { album -> AlbumRow(server, album) { onOpen(album) } }
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> CircularProgressIndicator()
                        error != null -> TextButton(onClick = { page++ }) { Text(stringResource(Res.string.nd_retry)) }
                        albums.isEmpty() -> Text(stringResource(Res.string.nd_empty))
                        !end -> TextButton(onClick = { page++ }) { Text(stringResource(Res.string.nd_load_more)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsTab(server: MusicServer, onOpen: (ServerArtist) -> Unit) {
    Loaded(key = server, load = { server.artists() }) { artists ->
        if (artists.isEmpty()) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(artists, key = { it.id }) { artist -> ArtistRow(artist) { onOpen(artist) } }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(server: MusicServer, onOpen: (ServerPlaylist) -> Unit) {
    Loaded(key = server, load = { server.playlists() }) { playlists ->
        if (playlists.isEmpty()) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(playlists, key = { it.id }) { playlist ->
                    ListRow(
                        title = playlist.name,
                        subtitle = stringResource(Res.string.nd_song_count, playlist.songCount),
                        art = { ThumbPlaceholder(Icons.AutoMirrored.Outlined.QueueMusic, 24.dp) },
                        onClick = { onOpen(playlist) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTab(
    server: MusicServer,
    onAlbum: (ServerAlbum) -> Unit,
    onArtist: (ServerArtist) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
) {
    var query by remember(server) { mutableStateOf("") }
    var submitted by remember(server) { mutableStateOf("") }
    LaunchedEffect(query) {
        kotlinx.coroutines.delay(400)
        submitted = query.trim()
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(Res.string.nd_search_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        if (submitted.length < 2) return@Column
        Loaded(key = server to submitted, load = { server.search(submitted) }) { results ->
            if (results.songs.isEmpty() && results.albums.isEmpty() && results.artists.isEmpty()) {
                Empty()
                return@Loaded
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (results.artists.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_tab_artists) }
                    items(results.artists, key = { "ar-" + it.id }) { artist -> ArtistRow(artist) { onArtist(artist) } }
                }
                if (results.albums.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_tab_albums) }
                    items(results.albums, key = { "al-" + it.id }) { album -> AlbumRow(server, album) { onAlbum(album) } }
                }
                if (results.songs.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_songs) }
                    itemsIndexed(results.songs, key = { _, s -> "so-" + s.id }) { index, song ->
                        SongRow(server, song, showArt = true) { onPlay(results.songs, index, null) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SongList(
    server: MusicServer,
    key: String,
    load: suspend () -> List<ServerSong>,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    offline: Set<String> = emptySet(),
    onDownload: ((List<ServerSong>) -> Unit)? = null,
) {
    Loaded(key = key, load = load) { songs ->
        if (songs.isEmpty()) {
            Empty()
            return@Loaded
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(songs, 0, false) }) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.nd_play_all))
                    }
                    OutlinedButton(onClick = { onPlay(songs, (songs.indices).random(), true) }) {
                        Icon(Icons.Default.Shuffle, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.nd_shuffle))
                    }
                    if (onDownload != null) {
                        OutlinedButton(onClick = { onDownload(songs) }) {
                            Icon(Icons.Outlined.Download, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.nd_download))
                        }
                    }
                }
                HorizontalDivider()
            }
            itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { index, song ->
                SongRow(server, song, showArt = false, downloaded = song.id in offline) { onPlay(songs, index, null) }
            }
        }
    }
}

@Composable
private fun AlbumRow(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    ListRow(
        title = album.name,
        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
        art = { ArtImage(cover, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 24.dp) } },
        onClick = onClick,
    )
}

@Composable
private fun ArtistRow(artist: ServerArtist, onClick: () -> Unit) {
    ListRow(
        title = artist.name,
        subtitle = artist.albumCount?.let { stringResource(Res.string.nd_album_count, it) }.orEmpty(),
        art = { ThumbPlaceholder(Icons.Outlined.Person, 24.dp) },
        onClick = onClick,
    )
}

@Composable
private fun SongRow(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean = false, onClick: () -> Unit) {
    val cover = if (showArt) rememberCover(server, song.coverId) else null
    ListRow(
        title = song.title,
        subtitle = listOfNotNull(song.artist, song.durationMs?.let(::formatDuration)).joinToString(" · "),
        art = if (showArt) {
            { ArtImage(cover, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 24.dp) } }
        } else {
            null
        },
        leading = if (showArt) null else song.track?.toString(),
        downloaded = downloaded,
        onClick = onClick,
    )
}

@Composable
private fun rememberCover(server: MusicServer, id: String?): String? {
    var url by remember(server, id) { mutableStateOf<String?>(null) }
    LaunchedEffect(server, id) {
        if (id == null) return@LaunchedEffect
        url = try {
            server.coverUrl(id, size = 300)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return url
}

@Composable
private fun ListRow(
    title: String,
    subtitle: String,
    art: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)?,
    onClick: () -> Unit,
    leading: String? = null,
    downloaded: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            art != null -> Box(Modifier.size(48.dp), content = art)
            leading != null -> Text(leading, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(32.dp))
        }
        if (art != null) Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (downloaded) {
            Icon(
                Icons.Outlined.DownloadDone,
                stringResource(Res.string.nd_downloaded),
                Modifier.padding(start = 8.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = (total % 60).toString().padStart(2, '0')
    return "${total / 60}:$s"
}
