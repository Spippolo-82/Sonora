package io.sonora.ui.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.SongSort
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CardTextInset
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalRefreshRequests
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.LocalShelfRefresh
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.ShelfTitleStyle
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icon
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.resources.server_see_all
import io.ymusic.ui.resources.smart_server_new
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A server's Home: shelves of its albums, newest, most played, random and favorites, as far as it can sort. */
@Composable
internal fun ServerHome(
    server: MusicServer,
    showcase: @Composable () -> Unit,
    mixes: @Composable () -> Unit,
    playlists: @Composable () -> Unit,
    onAlbum: (ServerAlbum) -> Unit,
    onSeeAll: (AlbumSort) -> Unit,
) {
    val shelves = listOf(
        AlbumSort.Recent to Res.string.server_home_recent,
        AlbumSort.MostPlayed to Res.string.server_home_most_played,
        AlbumSort.Random to Res.string.server_home_random,
        AlbumSort.Starred to Res.string.server_home_starred,
    ).filter { it.first in server.albumSorts }
    val refresh = remember(server) { ShelfRefresh() }
    val refreshRequests = LocalRefreshRequests.current
    LaunchedEffect(refresh, refreshRequests) { refreshRequests?.collect { refresh.attempt++ } }
    CompositionLocalProvider(LocalShelfRefresh provides refresh) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            StaleShelvesNotice(refresh)
            showcase()
            mixes()
            playlists()
            shelves.forEach { (sort, title) -> AlbumShelf(server, sort, title, onAlbum) { onSeeAll(sort) } }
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

/** The albums of the songs played last, newest first; empty where the server keeps no play dates. */
internal suspend fun recentlyPlayedAlbums(server: MusicServer, count: Int = SHELF_SIZE): List<ServerAlbum> {
    if (SongSort.RecentlyPlayed !in server.songSorts) return emptyList()
    return server.songs(SongSort.RecentlyPlayed, LibraryFilter(), start = 0, count = count * 5)
        .filter { it.albumId != null }
        .distinctBy { it.albumId }
        .take(count)
        .map { ServerAlbum(it.albumId!!, it.album ?: it.title, it.artist, it.artistId, year = null, songCount = 0, coverId = it.coverId) }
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
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = ShelfTitleStyle, modifier = Modifier.weight(1f))
        TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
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
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.home_playlists), style = ShelfTitleStyle, modifier = Modifier.weight(1f))
        TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
    when {
        result == null -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        playlists == null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onNew != null) {
                item(key = "new") { NewPlaylistCard(Symbols.Default.Add, stringResource(Res.string.playlist_create_title), onNew) }
            }
            if (onNewSmart != null) {
                item(key = "new-smart") { NewPlaylistCard(Symbols.Default.AutoAwesome, stringResource(Res.string.smart_server_new), onNewSmart) }
            }
            items(playlists, key = { it.id }) { playlist ->
                Column(Modifier.width(CARD_SIZE).clip(RoundedCornerShape(12.dp)).clickable { onOpen(playlist) }.padding(bottom = CardTextBottom)) {
                    Box(Modifier.size(CARD_SIZE).clip(RoundedCornerShape(12.dp))) {
                        ArtImage(null, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 40.dp) }
                    }
                    Column(Modifier.padding(horizontal = CardTextInset)) {
                        Text(playlist.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        Text(stringResource(Res.string.nd_song_count, playlist.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistCard(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(CARD_SIZE).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(bottom = CardTextBottom)) {
        Box(Modifier.size(CARD_SIZE).clip(RoundedCornerShape(12.dp))) {
            ArtImage(null, RoundedCornerShape(12.dp)) { ThumbPlaceholder(icon, 40.dp) }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = CardTextInset, end = CardTextInset),
        )
    }
}

@Composable
private fun AlbumCard(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    val size = CARD_SIZE * LocalShelfLayout.current.scale
    Column(Modifier.width(size).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(bottom = CardTextBottom)) {
        Box(Modifier.size(size).clip(RoundedCornerShape(12.dp))) {
            ArtImage(cover, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
            CoverBadgeMarks(album.starred, album.rating)
        }
        Column(Modifier.padding(horizontal = CardTextInset)) {
            Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            album.artist?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val SHELF_SIZE = 12
private val CARD_SIZE = 140.dp
private val SHELF_HEIGHT = 190.dp
