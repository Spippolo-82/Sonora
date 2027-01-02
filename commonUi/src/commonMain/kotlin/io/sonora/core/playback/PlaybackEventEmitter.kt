package io.sonora.core.playback

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.MutablePlaybackEventStream
import io.sonora.core.spi.PlaybackEvent
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.listenedMs
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.Player
import io.ymusic.player.Progress
import io.ymusic.player.QueueState
import io.ymusic.player.isEnded
import io.ymusic.player.isPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Turns the player's queue, status and play-head into canonical [PlaybackEvent]s on [stream],
 * beside the app's own listeners; it never drives the player. One collector sees every input in
 * order, so the per-track bookkeeping needs no lock.
 */
internal class PlaybackEventEmitter(
    private val player: Player,
    private val stream: MutablePlaybackEventStream,
    sources: SourceRegistry,
    private val uriOf: (PlayableItem) -> MediaUri?,
    scope: CoroutineScope,
    private val isEpisode: (PlayableItem) -> Boolean,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private sealed interface Input {
        class Queue(val state: QueueState) : Input

        class Status(val status: PlaybackStatus) : Input

        class Head(val progress: Progress) : Input
    }

    /** One play of a queue entry; [started] once the player actually plays it. */
    private class Play(val key: Any, track: () -> CanonicalTrack) {
        /** Read as it starts: a restored queue is here before the downloaded episodes are known. */
        val track by lazy(track)
        var started = false
        var finished = false
        var headMs = 0L
        var headAt = 0L
        var playedMs = 0L
        var reportedSecond = -1L
    }

    private var queue: Pair<List<MediaUri>, Int>? = null
    private var play: Play? = null

    init {
        scope.launch {
            merge(
                // A source registered since may be the one the queue plays from.
                combine(player.queue, sources.activeSources) { queue, _ -> Input.Queue(queue) },
                player.status.map { Input.Status(it) },
                player.progress.map { Input.Head(it) },
            ).collect { input ->
                when (input) {
                    is Input.Queue -> onQueue(input.state)
                    is Input.Status -> onStatus(input.status)
                    is Input.Head -> onHead(input.progress)
                }
            }
        }
    }

    fun liked(track: MediaUri, liked: Boolean) = stream.emit(PlaybackEvent.TrackLiked(track, liked, now()))

    private fun onQueue(state: QueueState) {
        val mapped = state.items.mapIndexedNotNull { index, item -> uriOf(item)?.let { index to it } }
        val current = mapped.indexOfFirst { it.first == state.currentIndex }
        val next = mapped.map { it.second } to current
        if (next != queue) {
            queue = next
            stream.emit(PlaybackEvent.QueueChanged(next.first, current, now()))
        }
        val item = state.currentItem
        val key = Triple(state.queueId, state.currentIndex, item)
        if (play?.key == key) return
        finish()
        play = item?.let { playOf(key, it) }
    }

    private fun playOf(key: Any, item: PlayableItem): Play? =
        uriOf(item)?.let { uri -> Play(key) { item.canonicalTrack(uri, isEpisode(item)) } }

    private fun onStatus(status: PlaybackStatus) {
        val current = play ?: return
        when {
            status.state.isEnded() -> finish()
            status.state.isPlaying() && (!current.started || current.finished) -> start(current)
        }
    }

    private fun start(current: Play) {
        current.started = true
        current.finished = false
        current.playedMs = 0L
        current.headMs = player.progress.value.positionMs
        current.headAt = now()
        current.reportedSecond = -1L
        stream.emit(PlaybackEvent.TrackStarted(current.track, current.headMs, now()))
    }

    private fun onHead(progress: Progress) {
        val current = play?.takeIf { it.started && !it.finished } ?: return
        val at = now()
        current.playedMs += listenedMs(progress.positionMs - current.headMs, at - current.headAt)
        current.headMs = progress.positionMs
        current.headAt = at
        val second = progress.positionMs / 1000
        if (second == current.reportedSecond) return
        current.reportedSecond = second
        val duration = progress.durationMs.takeIf { it > 0 }
        stream.emit(PlaybackEvent.TrackProgress(current.track.uri, progress.positionMs, duration, now()))
    }

    private fun finish() {
        val current = play?.takeIf { it.started && !it.finished } ?: return
        current.finished = true
        stream.emit(PlaybackEvent.TrackCompleted(current.track, current.playedMs, now()))
    }
}
