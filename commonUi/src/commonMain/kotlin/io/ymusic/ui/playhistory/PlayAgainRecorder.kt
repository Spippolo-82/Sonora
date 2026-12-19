package io.ymusic.ui.playhistory

import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueOrigin
import io.ymusic.player.QueueState
import io.ymusic.player.isPlaying
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Keeps [store] in step with the player: every queue (one [QueueState.queueId]) listened to for [MIN_LISTEN] is a
 * "Play again" session, written then, when its items or current item change, when playback pauses, every
 * [PROGRESS_EVERY] while playing, and one last time when another queue replaces it; a resumed queue is one already.
 * Items [isTemporary] picks are left out of the saved queue, and a queue of only those is not saved at all.
 * [labelOf] names what a queue was started from; [serverRefOf] gives a server song's `<server id>/<song id>`.
 * Exactly one recorder per player — [start] it from the composition root, not per screen.
 */
class PlayAgainRecorder(
    private val player: Player,
    private val store: PlayAgainStore,
    private val log: Logger?,
    private val labelOf: (queueId: String) -> String? = { null },
    private val serverRefOf: (PlayableItem) -> String? = { null },
    private val isTemporary: (PlayableItem) -> Boolean = { false },
) {
    private class Snapshot(val queue: QueueState, val session: PlayAgainSession, val playing: Boolean)

    private class QueueParts(val queue: QueueState, val stripStart: Int, val stripThumbs: List<String?>, val sources: Set<PlayAgainSource>)

    private val heard = HashSet<String>()
    private var listeningTo: String? = null
    private var listenedMs = 0L
    private var lastTick: TimeSource.Monotonic.ValueTimeMark? = null

    private var savedQueueId: String? = null
    private var savedItems: List<PlayableItem>? = null
    private var lastWritten: PlayAgainSession? = null
    private var lastWriteAt = TimeSource.Monotonic.markNow()

    fun start(scope: CoroutineScope) {
        scope.launch {
            var current: Snapshot? = null
            try {
                // The parts read off the whole queue are worked out per queue, not per progress tick.
                val queues = player.queue.map { playerQueue ->
                    val queue = playerQueue.persistable() ?: return@map null
                    if (queue.currentItem == null || queue.queueId == null) return@map null
                    val stripStart = PlayAgainSession.stripStart(queue.currentIndex, queue.items.size)
                    QueueParts(
                        queue,
                        stripStart,
                        queue.items
                            .subList(stripStart, (stripStart + PlayAgainSession.STRIP_SIZE).coerceAtMost(queue.items.size))
                            .map { it.displayThumbnailUrl },
                        queue.items.mapTo(LinkedHashSet(), ::sourceOf),
                    )
                }
                combine(queues, player.progress, player.status) { parts, progress, status ->
                    val queue = parts?.queue ?: return@combine null
                    val item = queue.currentItem ?: return@combine null
                    val live = progress.isLive || (item as? PlayableItem.YtMedia)?.live == true
                    val queueId = queue.queueId ?: return@combine null
                    Snapshot(
                        queue,
                        PlayAgainSession(
                            queueId = queueId,
                            title = item.displayTitle,
                            subtitle = item.displaySubtitle,
                            thumbnailUrl = item.displayThumbnailUrl,
                            queueIndex = queue.currentIndex,
                            queueSize = queue.items.size,
                            positionMs = if (live) 0L else progress.positionMs.coerceAtLeast(0L),
                            durationMs = if (live) 0L else progress.durationMs.takeIf { it > 0 } ?: item.durationMs ?: 0L,
                            stripStart = parts.stripStart,
                            stripThumbs = parts.stripThumbs,
                            sourceToken = queue.more?.resumeToken,
                            label = labelOf(queueId),
                            sources = parts.sources,
                        ),
                        isPlaying(status, queue),
                    )
                }.collect { next ->
                    val prev = current
                    current = next
                    when {
                        next != null && listen(next) -> write(next)
                        next?.session?.queueId != prev?.session?.queueId -> {
                            if (prev != null) write(prev)
                            if (next != null) write(next.atItemStart())
                        }
                        next == null || prev == null -> Unit
                        next.queue.currentItem != prev.queue.currentItem -> write(next.atItemStart())
                        next.queue.items != prev.queue.items || next.queue.currentIndex != prev.queue.currentIndex ->
                            write(next)
                        prev.playing && !next.playing -> write(next)
                        next.playing && lastWriteAt.elapsedNow() >= PROGRESS_EVERY -> write(next)
                    }
                }
            } finally {
                current?.let { withContext(NonCancellable) { write(it) } }
            }
        }
    }

    /** Counts [snapshot]'s listening time; true the moment its queue reaches [MIN_LISTEN]. */
    private fun listen(snapshot: Snapshot): Boolean {
        val queueId = snapshot.session.queueId
        if (queueId != listeningTo) {
            listeningTo = queueId
            listenedMs = 0L
            lastTick = null
            if (snapshot.queue.origin == QueueOrigin.Resume) heard += queueId
        }
        if (snapshot.playing) {
            lastTick?.let { listenedMs += it.elapsedNow().inWholeMilliseconds }
            lastTick = TimeSource.Monotonic.markNow()
        } else {
            lastTick = null
        }
        return queueId !in heard && listenedMs >= MIN_LISTEN.inWholeMilliseconds && heard.add(queueId)
    }

    private fun sourceOf(item: PlayableItem): PlayAgainSource = when {
        item is PlayableItem.YtMedia -> PlayAgainSource.YouTube
        serverRefOf(item) != null -> PlayAgainSource.Server
        item is PlayableItem.LocalMedia && (item.uri.startsWith("http://") || item.uri.startsWith("https://")) -> PlayAgainSource.Podcast
        else -> PlayAgainSource.Device
    }

    private fun QueueState.persistable(): QueueState? {
        if (currentIndex < 0 || items.none(isTemporary)) return this
        val kept = items.filterNot(isTemporary)
        if (kept.isEmpty()) return null
        val keptBefore = items.subList(0, currentIndex).count { !isTemporary(it) }
        return copy(items = kept, currentIndex = keptBefore.coerceAtMost(kept.lastIndex))
    }

    /** A track change: the progress flow may still carry the previous item's play-head. */
    private fun Snapshot.atItemStart() =
        Snapshot(queue, session.copy(positionMs = 0L, durationMs = queue.currentItem?.durationMs ?: 0L), playing)

    private suspend fun write(snapshot: Snapshot) {
        val session = snapshot.session
        if (session.queueId !in heard) return
        val last = lastWritten
        if (last != null && last.copy(positionMs = session.positionMs) == session &&
            abs(last.positionMs - session.positionMs) < MIN_POSITION_DELTA_MS &&
            session.queueId == savedQueueId && snapshot.queue.items === savedItems
        ) {
            return
        }
        try {
            val itemsSaved = session.queueId == savedQueueId && snapshot.queue.items == savedItems
            if (!itemsSaved || !store.saveProgress(session)) {
                store.save(session, snapshot.queue.items, snapshot.queue.items.map(serverRefOf))
            }
            savedQueueId = session.queueId
            savedItems = snapshot.queue.items
            lastWritten = session
            lastWriteAt = TimeSource.Monotonic.markNow()
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            // A missed save only loses this play-head; the next trigger writes the session again.
            log?.log(Logger.Level.WARN, "play-again save failed", e)
        }
    }

    companion object {
        val PROGRESS_EVERY = 30.seconds
        val MIN_LISTEN = 30.seconds
        private const val MIN_POSITION_DELTA_MS = 3_000L
    }
}
