package io.ymusic.ui.cast

import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.ui.mediaHttp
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
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode
import projectcommon.net.HostCredentials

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
                        try {
                            session.close()
                        } catch (e: Exception) {
                            log?.log(Logger.Level.WARN, "closing the cast session failed", e)
                        }
                        // The music comes back to this device where the cast device left it.
                        if (last != null && last.state != CastState.Ended) {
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
        launch {
            var first = true
            player.queue.map { it.currentItem }.distinctUntilChanged().collectLatest { item ->
                val from = if (first) startMs else 0L
                val play = if (first) startPlaying else true
                first = false
                fallback = null
                if (item == null) return@collectLatest
                try {
                    val started = if (item is PlayableItem.YtMedia) {
                        session.loadYoutube(item.videoId, from, play, item.durationMs)
                    } else {
                        val streams = Fallback(item, from, play)
                        fallback = streams
                        loadNext(session, streams)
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
            if (st.state == CastState.Ended && seenPlaying == loaded && ended != loaded) {
                ended = loaded
                withContext(Dispatchers.Main) { player.skipNext() }
            }
            delay(POLL_MS)
        }
    }

    /** The streams of [item] to offer the device in order, and how many were offered. */
    private class Fallback(val item: PlayableItem, val startMs: Long, val play: Boolean) {
        var offered = 0
    }

    /** Loads the next stream of [streams] the device accepts; false when there is none to offer. */
    private suspend fun loadNext(session: CastSession, streams: Fallback): Boolean {
        var refused: Exception? = null
        while (true) {
            val media = media(streams.item, session.device, streams.offered++) ?: break
            try {
                session.load(media, streams.startMs, streams.play)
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

    /**
     * Stream [index] of [item] for [device], or null past the last. A server stream is offered as is, then transcoded
     * to MP3 (for a codec the device lacks), then relayed through this device (for an address the device can't reach).
     * An address that carries its server's credentials is only ever relayed, and so is such a cover: the device is
     * not one the app can trust with them.
     */
    private suspend fun media(item: PlayableItem, device: CastDevice, index: Int): CastMedia? {
        val local = item as? PlayableItem.LocalMedia ?: return null
        val remote = local.uri.startsWith("http://") || local.uri.startsWith("https://")
        val mp3 = if (remote) transcoded(local.uri) else null
        val offers = when {
            !remote -> listOf(Offer(local.uri, relayed = true))
            carriesCredentials(local.uri) -> listOfNotNull(Offer(local.uri, relayed = true), mp3?.let { Offer(it, relayed = true, mp3 = true) })
            else -> listOfNotNull(Offer(local.uri, relayed = false), mp3?.let { Offer(it, relayed = false, mp3 = true) }, Offer(local.uri, relayed = true))
        }
        val offer = offers.getOrNull(index) ?: return null
        val mime = when {
            offer.mp3 -> "audio/mpeg"
            remote -> probeMime(offer.url)
            else -> mimeOf(offer.url)
        }
        val url = if (offer.relayed) relayed(offer.url, mime, device, required = !remote) ?: return null else offer.url
        val art = local.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        return CastMedia(
            url = url,
            mimeType = mime,
            title = local.displayTitle,
            artist = local.artist.orEmpty(),
            album = local.album.orEmpty(),
            artUrl = art?.let { if (carriesCredentials(it)) relayed(it, "image/jpeg", device, required = false) else it },
            durationMs = local.durationMs,
        )
    }

    /** [uri] served by this device for [device]; null when a server's address can't be relayed, unless [required]. */
    private suspend fun relayed(uri: String, mime: String, device: CastDevice, required: Boolean): String? = try {
        platform.publish(uri, mime, device)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (required) throw e
        log?.log(Logger.Level.INFO, "relaying a server address to the cast device failed", e)
        null
    }

    private class Offer(val url: String, val relayed: Boolean, val mp3: Boolean = false)

    /** In its user part, in a token the servers sign addresses with, or in the header the app adds for its host. */
    private fun carriesCredentials(url: String): Boolean =
        userPart.containsMatchIn(url) ||
            tokenParam.containsMatchIn(url) ||
            (subsonicUser.containsMatchIn(url) && subsonicSecret.containsMatchIn(url)) ||
            HostCredentials.authorizationFor(url) != null

    /** A Subsonic stream asking the server for MP3, or null when [url] is no untranscoded Subsonic stream. */
    private fun transcoded(url: String): String? {
        if (!url.contains("/rest/stream") || url.contains("format=")) return null
        return url + (if ('?' in url) "&" else "?") + "format=mp3&maxBitRate=320"
    }

    /** A server stream's type as it answers, falling back to its address's extension. */
    private suspend fun probeMime(url: String): String {
        val request = RequestBuilder().url(url).header("Range", "bytes=0-0").get().build()
        val type = try {
            withContext(Dispatchers.IO) { mediaHttp.execute(request).use { it.headers["Content-Type"] } }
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
        const val LOAD_REFUSED = "E96003"
        const val MAX_MISSES = 3
        val userPart = Regex("""^https?://[^/?#]*@""", RegexOption.IGNORE_CASE)
        val tokenParam = Regex("""[?&](token|access_token|api_key|apikey|x-plex-token|x-emby-token)=""", RegexOption.IGNORE_CASE)
        val subsonicUser = Regex("""[?&]u=""")
        val subsonicSecret = Regex("""[?&][tp]=""")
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
