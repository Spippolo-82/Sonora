package io.ymusic.ui.cast

import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueState
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/**
 * Plays the player's queue on a cast device. While casting, the local player stays paused and keeps the
 * queue: its current item is loaded on the device, a local play becomes a play on the device, and the
 * device finishing an item skips the queue to the next one.
 */
class CastController(
    private val platform: CastPlatform,
    private val player: Player,
    private val scope: CoroutineScope,
    log: Logger?,
    private val yieldsToOthers: () -> Boolean = { true },
    private val matchesRoomVolume: () -> Boolean = { false },
) {
    private val log = log?.fork("cast")
    private val offers = CastStreams(platform, this.log)

    val devices: Flow<List<CastDevice>> = platform.discover()

    private val _connecting = MutableStateFlow<CastDevice?>(null)
    val connecting: StateFlow<CastDevice?> = _connecting.asStateFlow()

    private val _session = MutableStateFlow<CastSession?>(null)
    val session: StateFlow<CastSession?> = _session.asStateFlow()

    private val _status = MutableStateFlow<CastStatus?>(null)
    val status: StateFlow<CastStatus?> = _status.asStateFlow()

    /** The current item cannot be cast (a YouTube video on a DLNA renderer, or a file the platform cannot serve). */
    private val _unsupported = MutableStateFlow(false)
    val unsupported: StateFlow<Boolean> = _unsupported.asStateFlow()

    private val _failures = MutableSharedFlow<Throwable>(extraBufferCapacity = 4)
    val failures: SharedFlow<Throwable> = _failures

    private val multiRoom = CastRooms(this.log)

    /** The rooms of the device's multi-room system while casting to one; empty otherwise. */
    val rooms: StateFlow<List<CastRoom>> = multiRoom.rooms

    private var job: Job? = null

    fun start(device: CastDevice) {
        val log = log
        val previous = job
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            _connecting.value = device
            var session: CastSession? = null
            var takenOver = false
            try {
                session = platform.connect(device)
                _session.value = session
                _connecting.value = null
                run(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CastTakenOver) {
                takenOver = true
                log?.log(Logger.Level.INFO, "something else plays on the ${device.kind} device; leaving it", e)
                _failures.tryEmit(e)
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "casting to ${device.kind} failed", e)
                _failures.tryEmit(e)
            } finally {
                _connecting.value = null
                _session.value = null
                val last = _status.value
                _status.value = null
                _unsupported.value = false
                if (session != null) {
                    withContext(NonCancellable) {
                        try {
                            if (takenOver) session.leave() else session.close()
                        } catch (e: Exception) {
                            log?.log(Logger.Level.WARN, "closing the cast session failed", e)
                        }
                        // The music comes back to this device where the cast device left it.
                        if (!takenOver && last != null && last.state != CastState.Ended) {
                            withContext(Dispatchers.Main) {
                                player.seekTo(last.positionMs)
                                if (last.state == CastState.Playing || last.state == CastState.Buffering) player.play()
                            }
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun togglePlay() = command { s ->
        if (_status.value?.state == CastState.Playing || _status.value?.state == CastState.Buffering) s.pause() else s.play()
        _status.value = s.status()
    }

    fun seek(positionMs: Long) = command { s ->
        s.seek(positionMs)
        _status.value = s.status()
    }

    fun setVolume(level: Float) = command { s ->
        val clamped = level.coerceIn(0f, 1f)
        s.setVolume(clamped)
        _status.value = _status.value?.copy(volume = clamped)
    }

    fun setRoomJoined(id: String, joined: Boolean) = command { s ->
        val level = _status.value?.volume?.takeIf { joined && matchesRoomVolume() }
        s.setRoomJoined(id, joined)
        if (level != null) s.setRoomVolume(id, level)
        multiRoom.refresh(s)
    }

    fun setRoomVolume(id: String, level: Float) = command { s ->
        val clamped = level.coerceIn(0f, 1f)
        s.setRoomVolume(id, clamped)
        multiRoom.showVolume(id, clamped)
    }

    private fun command(block: suspend (CastSession) -> Unit) {
        val s = _session.value ?: return
        scope.launch {
            try {
                block(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "a cast command failed", e)
                _failures.tryEmit(e)
            }
        }
    }

    private suspend fun run(session: CastSession) = coroutineScope {
        val startMs = player.progress.value.positionMs
        val startPlaying = player.status.value.playWhenReady
        withContext(Dispatchers.Main) { player.pause() }
        /** Bumped per load; an item ends once, and only after it was seen playing. */
        var loaded = 0
        var seenPlaying = -1
        var ended = -1
        var failed = -1
        /** The current item's streams not tried yet, for when the device cannot play the one it got. */
        var fallback: Fallback? = null
        /** Whether the device named [Fallback.url] as what it plays: only then is another address someone else's. */
        var echoed = false
        /** What the device was given to play next, and the load it was given during; [adopted] once it moved on to it. */
        var lined: Lined? = null
        var linedAt = -1
        var linedItem: PlayableItem? = null
        var linesUp = true
        var adopted: PlayableItem? = null
        /** A lined-up address the queue has since replaced: the device moving on to it is not someone else's doing. */
        var stale: String? = null
        launch {
            var first = true
            player.queue.map { it.currentItem }.distinctUntilChanged().collectLatest { item ->
                val from = if (first) startMs else 0L
                val play = if (first) startPlaying else true
                first = false
                val follows = adopted == item
                adopted = null
                if (follows) return@collectLatest
                fallback = null
                echoed = false
                lined = null
                stale = null
                if (item == null) return@collectLatest
                try {
                    val started = if (item is PlayableItem.YtMedia) {
                        session.loadYoutube(item.videoId, from, play, item.durationMs)
                    } else {
                        val streams = Fallback(item, from, play)
                        loadNext(session, streams).also { if (it) fallback = streams }
                    }
                    _unsupported.value = !started
                    if (started) loaded++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.log(Logger.Level.WARN, "loading an item on the cast device failed", e)
                    _failures.tryEmit(e)
                }
            }
        }
        launch {
            player.status.map { it.playWhenReady }.distinctUntilChanged().drop(1).collect { playing ->
                if (playing) {
                    withContext(Dispatchers.Main) { player.pause() }
                    session.play()
                }
            }
        }
        launch { multiRoom.follow(session) }
        var misses = 0
        while (true) {
            val st = try {
                session.status().also { misses = 0 }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++misses >= MAX_MISSES) throw e
                log?.log(Logger.Level.INFO, "a cast status poll failed; retrying", e)
                delay(POLL_MS)
                continue
            }
            _status.value = st
            val next = lined
            val active = st.state == CastState.Playing || st.state == CastState.Buffering
            if (next != null && active && st.mediaUrl == next.streams.url) {
                lined = null
                fallback = next.streams
                echoed = true
                loaded++
                adopted = next.streams.item
                val before = player.queue.value.currentItem
                withContext(Dispatchers.Main) { player.skipNext() }
                if (player.queue.value.currentItem == before) {
                    adopted = null
                    session.pause()
                }
            }
            val loadedUrl = fallback?.url
            if (st.mediaUrl != null && loadedUrl != null) {
                if (st.mediaUrl == loadedUrl) {
                    echoed = true
                } else if (active && st.mediaUrl == stale) {
                    stale = null
                    withContext(Dispatchers.Main) { player.skipNext() }
                } else if (echoed && active && st.mediaUrl != lined?.streams?.url && yieldsToOthers()) {
                    throw CastTakenOver(session.device.name)
                }
            }
            if (st.state == CastState.Failed && seenPlaying != loaded && failed != loaded) {
                failed = loaded
                val streams = fallback
                try {
                    if (streams != null && loadNext(session, streams)) {
                        loaded++
                    } else {
                        throw TechnicalException("E96011", "the cast device could not play any stream of the item")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.log(Logger.Level.WARN, "no stream of the item played on the cast device", e)
                    _failures.tryEmit(e)
                }
            }
            if (st.state == CastState.Playing) seenPlaying = loaded
            val playing = fallback
            if (linesUp && playing != null && st.state == CastState.Playing) {
                val upcoming = upcoming(player.queue.value)
                if (linedAt != loaded || linedItem != upcoming) {
                    linedAt = loaded
                    linedItem = upcoming
                    try {
                        val streams = upcoming?.let { Fallback(it, 0L, true).apply { offered = playing.offered - 1 } }
                        val media = streams?.let { offers.media(it.item, session.device, it.offered++) }
                        streams?.url = media?.url
                        if (media != null || lined != null) {
                            stale = lined?.streams?.url
                            linesUp = session.preload(media)
                            lined = streams?.takeIf { linesUp && media != null }?.let(::Lined)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.log(Logger.Level.INFO, "lining the next item up on the cast device failed; it will load at its turn", e)
                        lined = null
                    }
                }
            }
            if (st.state == CastState.Ended && seenPlaying == loaded && ended != loaded) {
                ended = loaded
                withContext(Dispatchers.Main) { player.skipNext() }
            }
            delay(POLL_MS)
        }
    }

    /** The item that follows the current one in queue order; null at the end, while shuffling, or when it is the same again. */
    private fun upcoming(queue: QueueState): PlayableItem? {
        if (queue.shuffle) return null
        val next = queue.currentIndex + 1
        val item = when {
            next <= queue.items.lastIndex -> queue.items[next]
            queue.loopMode == LoopMode.All -> queue.items.firstOrNull()
            else -> null
        }
        return (item as? PlayableItem.LocalMedia)?.takeIf { it != queue.currentItem }
    }

    /** The streams of [item] to offer the device in order, how many were offered, and the address of the one it took. */
    private class Fallback(val item: PlayableItem, val startMs: Long, val play: Boolean) {
        var offered = 0
        var url: String? = null
    }

    private class Lined(val streams: Fallback)

    /** Loads the next stream of [streams] the device accepts; false when there is none to offer. */
    private suspend fun loadNext(session: CastSession, streams: Fallback): Boolean {
        var refused: Exception? = null
        while (true) {
            val media = offers.media(streams.item, session.device, streams.offered++) ?: break
            try {
                streams.url = null
                session.load(media, streams.startMs, streams.play)
                streams.url = media.url
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.errorCode() != LOAD_REFUSED) throw e
                log?.log(Logger.Level.INFO, "the cast device refused a stream; trying the next", e)
                refused = e
            }
        }
        refused?.let { throw it }
        return false
    }

    private companion object {
        const val POLL_MS = 1_000L
        const val LOAD_REFUSED = "E96003"
        const val MAX_MISSES = 3
    }
}

/** Something other than this app changed what [device] plays. */
class CastTakenOver(val device: String) : Exception("$device plays something this app did not send")
