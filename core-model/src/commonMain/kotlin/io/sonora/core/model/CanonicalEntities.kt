package io.sonora.core.model

import kotlinx.serialization.Serializable

/**
 * What every source maps its own items to. Durations are milliseconds, years are four-digit
 * calendar years, artwork is an absolute URL, and an unknown value is null, never 0 or "", save a
 * track's title, which is "" when its source knows none.
 */
@Serializable
sealed interface CanonicalEntity {
    val uri: MediaUri
}

@Serializable
data class ArtistRef(val name: String, val uri: MediaUri? = null)

@Serializable
data class AlbumRef(val title: String, val uri: MediaUri? = null)

/** What a track is beside a song: an episode or a live stream is no listen to count. */
@Serializable
enum class TrackKind { Music, Episode, Live }

/** A track's measured loudness: ReplayGain in dB and peaks (1.0 = full scale), its own and its album's. */
@Serializable
data class TrackGain(
    val trackDb: Double? = null,
    val albumDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
)

/** [localCopy]: played from a copy on the device rather than streamed from its source. */
@Serializable
data class CanonicalTrack(
    override val uri: MediaUri,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val album: AlbumRef? = null,
    val durationMs: Long? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val artworkUrl: String? = null,
    val explicit: Boolean = false,
    val kind: TrackKind = TrackKind.Music,
    val localCopy: Boolean = false,
    val gain: TrackGain? = null,
    /** The user's heart and 1 to 5 stars as the source listed them, for a badge; null where it did not say. */
    val favorite: Boolean? = null,
    val rating: Int? = null,
) : CanonicalEntity {
    init {
        require(uri.entityType == MediaEntityType.Track) { "not a track uri" }
    }
}

@Serializable
data class CanonicalAlbum(
    override val uri: MediaUri,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val year: Int? = null,
    val trackCount: Int? = null,
    val durationMs: Long? = null,
    val genres: List<String> = emptyList(),
    val artworkUrl: String? = null,
    /** The user's heart and 1 to 5 stars as the source listed them, for a badge; null where it did not say. */
    val favorite: Boolean? = null,
    val rating: Int? = null,
) : CanonicalEntity {
    init {
        require(uri.entityType == MediaEntityType.Album) { "not an album uri" }
    }
}

@Serializable
data class CanonicalArtist(
    override val uri: MediaUri,
    val name: String,
    val albumCount: Int? = null,
    val artworkUrl: String? = null,
    /** As [CanonicalAlbum]'s. */
    val favorite: Boolean? = null,
    val rating: Int? = null,
) : CanonicalEntity {
    init {
        require(uri.entityType == MediaEntityType.Artist) { "not an artist uri" }
    }
}

@Serializable
data class PlaylistCapabilities(
    val canRename: Boolean = false,
    val canDelete: Boolean = false,
    val canAddTracks: Boolean = false,
    val isSmart: Boolean = false,
) {
    companion object {
        val ReadOnly = PlaylistCapabilities()
    }
}

@Serializable
data class CanonicalPlaylist(
    override val uri: MediaUri,
    val name: String,
    val description: String? = null,
    val owner: String? = null,
    val trackCount: Int? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val capabilities: PlaylistCapabilities = PlaylistCapabilities.ReadOnly,
) : CanonicalEntity {
    init {
        require(uri.entityType == MediaEntityType.Playlist) { "not a playlist uri" }
    }
}
