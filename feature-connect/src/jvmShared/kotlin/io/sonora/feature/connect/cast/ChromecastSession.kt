package io.sonora.feature.connect.cast

import io.sonora.core.spi.cast.CastDevice
import io.sonora.core.spi.cast.CastMedia
import io.sonora.core.spi.cast.CastSession
import io.sonora.core.spi.cast.CastState
import io.sonora.core.spi.cast.CastStatus
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import projectcommon.error.TechnicalException
import java.io.EOFException
import java.io.IOException

/** CASTV2 over TLS to a cast device, playing through Google's Default Media Receiver. */
internal class ChromecastSession private constructor(
    override val device: CastDevice,
    private val channel: CastChannel,
    private val log: Logger?,
) : CastSession {
    @Volatile private var transportId: String? = null

    @Volatile private var appSessionId: String? = null

    @Volatile private var mediaSessionId: Int? = null

    @Volatile private var volume: Float? = null

    @Volatile private var closedReason: String? = null

    /** The receiver app running for this session: the Default Media Receiver or YouTube. */
    @Volatile private var appId: String? = null

    /** Set while one receiver app replaces another, when the device briefly reports none. */
    @Volatile private var switching = false

    private val appLock = Mutex()

    @Volatile private var screenIdWaiter: CompletableDeferred<String>? = null

    /** The app being launched and the deferred its first RECEIVER_STATUS listing it completes. */
    @Volatile private var launchWaiter: Pair<String, CompletableDeferred<JsonObject>>? = null

    private var loadedDurationMs = 0L
    private var seenPlaying = false

    private suspend fun start() {
        channel.scope.launch { readLoop() }
        channel.send(CONNECTION, RECEIVER, connectPayload())
        channel.send(
            RECEIVER_NS,
            RECEIVER,
            buildJsonObject {
                put("type", "GET_STATUS")
                put("requestId", channel.nextRequestId())
            },
        )
        channel.scope.launch {
            try {
                while (true) {
                    delay(5_000)
                    channel.send(HEARTBEAT, RECEIVER, buildJsonObject { put("type", "PING") })
                }
            } catch (e: IOException) {
                log?.log(Logger.Level.INFO, "the cast heartbeat stopped", e)
            }
        }
    }

    /** Runs receiver app [id], replacing whatever app this session ran. */
    private suspend fun ensureApp(id: String) = appLock.withLock {
        if (appId == id && transportId != null) return@withLock
        switching = true
        val waiter = CompletableDeferred<JsonObject>()
        launchWaiter = id to waiter
        try {
            // Newer devices answer a LAUNCH with LAUNCH_STATUS first (and may ask the user on the TV): the app counts as
            // started once a RECEIVER_STATUS lists it, whichever request that status answers.
            channel.send(
                RECEIVER_NS,
                RECEIVER,
                buildJsonObject {
                    put("type", "LAUNCH")
                    put("appId", id)
                    put("requestId", channel.nextRequestId())
                },
            )
            val app = try {
                withTimeout(LAUNCH_TIMEOUT_MS) { waiter.await() }
            } catch (e: TimeoutCancellationException) {
                throw TechnicalException("E96012", "receiver $id did not start in time", cause = e)
            }
            val transport = app.string("transportId") ?: throw TechnicalException("E96013", "receiver $id has no transport: $app")
            transportId = transport
            appSessionId = app.string("sessionId")
            appId = id
            mediaSessionId = null
            channel.send(CONNECTION, transport, connectPayload())
        } finally {
            launchWaiter = null
            switching = false
        }
    }

    override suspend fun load(media: CastMedia, startMs: Long, play: Boolean) {
        ensureApp(MEDIA_APP_ID)
        val reply = request(MEDIA, transport()) { loadRequest(media, startMs, play) }
        if (reply.string("type") != "MEDIA_STATUS") {
            throw TechnicalException("E96003", "the cast device could not load the media: $reply")
        }
        loadedDurationMs = media.durationMs ?: 0L
        seenPlaying = false
        mediaSessionId = (reply["status"] as? JsonArray)?.firstOrNull()?.let { (it as JsonObject).int("mediaSessionId") }
    }

    override suspend fun loadYoutube(videoId: String, startMs: Long, play: Boolean, durationMs: Long?): Boolean {
        ensureApp(YOUTUBE_APP_ID)
        val waiter = CompletableDeferred<String>()
        screenIdWaiter = waiter
        channel.send(MDX, transport(), buildJsonObject { put("type", "getMdxSessionStatus") })
        val screenId = try {
            withTimeout(REPLY_TIMEOUT_MS) { waiter.await() }
        } catch (e: TimeoutCancellationException) {
            throw TechnicalException("E96007", "the Chromecast's YouTube app gave no screen id", cause = e)
        } finally {
            screenIdWaiter = null
        }
        withContext(Dispatchers.IO) { YoutubeLounge.play(screenId, videoId, startMs) }
        loadedDurationMs = durationMs ?: 0L
        seenPlaying = false
        if (!play) pauseOnceLoaded()
        return true
    }

    /** The YouTube app always starts playing; a hand-over of a paused queue pauses it once it reports a session. */
    private suspend fun pauseOnceLoaded() {
        repeat(PAUSE_TRIES) {
            delay(500)
            status()
            if (mediaSessionId != null) return pause()
        }
    }

    override suspend fun play() = mediaCommand("PLAY")

    override suspend fun pause() = mediaCommand("PAUSE")

    override suspend fun seek(positionMs: Long) = mediaCommand("SEEK") { put("currentTime", positionMs / 1000.0) }

    override suspend fun setVolume(level: Float) {
        request(RECEIVER_NS, RECEIVER) {
            put("type", "SET_VOLUME")
            putJsonObject("volume") { put("level", level.toDouble()) }
        }
        volume = level
    }

    override suspend fun status(): CastStatus {
        if (closedReason == null && (transportId == null || switching)) return CastStatus(CastState.Idle, 0L, loadedDurationMs, volume)
        val reply = request(MEDIA, transport()) { put("type", "GET_STATUS") }
        val status = (reply["status"] as? JsonArray)?.firstOrNull() as? JsonObject
        if (status == null) {
            return CastStatus(if (seenPlaying) CastState.Ended else CastState.Idle, 0L, loadedDurationMs, volume)
        }
        status.int("mediaSessionId")?.let { mediaSessionId = it }
        val state = mediaState(status)
        if (state == CastState.Playing) seenPlaying = true
        val duration = ((status["media"] as? JsonObject)?.get("duration") as? JsonPrimitive)?.doubleOrNull
        return CastStatus(
            state,
            ((status.double("currentTime") ?: 0.0) * 1000).toLong(),
            duration?.let { (it * 1000).toLong() } ?: loadedDurationMs,
            volume,
        )
    }

    /** Stops the media, then the receiver app, then disconnects; each step is tried even if one before it fails. */
    override suspend fun close() {
        try {
            val transport = transportId
            val media = mediaSessionId
            if (transport != null && media != null) {
                quietly("stopping the media") {
                    channel.send(
                        MEDIA,
                        transport,
                        buildJsonObject {
                            put("type", "STOP")
                            put("mediaSessionId", media)
                            put("requestId", channel.nextRequestId())
                        },
                    )
                }
            }
            // Sent without waiting for a reply: a session the device already reported closed still has its app running.
            appSessionId?.let { id ->
                quietly("stopping the receiver app") {
                    channel.send(
                        RECEIVER_NS,
                        RECEIVER,
                        buildJsonObject {
                            put("type", "STOP")
                            put("sessionId", id)
                            put("requestId", channel.nextRequestId())
                        },
                    )
                    withTimeoutOrNull(STOP_GRACE_MS) { while (closedReason == null) delay(100) }
                }
            }
            if (transport != null) quietly("closing the media channel") { channel.send(CONNECTION, transport, buildJsonObject { put("type", "CLOSE") }) }
            quietly("closing the connection") { channel.send(CONNECTION, RECEIVER, buildJsonObject { put("type", "CLOSE") }) }
        } finally {
            channel.close()
        }
    }

    private suspend fun quietly(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: TimeoutCancellationException) {
            log?.log(Logger.Level.INFO, "$what on close timed out", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.INFO, "$what on close failed", e)
        }
    }

    private suspend fun mediaCommand(type: String, extra: JsonObjectBuilder.() -> Unit = {}) {
        val id = mediaSessionId ?: return
        request(MEDIA, transport()) {
            put("type", type)
            put("mediaSessionId", id)
            extra()
        }
    }

    private fun ensureOpen() {
        closedReason?.let { throw TechnicalException("E96004", "the cast session ended: $it") }
    }

    private fun transport(): String {
        ensureOpen()
        return transportId ?: throw TechnicalException("E96014", "the cast session has no receiver")
    }

    private suspend fun request(namespace: String, destination: String, body: JsonObjectBuilder.() -> Unit): JsonObject {
        ensureOpen()
        val id = channel.nextRequestId()
        val reply = channel.expect(id)
        try {
            channel.send(
                namespace,
                destination,
                buildJsonObject {
                    body()
                    put("requestId", id)
                },
            )
            return withTimeout(REPLY_TIMEOUT_MS) { reply.await() }
        } catch (e: TimeoutCancellationException) {
            throw TechnicalException("E96005", "the cast device did not answer a $namespace request", cause = e)
        } finally {
            channel.forget(id)
        }
    }

    private suspend fun readLoop() = channel.readLoop(
        onMessage = ::onMessage,
        onFailure = { e ->
            if (closedReason == null) {
                closedReason = if (e is EOFException) "the device disconnected" else "the connection failed"
                log?.log(Logger.Level.INFO, "the cast connection ended", e)
            }
        },
        endReason = { closedReason },
        onEnded = { ended -> launchWaiter?.second?.completeExceptionally(ended) },
    )

    private fun onMessage(message: CastMessage, payload: JsonObject) {
        when {
            message.namespace == CONNECTION && payload.string("type") == "CLOSE" && message.source == transportId && !switching ->
                closedReason = "the receiver closed the connection"
            message.namespace == MDX && payload.string("type") == "mdxSessionStatus" ->
                ((payload["data"] as? JsonObject)?.string("screenId"))?.let { screenIdWaiter?.complete(it) }
            message.namespace == RECEIVER_NS && payload.string("type") == "LAUNCH_ERROR" ->
                launchWaiter?.second?.completeExceptionally(
                    TechnicalException("E96002", "the cast device refused to launch receiver ${launchWaiter?.first}: $payload"),
                )
            message.namespace == RECEIVER_NS && payload.string("type") == "RECEIVER_STATUS" -> {
                val status = payload["status"] as? JsonObject
                (status?.get("volume") as? JsonObject)?.double("level")?.let { volume = it.toFloat() }
                launchWaiter?.let { (id, waiter) ->
                    payload.app(id)?.takeIf { it.string("transportId") != null }?.let { waiter.complete(it) }
                }
                if (!switching && transportId != null && payload.app(appId) == null) {
                    closedReason = "the receiver app was stopped on the device"
                }
            }
        }
    }

    companion object {
        private const val MEDIA_APP_ID = "CC1AD845"
        private const val YOUTUBE_APP_ID = "233637DE"
        private const val PAUSE_TRIES = 20
        private const val REPLY_TIMEOUT_MS = 10_000L
        private const val LAUNCH_TIMEOUT_MS = 30_000L
        private const val STOP_GRACE_MS = 1_500L

        suspend fun connect(device: CastDevice, log: Logger?): ChromecastSession {
            val channel = CastChannel.open(device)
            val session = ChromecastSession(device, channel, log)
            try {
                session.start()
            } catch (e: Throwable) {
                channel.close()
                throw e
            }
            return session
        }
    }
}
