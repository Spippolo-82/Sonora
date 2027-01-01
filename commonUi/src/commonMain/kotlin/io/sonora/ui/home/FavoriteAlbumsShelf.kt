package io.sonora.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.entityMenu
import io.sonora.ui.server.AlbumCard
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.shows
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.LocalAlbum
import io.ymusic.ui.LocalAlbumCard
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.serverSourceKey
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.stringResource

/** An album with a heart, as its source gives it. */
private sealed interface FavoriteAlbum {
    val key: String

    class Listed(val album: ServerAlbum) : FavoriteAlbum {
        override val key get() = "s:" + album.id
    }

    class Device(val album: LocalAlbum) : FavoriteAlbum {
        override val key get() = "l:" + album.name
    }

    class Kept(val album: CanonicalAlbum) : FavoriteAlbum {
        override val key get() = album.uri.toString()
    }
}

/**
 * The favorite albums of every source that is on: the ones [server] lists, and the ones with a heart kept here, of the
 * device ([local]) and of servers that list none. [onSeeAll] gets the key of the only source there is, null for several.
 */
@Composable
internal fun FavoriteAlbumsShelf(
    graph: AppGraph,
    server: MusicServer?,
    active: ActiveSources,
    local: List<LocalAlbum>,
    count: Int,
    onServerAlbum: (ServerAlbum) -> Unit,
    onLocalAlbum: (LocalAlbum) -> Unit,
    opener: CanonicalOpener?,
    onSeeAll: (String?) -> Unit,
) {
    val lists = server?.takeIf { AlbumSort.Starred in it.albumSorts }
    var attempt by remember(lists) { mutableStateOf(0) }
    val loaded = rememberCachedLoad("albums:${lists?.account?.id}:${AlbumSort.Starred to count}", ServerAlbumsCodec, attempt) {
        lists?.albums(AlbumSort.Starred, start = 0, count = count).orEmpty()
    }
    val listed = loaded.value.orEmpty()
    val hearts by remember(graph) { graph.marks.hearts() }.collectAsState(emptyList())
    val named = remember(hearts) { hearts.filterTo(HashSet()) { it.sourceType == LocalSource.SOURCE_TYPE && it.entityType == MediaEntityType.Album } }
    val device = remember(named, local) { local.filter { LocalSource.markUri(MediaEntityType.Album, it.name) in named } }
    val elsewhere = remember(hearts, active, lists) {
        hearts.filter { it.entityType == MediaEntityType.Album && it.sourceType != LocalSource.SOURCE_TYPE && active.shows(graph, it) && !lists.tellsOf(it) }.take(count)
    }
    val kept by produceState(emptyList<CanonicalAlbum>(), elsewhere) { value = albumsOf(graph, elsewhere) }
    val lanes = listOf(listed.map(FavoriteAlbum::Listed), device.map(FavoriteAlbum::Device), kept.map(FavoriteAlbum::Kept))
    val albums = (0 until count).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }.take(count)
    if (albums.isEmpty() && loaded.value != null) return
    val only = when {
        device.isEmpty() && kept.isEmpty() -> lists?.let { serverSourceKey(it.account) }
        listed.isEmpty() && kept.isEmpty() -> AppSource.Local.key
        else -> null
    }
    HomeShelfHeader(stringResource(Res.string.server_home_starred)) { onSeeAll(only) }
    if (albums.isEmpty()) {
        if (loaded.error == null) ShelfLoading() else ShelfRetry { attempt++ }
        return
    }
    ShelfItems(albums, key = { it.key }) { favorite ->
        when (favorite) {
            is FavoriteAlbum.Listed -> lists?.let { AlbumCard(it, favorite.album) { onServerAlbum(favorite.album) } }
            is FavoriteAlbum.Device -> LocalAlbumCard(favorite.album) { onLocalAlbum(favorite.album) }
            is FavoriteAlbum.Kept -> KeptAlbumCard(favorite.album) { opener?.open(favorite.album) }
        }
    }
}

@Composable
private fun ShelfRetry(onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp)) { TextButton(onClick = onRetry) { Text(stringResource(Res.string.nd_retry)) } }
}

@Composable
private fun KeptAlbumCard(album: CanonicalAlbum, onClick: () -> Unit) {
    val mark = rememberCoverMark(album.uri)
    val artist = album.artists.joinToString(", ") { it.name }.ifEmpty { null }
    ArtShelfCard(album.artworkUrl, album.title, artist, Symbols.Outlined.Album, overlay = { CoverBadgeMarks(mark) }, menu = entityMenu(album), onClick = onClick)
}

private fun MusicServer?.tellsOf(uri: MediaUri): Boolean =
    this != null && uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(account)

/** The albums [uris] name, from their songs; one its source does not tell of now is left out. */
private suspend fun albumsOf(graph: AppGraph, uris: List<MediaUri>): List<CanonicalAlbum> = coroutineScope {
    uris.map { uri ->
        async {
            try {
                graph.core.sources.offer<EntityPagesCapability>(uri)?.albumTracks(uri)?.firstOrNull()?.let { song ->
                    song.album?.let { CanonicalAlbum(uri, it.title, song.artists, artworkUrl = song.artworkUrl) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("merged-home")?.log(Logger.Level.WARN, "a favorite album could not be read; it is left out", e)
                null
            }
        }
    }.awaitAll().filterNotNull()
}
