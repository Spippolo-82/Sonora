package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.abs

/** Times are epoch milliseconds. */
sealed interface PlaybackEvent {
    val atEpochMs: Long

    data class TrackStarted(val track: CanonicalTrack, val positionMs: Long, override val atEpochMs: Long) : PlaybackEvent

    data class TrackProgress(val track: MediaUri, val positionMs: Long, val durationMs: Long?, override val atEpochMs: Long) : PlaybackEvent

    /** [playedMs] is the time actually listened, seeks excluded. */
    data class TrackCompleted(val track: CanonicalTrack, val playedMs: Long, override val atEpochMs: Long) : PlaybackEvent

    data class TrackLiked(val track: MediaUri, val liked: Boolean, override val atEpochMs: Long) : PlaybackEvent

    /** [currentIndex] is -1 when the queue is empty. */
    data class QueueChanged(val queue: List<MediaUri>, val currentIndex: Int, override val atEpochMs: Long) : PlaybackEvent
}

/**
 * How much of a move of the play-head by [stepMs], [elapsedMs] after the last one seen, was listened to and not a seek.
 * A phone that sleeps while its audio chip plays reports a long stretch in one step, as long as the time gone by.
 */
fun listenedMs(stepMs: Long, elapsedMs: Long): Long = when {
    stepMs in 1..MAX_LISTENED_STEP_MS -> stepMs
    stepMs > 0 && abs(stepMs - elapsedMs) <= MAX_LISTENED_STEP_MS -> stepMs
    else -> 0L
}

private const val MAX_LISTENED_STEP_MS = 3_000L

interface PlaybackEventStream {
    val events: SharedFlow<PlaybackEvent>
}

/** Never suspends the player: past [BUFFER] undelivered events, a slow collector loses the oldest. */
class MutablePlaybackEventStream : PlaybackEventStream {
    private val flow = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val events: SharedFlow<PlaybackEvent> = flow.asSharedFlow()

    fun emit(event: PlaybackEvent) {
        flow.tryEmit(event)
    }

    private companion object {
        const val BUFFER = 256
    }
}
