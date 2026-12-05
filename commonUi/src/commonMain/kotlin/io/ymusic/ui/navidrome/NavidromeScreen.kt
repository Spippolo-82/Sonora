@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.ymusic.ui.navidrome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_album_count
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_connection_error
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val KEY_URL = "navidrome.url"
private const val KEY_USER = "navidrome.user"
private const val KEY_PASSWORD = "navidrome.password"

private sealed interface NdRoute {
    data class Album(val album: NdAlbum) : NdRoute
    data class Artist(val artist: NdArtist) : NdRoute
    data class Playlist(val playlist: NdPlaylist) : NdRoute
}

private enum class NdTab(val label: StringResource) {
    Albums(Res.string.nd_tab_albums),
    Artists(Res.string.nd_tab_artists),
    Playlists(Res.string.nd_tab_playlists),
    Search(Res.string.nd_tab_search),
}

private val sortLabels = mapOf(
    NdAlbumSort.Recent to Res.string.nd_sort_recent,
    NdAlbumSort.Name to Res.string.nd_sort_name,
    NdAlbumSort.Artist to Res.string.nd_sort_artist,
    NdAlbumSort.Year to Res.string.nd_sort_year,
    NdAlbumSort.Random to Res.string.nd_sort_random,
    NdAlbumSort.MostPlayed to Res.string.nd_sort_most_played,
    NdAlbumSort.Starred to Res.string.nd_sort_starred,
)

/** What went wrong, in the words the screen shows. */
private fun errorText(error: Throwable): StringResource =
    if (error is NavidromeAuthException) Res.string.nd_bad_credentials else Res.string.nd_connection_error

@Composable
fun NavidromeScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val settings = graph.settings
    val url by remember(settings) { settings.string(KEY_URL, "") }.collectAsState()
    val user by remember(settings) { settings.string(KEY_USER, "") }.collectAsState()
    val password by remember(settings) { settings.string(KEY_PASSWORD, "") }.collectAsState()
    val scope = rememberCoroutineScope()

    if (url.isEmpty() || user.isEmpty()) {
        NavidromeLogin(initialUrl = url, initialUser = user) { account ->
            settings.putString(KEY_URL, account.baseUrl)
            settings.putString(KEY_USER, account.username)
            settings.putString(KEY_PASSWORD, account.password)
        }
        return
    }
    val client = remember(url, user, password) { NavidromeClient(NavidromeAccount(url, user, password)) }
    NavidromeBrowser(
        client = client,
        coordinator = coordinator,
        onSignOut = {
            scope.launch {
                settings.remove(KEY_PASSWORD)
                settings.remove(KEY_USER)
            }
        },
    )
}

