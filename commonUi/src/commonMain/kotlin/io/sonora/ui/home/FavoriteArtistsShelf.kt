package io.sonora.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.marks.CoverMark
import io.sonora.core.marks.tellsOf
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerArtist
import io.sonora.ui.library.deviceArtist
import io.sonora.ui.library.entityMenu
import io.sonora.ui.server.canonical
import io.sonora.ui.server.rememberCover
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.shows
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.ServerArtistsCodec
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_favorite_artists
import io.ymusic.ui.serverSourceKey
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.resources.stringResource

/** An artist with a heart, as its source gives it. */
private sealed interface FavoriteArtist {
    val key: String

    class Listed(val artist: ServerArtist) : FavoriteArtist {
        override val key get() = "s:" + artist.id
    }

    class Device(val name: String, val song: MediaStoreItem) : FavoriteArtist {
        override val key get() = "l:" + name
    }

    class Kept(val artist: CanonicalArtist) : FavoriteArtist {
        override val key get() = artist.uri.toString()
    }
}

/** Where a tap on an artist leads, by who gave it. */
internal class FavoriteArtistOpeners(
    val onServer: (ServerArtist) -> Unit,
    val onLocal: (MediaStoreItem) -> Unit,
    val other: CanonicalOpener?,
)

/** The artists with a heart of every source that is on, as [FavoriteAlbumsShelf] does for the albums; [local] is a song of each of the device's artists. */
@Composable
internal fun FavoriteArtistsShelf(
    graph: AppGraph,
    server: MusicServer?,
    active: ActiveSources,
    local: List<MediaStoreItem>,
    count: Int,
    openers: FavoriteArtistOpeners,
    onSeeAll: (String?) -> Unit,
) {
    val lists = server?.takeIf { it.starsArtists }
    var attempt by remember(lists) { mutableStateOf(0) }
    val loaded = rememberCachedLoad("artists:${lists?.account?.id}:starred", ServerArtistsCodec, attempt) { lists?.starredArtists().orEmpty() }
    val listed = loaded.value.orEmpty()
    val hearts by remember(graph) { graph.marks.hearts() }.collectAsState(emptyList())
    val artists = remember(hearts) { hearts.filter { it.entityType == MediaEntityType.Artist } }
    val device = remember(artists, local) { deviceArtists(artists, local) }
    val elsewhere = remember(artists, active, lists) {
        artists.filter { it.sourceType != LocalSource.SOURCE_TYPE && active.shows(graph, it) && !lists.tellsOf(it) }.take(count)
    }
    val kept by produceState(emptyList<CanonicalArtist>(), elsewhere) { value = artistsOf(graph, elsewhere) }
    val lanes = listOf(listed.map(FavoriteArtist::Listed), device, kept.map(FavoriteArtist::Kept))
    val shown = (0 until count).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }.take(count)
    if (shown.isEmpty() && loaded.value != null) return
    val only = when {
        device.isEmpty() && kept.isEmpty() -> lists?.let { serverSourceKey(it.account) }
        listed.isEmpty() && kept.isEmpty() -> AppSource.Local.key
        else -> null
    }
    HomeShelfHeader(stringResource(Res.string.home_favorite_artists)) { onSeeAll(only) }
    if (shown.isEmpty()) {
        if (loaded.error == null) ShelfLoading() else ShelfRetry { attempt++ }
        return
    }
    ShelfItems(shown, key = { it.key }) { favorite ->
        when (favorite) {
            is FavoriteArtist.Listed -> lists?.let { from ->
                val artist = remember(from, favorite.artist) { favorite.artist.canonical(from.account) }
                val cover = rememberCover(from, favorite.artist.coverId)
                val mark = rememberCoverMark(artist.uri, true, null)
                ArtistShelfCard(artist.copy(artworkUrl = cover), mark) { openers.onServer(favorite.artist) }
            }
            is FavoriteArtist.Device -> {
                val mark = rememberCoverMark(remember(favorite.name) { LocalSource.markUri(MediaEntityType.Artist, favorite.name) })
                ArtistShelfCard(deviceArtist(favorite.name, localArtUrl(favorite.song)), mark) { openers.onLocal(favorite.song) }
            }
            is FavoriteArtist.Kept -> ArtistShelfCard(favorite.artist, rememberCoverMark(favorite.artist.uri)) { openers.other?.open(favorite.artist) }
        }
    }
}

@Composable
private fun ArtistShelfCard(artist: CanonicalArtist, mark: CoverMark, onClick: () -> Unit) = ArtShelfCard(
    artist.artworkUrl,
    artist.name,
    null,
    Symbols.Outlined.Person,
    round = true,
    overlay = { CoverBadgeMarks(mark, round = true) },
    menu = entityMenu(artist),
    onClick = onClick,
)

private fun deviceArtists(hearts: List<MediaUri>, songs: List<MediaStoreItem>): List<FavoriteArtist.Device> {
    val named = hearts.filterTo(HashSet()) { it.sourceType == LocalSource.SOURCE_TYPE }
    return songs.filter { LocalSource.markUri(MediaEntityType.Artist, it.artist) in named }.map { FavoriteArtist.Device(it.artist.orEmpty(), it) }
}

/** The artists [uris] name; one its source does not tell of now is left out. */
private suspend fun artistsOf(graph: AppGraph, uris: List<MediaUri>): List<CanonicalArtist> = coroutineScope {
    uris.map { uri ->
        async {
            try {
                graph.core.sources.offer<EntityPagesCapability>(uri)?.artist(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("merged-home")?.log(Logger.Level.WARN, "a favorite artist could not be read; it is left out", e)
                null
            }
        }
    }.awaitAll().filterNotNull()
}
