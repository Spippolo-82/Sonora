package io.sonora.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_empty
import io.ymusic.ui.resources.nd_load_more
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_search_hint
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.smart_server_new
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AlbumsTab(server: MusicServer, initialSort: AlbumSort? = null, onOpen: (ServerAlbum) -> Unit) {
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
                        loading -> PageLoadingIndicator()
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
internal fun ArtistsTab(server: MusicServer, albumArtists: Boolean = false, starred: Boolean = false, onOpen: (ServerArtist) -> Unit) {
    val load: suspend () -> List<ServerArtist> = when {
        starred -> server::starredArtists
        albumArtists -> server::albumArtists
        else -> server::artists
    }
    Loaded(key = Triple(server, albumArtists, starred), load = load) { artists ->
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
internal fun PlaylistsTab(
    server: MusicServer,
    version: Int,
    onNew: (() -> Unit)?,
    onNewSmart: (() -> Unit)?,
    onOpen: (ServerPlaylist) -> Unit,
) {
    Loaded(key = server to version, load = { server.playlists() }) { playlists ->
        if (playlists.isEmpty() && onNew == null) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                if (onNew != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.playlist_create_title),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.Add, 24.dp) },
                            onClick = onNew,
                        )
                    }
                }
                if (onNewSmart != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.smart_server_new),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.AutoAwesome, 24.dp) },
                            onClick = onNewSmart,
                        )
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    ListRow(
                        title = playlist.name,
                        subtitle = stringResource(Res.string.nd_song_count, playlist.songCount),
                        art = { ThumbPlaceholder(if (playlist.smart) Symbols.Default.AutoAwesome else Symbols.AutoMirrored.Outlined.QueueMusic, 24.dp) },
                        onClick = { onOpen(playlist) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchTab(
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
