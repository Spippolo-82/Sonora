package io.sonora.source.server

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.DownloadFile
import io.sonora.core.spi.DownloadableCapability
import io.sonora.core.spi.FavoriteCapability
import io.sonora.core.spi.RatingCapability
import io.sonora.core.spi.SimilarTracksCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.TagEditableCapability
import io.sonora.core.spi.TagEditorFeature
import io.sonora.core.spi.TagTarget
import io.sonora.core.spi.TrackAddressCapability
import io.sonora.core.spi.TrackDetailsCapability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind

internal class ServerFavorites(private val server: MusicServer, private val map: ServerMappers) : FavoriteCapability {
    override val favoriteTypes: Set<MediaEntityType>
        get() = buildSet {
            if (server.starsSongs) add(MediaEntityType.Track)
            if (server.starsAlbums) add(MediaEntityType.Album)
            if (server.starsArtists) add(MediaEntityType.Artist)
        }

    override suspend fun isFavorite(uri: MediaUri): Boolean? {
        if (uri.entityType !in favoriteTypes) return null
        val id = map.requireId(uri, uri.entityType)
        return when (uri.entityType) {
            MediaEntityType.Track -> server.isStarred(id)
            MediaEntityType.Album -> server.isAlbumStarred(id)
            MediaEntityType.Artist -> server.isArtistStarred(id)
            MediaEntityType.Playlist -> null
        }
    }

    override suspend fun setFavorite(uri: MediaUri, favorite: Boolean) {
        require(uri.entityType in favoriteTypes) { "the server keeps no favorite of this kind" }
        val id = map.requireId(uri, uri.entityType)
        when (uri.entityType) {
            MediaEntityType.Track -> server.setStarred(id, favorite)
            MediaEntityType.Album -> server.setAlbumStarred(id, favorite)
            MediaEntityType.Artist -> server.setArtistStarred(id, favorite)
            MediaEntityType.Playlist -> Unit
        }
    }
}

/** Offered only where [MusicServer.ratesItems]. */
internal class ServerRatings(private val server: MusicServer, private val map: ServerMappers) : RatingCapability {
    override val ratedTypes: Set<MediaEntityType> = setOf(MediaEntityType.Track, MediaEntityType.Album, MediaEntityType.Artist)

    override suspend fun rating(uri: MediaUri): Int? = server.rating(kindOf(uri), map.requireId(uri, uri.entityType))

    override suspend fun setRating(uri: MediaUri, stars: Int) =
        server.setRating(kindOf(uri), map.requireId(uri, uri.entityType), stars)

    private fun kindOf(uri: MediaUri): RatedKind = when (uri.entityType) {
        MediaEntityType.Track -> RatedKind.Song
        MediaEntityType.Album -> RatedKind.Album
        MediaEntityType.Artist -> RatedKind.Artist
        MediaEntityType.Playlist -> throw IllegalArgumentException("a server rates no playlists")
    }
}

/** Playing, downloading and telling apart the server's songs, and its own mixes from one of them. */
internal class ServerTracks(private val server: MusicServer, private val map: ServerMappers) :
    StreamableCapability,
    DownloadableCapability,
    SimilarTracksCapability,
    TrackAddressCapability,
    TrackDetailsCapability {
    override suspend fun resolveStream(track: MediaUri): StreamSource {
        val song = checkNotNull(server.song(map.requireId(track, MediaEntityType.Track))) { "the server has no such song" }
        return StreamSource.Remote(server.streams(listOf(song)).single().uri)
    }

    override suspend fun resolveStreams(tracks: List<CanonicalTrack>): List<StreamSource> =
        server.streams(tracks.map(map::song)).map { StreamSource.Remote(it.uri) }

    override suspend fun downloadFile(track: MediaUri): DownloadFile =
        server.downloadFile(map.requireId(track, MediaEntityType.Track)).let { DownloadFile(it.url, it.extension) }

    override suspend fun similarTracks(track: MediaUri, count: Int): List<CanonicalTrack> =
        server.similarSongs(map.requireId(track, MediaEntityType.Track), count).map { map.track(it) }

    override suspend fun trackDetails(track: MediaUri): CanonicalTrack? =
        server.song(map.requireId(track, MediaEntityType.Track))?.let { map.track(it) }

    override fun trackAt(address: String): MediaUri? =
        server.songIdOf(address)?.takeIf { it.isNotEmpty() }?.let { map.uri(MediaEntityType.Track, it) }

    override fun addressNow(address: String): String? {
        val account = server.account
        val saved = account.addresses.firstOrNull { address.startsWith("$it/") } ?: return null
        return account.baseUrl.trimEnd('/') + address.substring(saved.length)
    }
}

/** Offered only where [MusicServer.editsTags]. */
internal class ServerTags(private val server: MusicServer, private val map: ServerMappers) : TagEditableCapability {
    override fun canEditTags(track: MediaUri): Boolean = map.idOf(track, MediaEntityType.Track) != null

    override suspend fun tagTarget(track: MediaUri, editor: TagEditorFeature): TagTarget? =
        map.idOf(track, MediaEntityType.Track)?.let { server.tagTarget(it, editor) }
}
