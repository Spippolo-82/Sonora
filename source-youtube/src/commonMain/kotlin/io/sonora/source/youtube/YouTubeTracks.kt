package io.sonora.source.youtube

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.CollectionTrack
import io.sonora.core.spi.DownloadFile
import io.sonora.core.spi.DownloadableCapability
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.playlists.SmartField

/** Playing and downloading a video, both the engine's own work, and the account's liked songs as its library. */
internal class YouTubeTracks(private val library: YouTubeAccountLibrary) :
    StreamableCapability,
    DownloadableCapability,
    LibraryTracksCapability {
    override suspend fun resolveStream(track: MediaUri): StreamSource {
        require(YouTubeSource.isYouTube(track) && track.entityType == MediaEntityType.Track) { "not a YouTube track" }
        return StreamSource.Engine(YouTubeSource.SOURCE_TYPE, track.entityId)
    }

    override val picksFormat: Boolean get() = true

    override suspend fun downloadFile(track: MediaUri): DownloadFile =
        throw UnsupportedOperationException("YouTube videos are downloaded by their engine")

    override val wholeLibrary: Boolean get() = false

    override val unknownFields: Set<SmartField> get() = setOf(SmartField.Genre, SmartField.Year)

    override suspend fun libraryTracks(): List<CollectionTrack> = library.likedSongs().map { CollectionTrack(it.toTrack(), favorite = true) }
}
