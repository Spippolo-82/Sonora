package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

/**
 * The queue entry that plays, as the app shows it. [entry] is equal for the same queue entry and
 * nothing else. [track] is null for an entry no [io.sonora.core.model.MediaUri] can name.
 * [fallbackArtist] is what the app shows when the entry names no artist (a video's channel);
 * [fileUri] is set for a file of this device (`file:` or `content:`), [streamUrl] for a stream
 * played from its web address. [videoId] is the YouTube video the entry is, a download of it included.
 * [subtitle] and [artworkUrl] are what a list of the entry shows under its title and beside it.
 */
data class NowPlayingItem(
    val entry: Any,
    val track: CanonicalTrack?,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val fallbackArtist: String?,
    val fileUri: String?,
    val video: Boolean,
    val streamUrl: String? = null,
    val videoId: String? = null,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
)

/** [playing] is false while paused or ended; [speed] is the playback rate; [durationMs] is 0 until known. */
data class PlaybackHead(val positionMs: Long, val playing: Boolean, val speed: Float, val durationMs: Long = 0L)

/** A stream at a web address, such as a podcast episode. */
data class StreamItem(
    val url: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
)

/** A stretch of an entry the player jumps over. */
data class SkipRange(val startMs: Long, val lengthMs: Long)

/** The player as a feature reads and steers it, installed by the app while it plays. */
interface PlaybackControl : AppFeatureComponent {
    val nowPlaying: StateFlow<NowPlayingItem?>

    /** Updated at the player's own progress pace, not every frame. */
    val head: StateFlow<PlaybackHead>

    fun seekTo(positionMs: Long)

    /** Replaces the queue with [items] and plays from [startIndex]. */
    fun playStreams(items: List<StreamItem>, startIndex: Int)

    /** The ranges skipped while [entry] (a [NowPlayingItem.entry]) plays, replacing earlier ones. */
    fun setSkipRanges(entry: Any, ranges: List<SkipRange>)

    fun clearSkipRanges()

    fun pause()

    fun togglePlay()

    fun skipNext()

    fun skipPrevious()

    /**
     * The queue from the playing entry on, as far as it plays on another device, in the hand-off wire form another
     * Sonora reads with [playHandoff]; null when the playing entry can't play elsewhere. Main thread only.
     */
    fun handoffQueue(): JsonObject?

    /** Plays another device's [handoffQueue] here; false, changing nothing, when nothing in it plays here. Main thread only. */
    fun playHandoff(queue: JsonObject): Boolean
}
