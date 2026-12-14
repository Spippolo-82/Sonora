package io.sonora.source.youtube

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityLinkCapability
import io.sonora.core.spi.HomeFeedCapability
import io.sonora.core.spi.HomeShelf
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.Page
import io.sonora.core.spi.PageRequest
import io.sonora.core.spi.SearchResults
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.musicSearch
import kmpcommon.log.Logger

/** Streaming, search, the Music Home and the account library, over the engine's music client. */
internal class YouTubeCatalog(
    private val engines: DynamicEngineManager,
    private val links: YouTubeLinks,
    private val library: YouTubeAccountLibrary,
    private val logger: Logger?,
) : StreamableCapability,
    SearchableCapability,
    HomeFeedCapability,
    LibraryBrowsableCapability,
    EntityLinkCapability {

    override suspend fun resolveStream(track: MediaUri): StreamSource {
        require(YouTubeSource.isYouTube(track) && track.entityType == MediaEntityType.Track) { "not a YouTube track" }
        return StreamSource.Engine(YouTubeSource.SOURCE_TYPE, track.entityId)
    }

    override fun linkFor(uri: MediaUri): String? = links.linkFor(uri)

    override suspend fun search(query: String, types: Set<MediaEntityType>, limit: Int): SearchResults {
        val items = engines.musicSearch(query = query, logger = logger?.fork("youtube-search")).sections
            .flatMap { it.items }
            .distinctBy { it.kind + ":" + it.id }
            .onEach(links::remember)
        fun of(type: MediaEntityType) = if (type in types) items.filter { it.entityType() == type }.take(limit) else emptyList()
        return SearchResults(
            tracks = of(MediaEntityType.Track).map { it.toTrack() },
            albums = of(MediaEntityType.Album).map { it.toAlbum() },
            artists = of(MediaEntityType.Artist).map { it.toArtist() },
            playlists = of(MediaEntityType.Playlist).map { it.toPlaylist() },
        )
    }

    override suspend fun homeFeed(): List<HomeShelf> =
        engines.extractMusicHome(logger = logger?.fork("youtube-home")).sections.mapIndexedNotNull { index, section ->
            val entities = section.items.onEach(links::remember).mapNotNull { it.toCanonical() }
            if (entities.isEmpty()) null else HomeShelf(index.toString(), section.header?.title.orEmpty(), entities)
        }

    override suspend fun tracks(page: PageRequest): Page<CanonicalTrack> = library.likedSongs().map { it.toTrack() }.page(page)

    override suspend fun albums(page: PageRequest): Page<CanonicalAlbum> =
        library.landingItems().filter { it.entityType() == MediaEntityType.Album }.map { it.toAlbum() }.page(page)

    override suspend fun artists(page: PageRequest): Page<CanonicalArtist> =
        library.landingItems().filter { it.entityType() == MediaEntityType.Artist }.map { it.toArtist() }.page(page)

    override suspend fun albumTracks(album: MediaUri): List<CanonicalTrack> {
        if (album.entityType != MediaEntityType.Album) return emptyList()
        val pages = links.detailPages(album, logger?.fork("youtube-album"))
        val ref = pages.firstNotNullOfOrNull { it.pageHeader?.title }?.let { AlbumRef(it, album) }
        return pages.items().filter { it.kind == YtFeedItem.KIND_VIDEO }.map { it.toTrack(ref) }
    }

    override suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum> {
        if (artist.entityType != MediaEntityType.Artist) return emptyList()
        return links.detailPages(artist, logger?.fork("youtube-artist"), maxPages = 1).items()
            .onEach(links::remember)
            .filter { it.entityType() == MediaEntityType.Album }
            .map { it.toAlbum() }
    }
}

internal fun <T> List<T>.page(request: PageRequest): Page<T> {
    val end = (request.offset + request.limit).coerceAtMost(size)
    val items = if (request.offset < size) subList(request.offset, end) else emptyList()
    return Page(items, end.takeIf { it < size })
}
