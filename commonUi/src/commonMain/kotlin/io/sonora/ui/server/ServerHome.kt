package io.sonora.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.library.entityMenu
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.CoverLabel
import io.sonora.ui.widgets.HomeShelfHeader
import io.sonora.ui.widgets.NewShelfCard
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalRefreshRequests
import io.ymusic.ui.LocalShelfRefresh
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_favorite_albums
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.smart_server_new
import io.ymusic.ui.server.rememberAlbumMark
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A server's Home: shelves of its albums, newest, most played, random and favorites, as far as it can sort, then its favorite [artists]. */
@Composable
internal fun ServerHome(
    server: MusicServer,
    showcase: @Composable () -> Unit,
    mixes: @Composable () -> Unit,
    playlists: @Composable () -> Unit,
    /** The favorite albums of a server that lists none itself. */
    favoriteAlbums: @Composable () -> Unit,
    artists: @Composable () -> Unit,
    onAlbum: (ServerAlbum) -> Unit,
    onSeeAll: (AlbumSort) -> Unit,
) {
    val shelves = listOf(
        AlbumSort.Recent to Res.string.server_home_recent,
        AlbumSort.MostPlayed to Res.string.server_home_most_played,
        AlbumSort.Random to Res.string.server_home_random,
        AlbumSort.Starred to Res.string.auto_favorite_albums,
    ).filter { it.first in server.albumSorts }
    val refresh = remember(server) { ShelfRefresh() }
    val refreshRequests = LocalRefreshRequests.current
    LaunchedEffect(refresh, refreshRequests) { refreshRequests?.collect { asked -> refresh.follow(asked) } }
    CompositionLocalProvider(LocalShelfRefresh provides refresh) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            TrackScroll { scroll.value > 0 }
            StaleShelvesNotice(refresh)
            showcase()
            mixes()
            playlists()
            shelves.forEach { (sort, title) -> AlbumShelf(server, sort, title, onAlbum) { onSeeAll(sort) } }
            if (AlbumSort.Starred !in server.albumSorts) favoriteAlbums()
            artists()
        }
    }
}

@Composable
internal fun AlbumShelf(
    server: MusicServer,
    sort: AlbumSort,
    title: StringResource,
    onAlbum: (ServerAlbum) -> Unit,
    count: Int = SHELF_SIZE,
    onSeeAll: () -> Unit,
) = AlbumShelf(server, sort to count, title, { server.albums(sort, start = 0, count = count) }, onAlbum, onSeeAll)

private const val STARRED_LOOKUP = 500

/** The albums of the songs played last, newest first; empty where the server keeps no play dates. */
internal suspend fun recentlyPlayedAlbums(server: MusicServer, count: Int = SHELF_SIZE): List<ServerAlbum> {
    if (SongSort.RecentlyPlayed !in server.songSorts) return emptyList()
    // A song says nothing of its album's heart; an album the server lists among the favorites is shown as it lists it.
    val starred = if (AlbumSort.Starred in server.albumSorts) server.albums(AlbumSort.Starred, start = 0, count = STARRED_LOOKUP).associateBy { it.id } else emptyMap()
    return server.songs(SongSort.RecentlyPlayed, LibraryFilter(), start = 0, count = count * 5)
        .filter { it.albumId != null }
        .distinctBy { it.albumId }
        .take(count)
        .map { starred[it.albumId] ?: ServerAlbum(it.albumId!!, it.album ?: it.title, it.artist, it.artistId, year = null, songCount = 0, coverId = it.coverId) }
}

/** A row of albums under [title]; [key] tells shelves apart, [load] lists them. */
@Composable
internal fun AlbumShelf(
    server: MusicServer,
    key: Any,
    title: StringResource,
    load: suspend () -> List<ServerAlbum>,
    onAlbum: (ServerAlbum) -> Unit,
    onSeeAll: () -> Unit,
) {
    var attempt by remember(server, key) { mutableStateOf(0) }
    val loaded = rememberCachedLoad("albums:${server.account.id}:$key", ServerAlbumsCodec, attempt, load = load)
    val albums = loaded.value
    if (albums != null && albums.isEmpty()) return
    HomeShelfHeader(stringResource(title), onSeeAll)
    when {
        albums != null -> ShelfItems(albums, key = { it.id }) { album -> AlbumCard(server, album) { onAlbum(album) } }
        loaded.error != null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
    }
}

/** The server's playlists; hidden when it has none. */
@Composable
internal fun PlaylistShelf(
    server: MusicServer,
    log: Logger?,
    version: Int,
    onNew: (() -> Unit)?,
    onNewSmart: (() -> Unit)?,
    onSeeAll: () -> Unit,
    onOpen: (ServerPlaylist) -> Unit,
) {
    var attempt by remember(server) { mutableStateOf(0) }
    var result by remember(server) { mutableStateOf<Result<List<ServerPlaylist>>?>(null) }
    LaunchedEffect(server, attempt, version) {
        result = try {
            Result.success(server.playlists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "server playlists shelf failed to load", e)
            Result.failure(e)
        }
    }
    val playlists = result?.getOrNull()
    if (playlists != null && playlists.isEmpty() && onNew == null) return
    HomeShelfHeader(stringResource(Res.string.home_playlists), onSeeAll)
    when {
        result == null -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        playlists == null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onNew != null) {
                item(key = "new") { NewShelfCard(Symbols.Default.Add, stringResource(Res.string.playlist_create_title), onNew) }
            }
            if (onNewSmart != null) {
                item(key = "new-smart") { NewShelfCard(Symbols.Default.AutoAwesome, stringResource(Res.string.smart_server_new), onNewSmart) }
            }
            items(playlists, key = { it.id }) { playlist ->
                val cover = rememberCover(server, playlist.coverId)
                ArtShelfCard(
                    cover,
                    playlist.name,
                    null,
                    Symbols.AutoMirrored.Outlined.QueueMusic,
                    overlay = { CoverLabel(pluralStringResource(Res.plurals.n_songs, playlist.songCount, playlist.songCount)) },
                    menu = entityMenu(playlist.canonical(server.account).withArtwork(cover)),
                ) { onOpen(playlist) }
            }
        }
    }
}

@Composable
internal fun AlbumCard(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    ArtShelfCard(
        cover,
        album.name,
        album.artist,
        Symbols.Outlined.Album,
        overlay = { CoverBadgeMarks(rememberAlbumMark(server, album)) },
        menu = entityMenu(album.canonical(server.account).withArtwork(cover)),
        onClick = onClick,
    )
}

internal const val SHELF_SIZE = 12
private val SHELF_HEIGHT = 190.dp
