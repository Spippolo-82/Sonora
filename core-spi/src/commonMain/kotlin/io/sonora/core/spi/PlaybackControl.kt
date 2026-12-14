package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import kotlinx.coroutines.flow.StateFlow

/**
 * The queue entry that plays, as the app shows it. [entry] is equal for the same queue entry and
 * nothing else. [track] is null for an entry no [io.sonora.core.model.MediaUri] can name.
 * [fallbackArtist] is what the app shows when the entry names no artist (a video's channel);
 * [fileUri] is set for a file of this device (`file:` or `content:`).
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
)

/** [playing] is false while paused or ended; [speed] is the playback rate. */
data class PlaybackHead(val positionMs: Long, val playing: Boolean, val speed: Float)

/** The player as a feature reads and steers it, installed by the app while it plays. */
interface PlaybackControl : AppFeatureComponent {
    val nowPlaying: StateFlow<NowPlayingItem?>

    /** Updated at the player's own progress pace, not every frame. */
    val head: StateFlow<PlaybackHead>

    fun seekTo(positionMs: Long)
}
