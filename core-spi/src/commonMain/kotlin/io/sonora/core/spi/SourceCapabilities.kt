package io.sonora.core.spi

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import okio.Path

/** A feature a [MusicSourceExtension] may offer; open so a source can declare its own. */
interface SourceCapability

sealed interface StreamSource {
    data class Remote(val url: String, val headers: Map<String, String> = emptyMap(), val mimeType: String? = null) : StreamSource

    data class Local(val path: Path, val mimeType: String? = null) : StreamSource

    /** Played by the source's own engine, which takes [mediaId] rather than a URL (YouTube's videoId). */
    data class Engine(val sourceType: String, val mediaId: String) : StreamSource
}

interface StreamableCapability : SourceCapability {
    suspend fun resolveStream(track: MediaUri): StreamSource

    /** The streams of [tracks], in order; a source that can resolve them in one go does. */
    suspend fun resolveStreams(tracks: List<CanonicalTrack>): List<StreamSource> = tracks.map { resolveStream(it.uri) }
}

data class SearchResults(
    val tracks: List<CanonicalTrack> = emptyList(),
    val albums: List<CanonicalAlbum> = emptyList(),
    val artists: List<CanonicalArtist> = emptyList(),
    val playlists: List<CanonicalPlaylist> = emptyList(),
)

interface SearchableCapability : SourceCapability {
    suspend fun search(query: String, types: Set<MediaEntityType>, limit: Int): SearchResults
}

/** [title] comes from the source itself (a server or feed shelf name). */
data class HomeShelf(val id: String, val title: String, val items: List<CanonicalEntity>)

interface HomeFeedCapability : SourceCapability {
    suspend fun homeFeed(): List<HomeShelf>
}

/** The app link that opens an entity's page, for sources whose pages the app's own screens show. */
interface EntityLinkCapability : SourceCapability {
    /** Null for a track, or an entity this source has no page for. */
    fun linkFor(uri: MediaUri): String?
}

data class PageRequest(val offset: Int, val limit: Int) {
    init {
        require(offset >= 0 && limit > 0) { "invalid page" }
    }
}

/** [nextOffset] is null on the last page. */
data class Page<T>(val items: List<T>, val nextOffset: Int?)

interface LibraryBrowsableCapability : SourceCapability {
    suspend fun tracks(page: PageRequest): Page<CanonicalTrack>

    suspend fun albums(page: PageRequest): Page<CanonicalAlbum>

    suspend fun artists(page: PageRequest): Page<CanonicalArtist>

    suspend fun albumTracks(album: MediaUri): List<CanonicalTrack>

    suspend fun artistAlbums(artist: MediaUri): List<CanonicalAlbum>
}

interface PlaylistReadCapability : SourceCapability {
    suspend fun playlists(): List<CanonicalPlaylist>

    suspend fun playlistTracks(playlist: MediaUri): List<CanonicalTrack>
}

/** Each call is allowed only where the playlist's [io.sonora.core.model.PlaylistCapabilities] say so. */
interface PlaylistWriteCapability : SourceCapability {
    suspend fun createPlaylist(name: String, tracks: List<MediaUri>): CanonicalPlaylist

    suspend fun renamePlaylist(playlist: MediaUri, name: String)

    suspend fun deletePlaylist(playlist: MediaUri)

    suspend fun addTracks(playlist: MediaUri, tracks: List<MediaUri>)
}

interface LyricsProviderCapability : SourceCapability {
    suspend fun lyrics(track: CanonicalTrack): Lyrics?
}
