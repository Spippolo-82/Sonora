package io.sonora.core.marks

import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.library.deviceArtist
import io.sonora.ui.sources.shows
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.localArtUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The artists with a heart of the sources that are on, beside the ones [server] lists itself: the device's first. */
suspend fun favoriteArtistsBeside(graph: AppGraph, server: MusicServer?): List<CanonicalArtist> {
    val lists = server?.takeIf { it.starsArtists }
    val active = activeSources(graph)
    val hearts = graph.marks.hearts().first().filter { it.entityType == MediaEntityType.Artist && active.shows(graph, it) }
    val (named, elsewhere) = hearts.partition { it.sourceType == LocalSource.SOURCE_TYPE }
    val device = if (named.isEmpty()) {
        emptyList()
    } else {
        withContext(Dispatchers.IO) { songOfEachArtist(graph.mediaStore?.allItems().orEmpty()) }
            .filter { LocalSource.markUri(MediaEntityType.Artist, it.artist) in named }
            .map { deviceArtist(it.artist.orEmpty(), localArtUrl(it)) }
    }
    return device + artistsOf(graph, elsewhere.filter { !lists.tellsOf(it) })
}

/** One of [songs] for each artist they name. */
internal fun songOfEachArtist(songs: List<MediaStoreItem>): List<MediaStoreItem> =
    songs.filter { !it.artist.isNullOrBlank() }.distinctBy<MediaStoreItem, MediaUri?> { LocalSource.markUri(MediaEntityType.Artist, it.artist) }
