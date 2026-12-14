package io.sonora.source.server

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.HomeFeedCapability
import io.sonora.core.spi.HomeShelf
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.Page
import io.sonora.core.spi.PageRequest
import io.sonora.core.spi.SearchResults
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer

private val HOME_SORTS = listOf(AlbumSort.Recent, AlbumSort.MostPlayed, AlbumSort.Random)
private const val SHELF_SIZE = 20

/** Streaming, search, browsing and the Home shelves of one server, in the server's own default orders. */
internal class ServerCatalog(private val server: MusicServer, private val map: ServerMappers) :
    StreamableCapability,
    SearchableCapability,
    LibraryBrowsableCapability,
    HomeFeedCapability {
    override suspend fun resolveStream(track: MediaUri): StreamSource {
        val id = checkNotNull(map.idOf(track, MediaEntityType.Track)) { "not a track of this server" }
        val song = checkNotNull(server.song(id)) { "the server has no such song" }
        return StreamSource.Remote(server.streams(listOf(song)).single().uri)
    }

    override suspend fun search(query: String, types: Set<MediaEntityType>, limit: Int): SearchResults {
        val found = server.search(query)
        return SearchResults(
            tracks = if (MediaEntityType.Track in types) found.songs.take(limit).map { map.track(it) } else emptyList(),
            albums = if (MediaEntityType.Album in types) found.albums.take(limit).map { map.album(it) } else emptyList(),
            artists = if (MediaEntityType.Artist in types) found.artists.take(limit).map { map.artist(it) } else emptyList(),
        )
    }

    override suspend fun homeFeed(): List<HomeShelf> = HOME_SORTS.filter { it in server.albumSorts }.map { sort ->
        HomeShelf("albums.${sort.name}", sort.name, server.albums(sort, 0, SHELF_SIZE).map { map.album(it) })
    }.filter { it.items.isNotEmpty() }

    override suspend fun tracks(page: PageRequest): Page<CanonicalTrack> {
        val sort = server.songSorts.firstOrNull() ?: return Page(emptyList(), null)
        return server.songs(sort, LibraryFilter(), page.offset, page.limit).map { map.track(it) }.served(page)
    }

    override suspend fun albums(page: PageRequest): Page<CanonicalAlbum> =
        server.albums(server.albumSorts.first(), page.offset, page.limit).map { map.album(it) }.served(page)

    override suspend fun artists(page: PageRequest): Page<CanonicalArtist> {
        val all = server.artists()
        val end = (page.offset + page.limit).coerceAtMost(all.size)
        val items = if (page.offset < all.size) all.subList(page.offset, end) else emptyList()
        return Page(items.map { map.artist(it) }, end.takeIf { it < all.size })
    }

    override suspend fun albumTracks(album: MediaUri): List<CanonicalTrack> {
        val id = map.idOf(album, MediaEntityType.Album) ?: return emptyList()
        return server.albumSongs(id).map { map.track(it) }
    }

    override suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum> {
        val id = map.idOf(artist, MediaEntityType.Artist) ?: return emptyList()
        return server.artistAlbums(id).map { map.album(it) }
    }
}

/** A page the server served: a full one may have more after it. */
private fun <T> List<T>.served(request: PageRequest): Page<T> =
    Page(this, (request.offset + size).takeIf { size >= request.limit })
