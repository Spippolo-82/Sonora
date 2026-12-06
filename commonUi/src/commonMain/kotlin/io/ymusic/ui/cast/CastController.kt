package io.ymusic.ui.cast

import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.ui.server.serverHttp
import kmpcommon.log.Logger
import kmphttp.RequestBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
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
import okio.use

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
) {
    private val log = log?.fork("cast")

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

    private var job: Job? = null

    fun start(device: CastDevice) {
        val log = log
        val previous = job
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            _connecting.value = device
            var session: CastSession? = null
            try {
                session = platform.connect(device)
                _session.value = session
                _connecting.value = null
                run(session)
            } catch (e: CancellationException) {
                throw e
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
                        if (last != null && last.state != CastState.Ended) player.seekTo(last.positionMs)
                        try {
                            session.close()
                        } catch (e: Exception) {
                            log?.log(Logger.Level.WARN, "closing the cast session failed", e)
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

    fun setVolume(level: Float) = command { it.setVolume(level.coerceIn(0f, 1f)) }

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
        player.pause()
        /** Bumped per load; an item ends once, and only after it was seen playing. */
        var loaded = 0
        var seenPlaying = -1
        var ended = -1
        launch {
            var first = true
            player.queue.map { it.currentItem }.distinctUntilChanged().collectLatest { item ->
                val from = if (first) startMs else 0L
                val play = if (first) startPlaying else true
                first = false
                if (item == null) return@collectLatest
                try {
                    val started = if (item is PlayableItem.YtMedia) {
                        session.loadYoutube(item.videoId, from, play, item.durationMs)
                    } else {
                        media(item, session.device)?.let { session.load(it, from, play) } != null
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
                    player.pause()
                    session.play()
                }
            }
        }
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
            if (st.state == CastState.Playing) seenPlaying = loaded
            if (st.state == CastState.Ended && seenPlaying == loaded && ended != loaded) {
                ended = loaded
                player.skipNext()
            }
            delay(POLL_MS)
        }
    }

    private suspend fun media(item: PlayableItem, device: CastDevice): CastMedia? {
        val local = item as? PlayableItem.LocalMedia ?: return null
        val remote = local.uri.startsWith("http://") || local.uri.startsWith("https://")
        val mime = if (remote) probeMime(local.uri) else mimeOf(local.uri)
        val url = if (remote) local.uri else platform.publish(local.uri, mime, device) ?: return null
        return CastMedia(
            url = url,
            mimeType = mime,
            title = local.displayTitle,
            artist = local.artist.orEmpty(),
            album = local.album.orEmpty(),
            artUrl = local.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
            durationMs = local.durationMs,
        )
    }

    /** A server stream's type as it answers, falling back to its address's extension. */
    private suspend fun probeMime(url: String): String {
        val request = RequestBuilder().url(url).header("Range", "bytes=0-0").get().build()
        val type = try {
            withContext(Dispatchers.IO) { serverHttp.execute(request).use { it.headers["Content-Type"] } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.INFO, "probing a stream's type failed; guessing from its address", e)
            null
        }
        return type?.substringBefore(';')?.trim()?.takeIf { it.startsWith("audio/") || it.startsWith("video/") } ?: mimeOf(url)
    }

    private companion object {
        const val POLL_MS = 1_000L
        const val MAX_MISSES = 3
    }
}

internal fun mimeOf(uri: String): String = when (uri.substringBefore('?').substringAfterLast('.').lowercase()) {
    "flac" -> "audio/flac"
    "m4a", "aac", "alac" -> "audio/mp4"
    "ogg", "oga", "opus" -> "audio/ogg"
    "wav" -> "audio/wav"
    "webm" -> "audio/webm"
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    else -> "audio/mpeg"
}