@Composable
private fun NavidromeLogin(
    initialUrl: String,
    initialUser: String,
    onSignedIn: suspend (NavidromeAccount) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var user by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Navidrome", style = MaterialTheme.typography.headlineSmall)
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
                val base = if ("://" in url) url else "https://$url"
                val account = NavidromeAccount(base.trimEnd('/'), user, password)
                scope.launch {
                    try {
                        NavidromeClient(account).login()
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
    }
}

@Composable
private fun NavidromeBrowser(
    client: NavidromeClient,
    coordinator: PlaybackCoordinator,
    onSignOut: () -> Unit,
) {
    val stack = remember(client) { mutableStateListOf<NdRoute>() }
    var tab by remember(client) { mutableStateOf(NdTab.Albums) }
    NestedBackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

    val scope = rememberCoroutineScope()
    var playError by remember(client) { mutableStateOf<StringResource?>(null) }
    val play: (List<NdSong>, Int, Boolean?) -> Unit = { songs, index, shuffle ->
        scope.launch {
            playError = null
            try {
                val session = client.login()
                coordinator.playServer(songs.map { client.playable(session, it) }, index.coerceIn(0, songs.lastIndex), shuffle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        playError?.let {
            Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        when (val route = stack.lastOrNull()) {
            null -> {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.nd_signed_in_as, client.account.username, client.account.baseUrl.substringAfter("://")),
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
                    NdTab.entries.forEach { t ->
                        Tab(selected = tab == t, onClick = { tab = t }, text = { Text(stringResource(t.label)) })
                    }
                }
                when (tab) {
                    NdTab.Albums -> AlbumsTab(client) { stack.add(NdRoute.Album(it)) }
                    NdTab.Artists -> ArtistsTab(client) { stack.add(NdRoute.Artist(it)) }
                    NdTab.Playlists -> PlaylistsTab(client) { stack.add(NdRoute.Playlist(it)) }
                    NdTab.Search -> SearchTab(
                        client,
                        onAlbum = { stack.add(NdRoute.Album(it)) },
                        onArtist = { stack.add(NdRoute.Artist(it)) },
                        onPlay = play,
                    )
                }
            }
            is NdRoute.Album -> {
                DetailHeader(route.album.name, route.album.artist) { stack.removeAt(stack.lastIndex) }
                SongList(client, key = route.album.id, load = { client.albumSongs(route.album.id) }, onPlay = play)
            }
            is NdRoute.Playlist -> {
                DetailHeader(route.playlist.name, null) { stack.removeAt(stack.lastIndex) }
                SongList(client, key = route.playlist.id, load = { client.playlistSongs(route.playlist.id) }, onPlay = play)
            }
            is NdRoute.Artist -> {
                DetailHeader(route.artist.name, null) { stack.removeAt(stack.lastIndex) }
                Loaded(key = route.artist.id, load = { client.artistAlbums(route.artist.id) }) { albums ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(albums, key = { it.id }) { album -> AlbumRow(client, album) { stack.add(NdRoute.Album(album)) } }
                    }
                }
            }
        }
    }
}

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
private fun AlbumsTab(client: NavidromeClient, onOpen: (NdAlbum) -> Unit) {
    var sort by remember(client) { mutableStateOf(NdAlbumSort.Recent) }
    val albums = remember(client, sort) { mutableStateListOf<NdAlbum>() }
    var end by remember(client, sort) { mutableStateOf(false) }
    var loading by remember(client, sort) { mutableStateOf(false) }
    var error by remember(client, sort) { mutableStateOf<Throwable?>(null) }
    var page by remember(client, sort) { mutableStateOf(0) }

    LaunchedEffect(client, sort, page) {
        loading = true
        error = null
        try {
            val next = client.albums(sort, start = albums.size)
            albums.addAll(next)
            end = next.size < NavidromeClient.PAGE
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
            items(NdAlbumSort.entries) { s ->
                FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(stringResource(sortLabels.getValue(s))) })
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(albums, key = { it.id }) { album -> AlbumRow(client, album) { onOpen(album) } }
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
private fun ArtistsTab(client: NavidromeClient, onOpen: (NdArtist) -> Unit) {
    Loaded(key = client, load = { client.artists(count = 5000) }) { artists ->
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
private fun PlaylistsTab(client: NavidromeClient, onOpen: (NdPlaylist) -> Unit) {
    Loaded(key = client, load = { client.playlists() }) { playlists ->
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

private class SearchResults(val songs: List<NdSong>, val albums: List<NdAlbum>, val artists: List<NdArtist>)

@Composable
private fun SearchTab(
    client: NavidromeClient,
    onAlbum: (NdAlbum) -> Unit,
    onArtist: (NdArtist) -> Unit,
    onPlay: (List<NdSong>, Int, Boolean?) -> Unit,
) {
    var query by remember(client) { mutableStateOf("") }
    var submitted by remember(client) { mutableStateOf("") }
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
        Loaded(key = client to submitted, load = {
            SearchResults(client.searchSongs(submitted), client.searchAlbums(submitted), client.searchArtists(submitted))
        }) { results ->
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
                    items(results.albums, key = { "al-" + it.id }) { album -> AlbumRow(client, album) { onAlbum(album) } }
                }
                if (results.songs.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_songs) }
                    itemsIndexed(results.songs, key = { _, s -> "so-" + s.id }) { index, song ->
                        SongRow(client, song, showArt = true) { onPlay(results.songs, index, null) }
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
    client: NavidromeClient,
    key: String,
    load: suspend () -> List<NdSong>,
    onPlay: (List<NdSong>, Int, Boolean?) -> Unit,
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
                }
                HorizontalDivider()
            }
            itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { index, song ->
                SongRow(client, song, showArt = false) { onPlay(songs, index, null) }
            }
        }
    }
}

@Composable
private fun AlbumRow(client: NavidromeClient, album: NdAlbum, onClick: () -> Unit) {
    val cover = rememberCover(client, "al-${album.id}")
    ListRow(
        title = album.name,
        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
        art = { ArtImage(cover, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 24.dp) } },
        onClick = onClick,
    )
}

@Composable
private fun ArtistRow(artist: NdArtist, onClick: () -> Unit) {
    ListRow(
        title = artist.name,
        subtitle = stringResource(Res.string.nd_album_count, artist.albumCount),
        art = { ThumbPlaceholder(Icons.Outlined.Person, 24.dp) },
        onClick = onClick,
    )
}

@Composable
private fun SongRow(client: NavidromeClient, song: NdSong, showArt: Boolean, onClick: () -> Unit) {
    val cover = if (showArt) rememberCover(client, song.albumId?.let { "al-$it" } ?: song.id) else null
    ListRow(
        title = song.title,
        subtitle = listOfNotNull(song.artist, song.durationMs?.let(::formatDuration)).joinToString(" · "),
        art = if (showArt) {
            { ArtImage(cover, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 24.dp) } }
        } else {
            null
        },
        leading = if (showArt) null else song.track?.toString(),
        onClick = onClick,
    )
}

@Composable
private fun rememberCover(client: NavidromeClient, id: String): String? {
    var url by remember(client, id) { mutableStateOf<String?>(null) }
    LaunchedEffect(client, id) {
        url = try {
            client.coverUrl(client.login(), id, size = 300)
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
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = (total % 60).toString().padStart(2, '0')
    return "${total / 60}:$s"
}
