package io.sonora.source.local

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.Page
import io.sonora.core.spi.PageRequest
import io.sonora.core.spi.SearchResults
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.ymusic.mediastore.model.MediaStoreItem
import kmpcommon.uri.filePath
import okio.Path.Companion.toPath

/** Streaming, search and browsing of the device library, matched as the Library's own search matches. */
internal class LocalCatalog(private val library: LocalLibrary) :
    StreamableCapability,
    SearchableCapability,
    LibraryBrowsableCapability {
    private val store get() = library.store

    override suspend fun resolveStream(track: MediaUri): StreamSource {
        val item = checkNotNull(library.item(track)) { "no library item for $track" }
        return if (item.uri.scheme.contentEquals("file")) {
            StreamSource.Local(item.uri.filePath().toPath(), item.mimeType)
        } else {
            StreamSource.Remote(item.uri.toString(), mimeType = item.mimeType)
        }
    }

    override suspend fun search(query: String, types: Set<MediaEntityType>, limit: Int): SearchResults {
        val all = store.allItems()
        fun matches(value: String?) = value.orEmpty().contains(query, ignoreCase = true)
        return SearchResults(
            tracks = if (MediaEntityType.Track in types) {
                all.filter { matches(it.title) || matches(it.artist) }.take(limit).map { it.toCanonical() }
            } else {
                emptyList()
            },
            albums = if (MediaEntityType.Album in types) albumsOf(all.filter { matches(it.album) }).take(limit) else emptyList(),
            artists = if (MediaEntityType.Artist in types) artistsOf(all.filter { matches(it.artist) }).take(limit) else emptyList(),
        )
    }

    override suspend fun tracks(page: PageRequest): Page<CanonicalTrack> =
        sortedTracks().map { it.toCanonical() }.page(page)

    override suspend fun albums(page: PageRequest): Page<CanonicalAlbum> = albumsOf(store.allItems()).page(page)

    override suspend fun artists(page: PageRequest): Page<CanonicalArtist> = artistsOf(store.allItems()).page(page)

    override suspend fun albumTracks(album: MediaUri): List<CanonicalTrack> {
        val title = album.localId(MediaEntityType.Album) ?: return emptyList()
        return store.allItems().filter { it.album == title }
            .sortedWith(compareBy<MediaStoreItem> { it.trackNumber ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })
            .map { it.toCanonical() }
    }

    override suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum> {
        val name = artist.localId(MediaEntityType.Artist) ?: return emptyList()
        val albums = store.allItems().filter { it.artist == name }.mapNotNull { it.album }.toSet()
        return albumsOf(store.allItems().filter { it.album in albums })
    }

    private suspend fun sortedTracks(): List<MediaStoreItem> = store.allItems().sortedBy { it.title.lowercase() }
}

internal fun MediaUri.localId(type: MediaEntityType): String? = entityId.takeIf { entityType == type && isLocal() }

internal fun MediaUri.isLocal(): Boolean =
    sourceType == LocalSource.SOURCE_TYPE && instanceId == LocalSource.INSTANCE_ID

internal fun <T> List<T>.page(request: PageRequest): Page<T> {
    val end = (request.offset + request.limit).coerceAtMost(size)
    val items = if (request.offset < size) subList(request.offset, end) else emptyList()
    return Page(items, end.takeIf { it < size })
}
