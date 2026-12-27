package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.playlists.SmartField

/**
 * A track with what its source keeps of it for the user: when it was [addedAt] (epoch ms), whether it is a favorite
 * and its 1-5 stars. A source that keeps one of these not at all leaves it null.
 */
data class CollectionTrack(
    val track: CanonicalTrack,
    val addedAt: Long? = null,
    val favorite: Boolean? = null,
    val rating: Int? = null,
)

/** Every track the user has in a source, for the functions that read a whole library: smart playlists, Auto DJ, radio. */
interface LibraryTracksCapability : SourceCapability {
    /** False where the source lists the user's favorites only: the songs heard in the app then count as its library too. */
    val wholeLibrary: Boolean get() = true

    /** The rule fields this source tells nothing of. */
    val unknownFields: Set<SmartField> get() = emptySet()

    suspend fun libraryTracks(): List<CollectionTrack>
}

/** A source that mixes songs like a given one itself. */
interface SimilarTracksCapability : SourceCapability {
    /** Up to [count] tracks like [track], without it. */
    suspend fun similarTracks(track: MediaUri, count: Int): List<CanonicalTrack>
}

/** A ready-made mix of a source's library; [key] is stored: fixed, never renamed. */
enum class TrackMix(val key: String) {
    Random("random"),
    Favorites("starred"),
    MostPlayed("most_played"),
}

interface TrackMixCapability : SourceCapability {
    val mixes: List<TrackMix>

    suspend fun mixTracks(mix: TrackMix, count: Int): List<CanonicalTrack>
}

/** A source whose tracks play from addresses it can tell apart, as in a queue that holds only the address. */
interface TrackAddressCapability : SourceCapability {
    /** The track that plays from [address], or null when the address is not this source's. */
    fun trackAt(address: String): MediaUri?

    /** [address], of a track or a picture, as the source is reached now; null when it is not this source's. */
    fun addressNow(address: String): String?
}
