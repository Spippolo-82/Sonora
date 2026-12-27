package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri

/** A source that keeps the user's favorites. */
interface FavoriteCapability : SourceCapability {
    /** What the user can mark a favorite here. */
    val favoriteTypes: Set<MediaEntityType>

    /**
     * Whether [isFavorite] may answer null, as while the account is signed out: the heart then stays on this device,
     * and stands there until the source has answered.
     */
    val mayKeepNone: Boolean get() = false

    /** Null when the source keeps no favorites right now. */
    suspend fun isFavorite(uri: MediaUri): Boolean?

    suspend fun setFavorite(uri: MediaUri, favorite: Boolean)
}

/** A source that keeps the user's 1 to 5 stars. */
interface RatingCapability : SourceCapability {
    val ratedTypes: Set<MediaEntityType>

    /** Null when unrated. */
    suspend fun rating(uri: MediaUri): Int?

    /** Gives [uri] [stars] from 1 to 5; 0 takes its rating away. */
    suspend fun setRating(uri: MediaUri, stars: Int)
}

/** Where a track's file is downloaded; [extension] when the URL does not say it. */
class DownloadFile(val url: String, val extension: String? = null)

/** A source whose tracks can be kept on the device. */
interface DownloadableCapability : SourceCapability {
    /** Whether the source's own engine downloads its tracks, in a format the user picks; [downloadFile] is then never asked. */
    val picksFormat: Boolean get() = false

    suspend fun downloadFile(track: MediaUri): DownloadFile
}

/** A source that looks one of its tracks up, as for the album and the artist of the one playing. */
interface TrackDetailsCapability : SourceCapability {
    /** [track] with the uris of its album and artists, null once the source no longer has it. */
    suspend fun trackDetails(track: MediaUri): CanonicalTrack?
}

/** A source whose files can be retagged. */
interface TagEditableCapability : SourceCapability {
    fun canEditTags(track: MediaUri): Boolean

    /** The editor's view of [track]'s file, null once the source no longer has it. */
    suspend fun tagTarget(track: MediaUri, editor: TagEditorFeature): TagTarget?
}
