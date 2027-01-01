package io.sonora.core.marks

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.deviceAlbum
import io.sonora.ui.sources.shows
import io.ymusic.ui.AppGraph
import io.ymusic.ui.localAlbums
import io.ymusic.ui.localArtUrl
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The albums with a heart of the sources that are on, beside the ones [server] lists itself: the device's first. */
suspend fun favoriteAlbumsBeside(graph: AppGraph, server: MusicServer?): List<CanonicalAlbum> {
    val lists = server?.takeIf { AlbumSort.Starred in it.albumSorts }
    val active = activeSources(graph)
    val hearts = graph.marks.hearts().first().filter { it.entityType == MediaEntityType.Album && active.shows(graph, it) }
    val (named, elsewhere) = hearts.partition { it.sourceType == LocalSource.SOURCE_TYPE }
    val device = if (named.isEmpty()) {
        emptyList()
    } else {
        withContext(Dispatchers.IO) { localAlbums(graph.mediaStore?.allItems().orEmpty()) }
            .filter { LocalSource.markUri(MediaEntityType.Album, it.name) in named }
            .map { deviceAlbum(it.name, it.artist, localArtUrl(it.songs.first())) }
    }
    return device + albumsOf(graph, elsewhere.filter { !lists.tellsOf(it) })
}

/** Whether [uri] is this server's, whose own lists tell of it. */
internal fun MusicServer?.tellsOf(uri: MediaUri): Boolean =
    this != null && uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(account)

/** The albums [uris] name, from their songs; one its source does not tell of now is left out. */
internal suspend fun albumsOf(graph: AppGraph, uris: List<MediaUri>): List<CanonicalAlbum> = eachOf(graph, uris) { pages, uri ->
    pages.albumTracks(uri).firstOrNull()?.let { song -> song.album?.let { CanonicalAlbum(uri, it.title, song.artists, artworkUrl = song.artworkUrl) } }
}

/** The artists [uris] name; one its source does not tell of now is left out. */
internal suspend fun artistsOf(graph: AppGraph, uris: List<MediaUri>): List<CanonicalArtist> = eachOf(graph, uris) { pages, uri -> pages.artist(uri) }

private suspend fun <T : Any> eachOf(graph: AppGraph, uris: List<MediaUri>, read: suspend (EntityPagesCapability, MediaUri) -> T?): List<T> = coroutineScope {
    val turns = Semaphore(LOOKUPS_AT_ONCE)
    uris.map { uri ->
        async {
            try {
                graph.core.sources.offer<EntityPagesCapability>(uri)?.let { pages -> turns.withPermit { read(pages, uri) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("favorites")?.log(Logger.Level.WARN, "a marked ${uri.entityType} could not be read; it is left out", e)
                null
            }
        }
    }.awaitAll().filterNotNull()
}

private const val LOOKUPS_AT_ONCE = 6
