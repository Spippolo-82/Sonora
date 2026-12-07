package io.ymusic.ui.cast

import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import projectcommon.error.TechnicalException
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.random.Random

/** mDNS one-shot query for `_googlecast._tcp`; devices answer the query's own port directly. */
internal object CastMdns {
    private const val SERVICE = "_googlecast._tcp.local"

    fun scan(timeoutMs: Int): List<CastDevice> {
        val found = mutableMapOf<String, CastDevice>()
        DatagramSocket().use { socket ->
            socket.soTimeout = 400
            val query = query()
            val group = InetAddress.getByName("224.0.0.251")
            repeat(2) { socket.send(DatagramPacket(query, query.size, group, 5353)) }
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(9000)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                parse(packet.data.copyOf(packet.length), packet.address.hostAddress)?.let { found[it.id] = it }
            }
        }
        return found.values.toList()
    }

    private fun query(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        SERVICE.split('.').forEach { label ->
            out.write(label.length)
            out.write(label.toByteArray())
        }
        out.write(byteArrayOf(0, 0, 12, 0, 1))
        return out.toByteArray()
    }

    /** The device a response describes, or null when it describes no cast device. */
    private fun parse(data: ByteArray, source: String): CastDevice? {
        if (data.size < 12) return null
        fun u16(at: Int) = ((data[at].toInt() and 0xff) shl 8) or (data[at + 1].toInt() and 0xff)
        val questions = u16(4)
        val records = u16(6) + u16(8) + u16(10)
        var at = 12
        repeat(questions) { at = readName(data, at).second + 4 }
        var txt: Map<String, String>? = null
        var port = 8009
        var instance: String? = null
        repeat(records) {
            if (at + 10 > data.size) return@repeat
            val (owner, next) = readName(data, at)
            val type = u16(next)
            val length = u16(next + 8)
            val rdata = next + 10
            if (rdata + length > data.size) return@repeat
            when (type) {
                16 -> if (owner.endsWith(SERVICE, ignoreCase = true)) {
                    instance = owner
                    txt = readTxt(data, rdata, length)
                }
                33 -> if (owner.endsWith(SERVICE, ignoreCase = true)) port = u16(rdata + 4)
            }
            at = rdata + length
        }
        val values = txt ?: return null
        val id = values["id"] ?: instance ?: return null
        val name = values["fn"] ?: instance?.substringBefore("._googlecast") ?: return null
        return CastDevice("cast:$id", name, CastKind.Chromecast, source, port)
    }

    private fun readTxt(data: ByteArray, from: Int, length: Int): Map<String, String> {
        val map = mutableMapOf<String, String>()
        var at = from
        while (at < from + length) {
            val n = data[at].toInt() and 0xff
            val entry = String(data, at + 1, minOf(n, from + length - at - 1))
            val eq = entry.indexOf('=')
            if (eq > 0) map[entry.substring(0, eq)] = entry.substring(eq + 1)
            at += n + 1
        }
        return map
    }

    /** A (possibly compressed) name and the offset just past it. */
    private fun readName(data: ByteArray, from: Int): Pair<String, Int> {
        val labels = mutableListOf<String>()
        var at = from
        var end = -1
        var jumps = 0
        while (at < data.size) {
            val n = data[at].toInt() and 0xff
            when {
                n == 0 -> {
                    at++
                    break
                }
                n and 0xc0 == 0xc0 -> {
                    if (end < 0) end = at + 2
                    if (++jumps > 20 || at + 1 >= data.size) break
                    at = ((n and 0x3f) shl 8) or (data[at + 1].toInt() and 0xff)
                }
                else -> {
                    labels += String(data, at + 1, minOf(n, data.size - at - 1))
                    at += n + 1
                }
            }
        }
        return labels.joinToString(".") to (if (end >= 0) end else at)
    }
}

/** CASTV2 over TLS to a cast device, playing through Google's Default Media Receiver. */
internal class ChromecastSession private constructor(
    override val device: CastDevice,
    private val socket: SSLSocket,
    private val log: Logger?,
) : CastSession {
    private val input = DataInputStream(socket.inputStream)
    private val output = DataOutputStream(socket.outputStream)
    private val writeLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestIds = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()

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
        scope.launch { readLoop() }
        send(CONNECTION, RECEIVER, connectPayload())
        send(
            RECEIVER_NS,
            RECEIVER,
            buildJsonObject {
                put("type", "GET_STATUS")
                put("requestId", requestIds.getAndIncrement())
            },
        )
        scope.launch {
            try {
                while (true) {
                    delay(5_000)
                    send(HEARTBEAT, RECEIVER, buildJsonObject { put("type", "PING") })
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
            send(
                RECEIVER_NS,
                RECEIVER,
                buildJsonObject {
                    put("type", "LAUNCH")
                    put("appId", id)
                    put("requestId", requestIds.getAndIncrement())
                },
            )
            val app = try {
                withTimeout(LAUNCH_TIMEOUT_MS) { waiter.await() }
            } catch (e: TimeoutCancellationException) {
                throw TechnicalException("E96002", "receiver $id did not start in time", cause = e)
            }
            val transport = app.string("transportId") ?: throw TechnicalException("E96002", "receiver $id has no transport: $app")
            transportId = transport
            appSessionId = app.string("sessionId")
            appId = id
            mediaSessionId = null
            send(CONNECTION, transport, connectPayload())
        } finally {
            launchWaiter = null
            switching = false
        }
    }

    override suspend fun load(media: CastMedia, startMs: Long, play: Boolean) {
        ensureApp(MEDIA_APP_ID)
        val reply = request(MEDIA, transport()) {
            put("type", "LOAD")
            put("autoplay", play)
            put("currentTime", startMs / 1000.0)
            putJsonObject("media") {
                put("contentId", media.url)
                put("contentUrl", media.url)
                put("streamType", "BUFFERED")
                put("contentType", media.mimeType)
                media.durationMs?.let { put("duration", it / 1000.0) }
                putJsonObject("metadata") {
                    put("metadataType", 3)
                    put("title", media.title)
                    if (media.artist.isNotEmpty()) put("artist", media.artist)
                    if (media.album.isNotEmpty()) put("albumName", media.album)
                    media.artUrl?.let { url -> put("images", buildJsonArray { add(buildJsonObject { put("url", url) }) }) }
                }
            }
        }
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
        send(MDX, transport(), buildJsonObject { put("type", "getMdxSessionStatus") })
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
        val state = when (status.string("playerState")) {
            "PLAYING" -> CastState.Playing.also { seenPlaying = true }
            "BUFFERING", "LOADING" -> CastState.Buffering
            "PAUSED" -> CastState.Paused
            else -> when (status.string("idleReason")) {
                "FINISHED" -> CastState.Ended
                "ERROR" -> CastState.Failed
                else -> CastState.Idle
            }
        }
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
                    send(
                        MEDIA,
                        transport,
                        buildJsonObject {
                            put("type", "STOP")
                            put("mediaSessionId", media)
                            put("requestId", requestIds.getAndIncrement())
                        },
                    )
                }
            }
            // Sent without waiting for a reply: a session the device already reported closed still has its app running.
            appSessionId?.let { id ->
                quietly("stopping the receiver app") {
                    send(
                        RECEIVER_NS,
                        RECEIVER,
                        buildJsonObject {
                            put("type", "STOP")
                            put("sessionId", id)
                            put("requestId", requestIds.getAndIncrement())
                        },
                    )
                    withTimeoutOrNull(STOP_GRACE_MS) { while (closedReason == null) delay(100) }
                }
            }
            if (transport != null) quietly("closing the media channel") { send(CONNECTION, transport, buildJsonObject { put("type", "CLOSE") }) }
            quietly("closing the connection") { send(CONNECTION, RECEIVER, buildJsonObject { put("type", "CLOSE") }) }
        } finally {
            scope.cancel()
            withContext(Dispatchers.IO) { socket.close() }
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

    private fun transport(): String {
        closedReason?.let { throw TechnicalException("E96004", "the cast session ended: $it") }
        return transportId ?: throw TechnicalException("E96004", "the cast session has no receiver")
    }

    private suspend fun request(namespace: String, destination: String, body: JsonObjectBuilder.() -> Unit): JsonObject {
        closedReason?.let { throw TechnicalException("E96004", "the cast session ended: $it") }
        val id = requestIds.getAndIncrement()
        val reply = CompletableDeferred<JsonObject>()
        pending[id] = reply
        try {
            send(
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
            pending.remove(id)
        }
    }

    private suspend fun send(namespace: String, destination: String, payload: JsonObject) {
        val frame = encode(SENDER, destination, namespace, payload.toString())
        writeLock.withLock {
            withContext(Dispatchers.IO) {
                output.writeInt(frame.size)
                output.write(frame)
                output.flush()
            }
        }
    }

    private suspend fun readLoop() {
        try {
            while (true) {
                val length = input.readInt()
                if (length !in 0..MAX_FRAME) throw IOException("cast frame of $length bytes")
                val frame = ByteArray(length)
                input.readFully(frame)
                val message = decode(frame)
                val payload = Json.parseToJsonElement(message.payload) as? JsonObject ?: continue
                when {
                    message.namespace == HEARTBEAT && payload.string("type") == "PING" ->
                        send(HEARTBEAT, message.source, buildJsonObject { put("type", "PONG") })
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
                payload.int("requestId")?.takeIf { it != 0 }?.let { pending[it]?.complete(payload) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (closedReason == null) {
                closedReason = if (e is EOFException) "the device disconnected" else "the connection failed"
                log?.log(Logger.Level.INFO, "the cast connection ended", e)
            }
        } finally {
            val ended = IOException(closedReason ?: "the cast connection ended")
            pending.values.forEach { it.completeExceptionally(ended) }
            launchWaiter?.second?.completeExceptionally(ended)
        }
    }

    /** What Google's own senders send on CONNECT; some devices ignore a bare one. */
    private fun connectPayload() = buildJsonObject {
        put("type", "CONNECT")
        putJsonObject("origin") {}
        put("userAgent", "Sonora")
        putJsonObject("senderInfo") {
            put("sdkType", 2)
            put("version", "15.605.1.3")
            put("browserVersion", "44.0.2403.30")
            put("platform", 4)
            put("systemVersion", "Macintosh; Intel Mac OS X10_10_3")
            put("connectionType", 1)
        }
    }

    private fun JsonObject.app(id: String?): JsonObject? = ((this["status"] as? JsonObject)?.get("applications") as? JsonArray)
        ?.mapNotNull { it as? JsonObject }?.firstOrNull { it.string("appId") == id }

    companion object {
        private const val MEDIA_APP_ID = "CC1AD845"
        private const val YOUTUBE_APP_ID = "233637DE"
        private const val MDX = "urn:x-cast:com.google.youtube.mdx"
        private const val PAUSE_TRIES = 20
        private const val SENDER = "sender-0"
        private const val RECEIVER = "receiver-0"
        private const val CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
        private const val HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
        private const val RECEIVER_NS = "urn:x-cast:com.google.cast.receiver"
        private const val MEDIA = "urn:x-cast:com.google.cast.media"
        private const val REPLY_TIMEOUT_MS = 10_000L
        private const val LAUNCH_TIMEOUT_MS = 30_000L
        private const val STOP_GRACE_MS = 1_500L
        private const val MAX_FRAME = 1 shl 20

        suspend fun connect(device: CastDevice, log: Logger?): ChromecastSession {
            val socket = withContext(Dispatchers.IO) {
                // Cast devices present self-signed certificates; the protocol authenticates them separately.
                val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(TrustAnyCertificate), null) }
                (context.socketFactory.createSocket() as SSLSocket).apply {
                    connect(InetSocketAddress(device.host, device.port.takeIf { it > 0 } ?: 8009), 5_000)
                    startHandshake()
                }
            }
            val session = ChromecastSession(device, socket, log)
            try {
                session.start()
            } catch (e: Throwable) {
                session.scope.cancel()
                withContext(Dispatchers.IO) { socket.close() }
                throw e
            }
            return session
        }
    }
}

/**
 * The YouTube app's remote-control ("lounge") API, as YouTube's own senders use it: trade the TV's screen id for a
 * lounge token, bind a remote session, then set its playlist to one video.
 */
internal object YoutubeLounge {
    private const val BASE = "https://www.youtube.com/api/lounge"

    fun play(screenId: String, videoId: String, startMs: Long) {
        val token = post("$BASE/pairing/get_lounge_token_batch", mapOf("screen_ids" to screenId), loungeToken = null)
            .let { Json.parseToJsonElement(it) as? JsonObject }
            ?.let { (it["screens"] as? JsonArray)?.firstOrNull() as? JsonObject }
            ?.string("loungeToken")
            ?: throw TechnicalException("E96008", "YouTube gave no lounge token for the cast device")
        val rid = AtomicInteger(Random.nextInt(10_000, 80_000))
        val bound = post(
            "$BASE/bc/bind?" + query(mapOf("RID" to rid.getAndIncrement().toString(), "VER" to "8", "CVER" to "1")),
            mapOf(
                "device" to "REMOTE_CONTROL",
                "id" to UUID.randomUUID().toString(),
                "name" to "Sonora",
                "mdx-version" to "3",
                "pairing_type" to "cast",
                "app" to "android-phone-13.14.55",
            ),
            token,
        )
        val sid = Regex(""""c","(.*?)",""").find(bound)?.groupValues?.get(1)
        val gsession = Regex(""""S","(.*?)"]""").find(bound)?.groupValues?.get(1)
        if (sid == null || gsession == null) throw TechnicalException("E96009", "YouTube's lounge bind gave no session")
        post(
            "$BASE/bc/bind?" + query(mapOf("SID" to sid, "gsessionid" to gsession, "RID" to rid.getAndIncrement().toString(), "VER" to "8", "CVER" to "1")),
            mapOf(
                "count" to "1",
                "req0__sc" to "setPlaylist",
                "req0_videoId" to videoId,
                "req0_listId" to "",
                "req0_currentTime" to (startMs / 1000).toString(),
                "req0_currentIndex" to "-1",
                "req0_audioOnly" to "false",
            ),
            token,
        )
    }

    private fun post(url: String, form: Map<String, String>, loungeToken: String?): String {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Origin", "https://www.youtube.com")
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            loungeToken?.let { c.setRequestProperty("X-YouTube-LoungeId-Token", it) }
            c.outputStream.use { it.write(query(form).toByteArray()) }
            val status = c.responseCode
            if (status !in 200..299) throw TechnicalException("E96010", "YouTube's lounge answered HTTP $status")
            return c.inputStream.use { String(it.readBytes()) }
        } finally {
            c.disconnect()
        }
    }

    private fun query(params: Map<String, String>) =
        params.entries.joinToString("&") { (k, v) -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }
}

private object TrustAnyCertificate : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private class CastMessage(val source: String, val destination: String, val namespace: String, val payload: String)

/** CastMessage protobuf: version, source, destination, namespace, payload type STRING, utf8 payload. */
private fun encode(source: String, destination: String, namespace: String, payload: String): ByteArray {
    val out = ByteArrayOutputStream()
    fun varint(value: Long) {
        var v = value
        while (v >= 0x80) {
            out.write(((v and 0x7f) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }
    fun string(field: Int, value: String) {
        val bytes = value.toByteArray()
        varint((field shl 3 or 2).toLong())
        varint(bytes.size.toLong())
        out.write(bytes)
    }
    varint(1 shl 3)
    varint(0)
    string(2, source)
    string(3, destination)
    string(4, namespace)
    varint(5 shl 3)
    varint(0)
    string(6, payload)
    return out.toByteArray()
}

private fun decode(frame: ByteArray): CastMessage {
    var at = 0
    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (at >= frame.size) throw IOException("truncated cast frame")
            val b = frame[at++].toInt()
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }
    val strings = mutableMapOf<Int, String>()
    while (at < frame.size) {
        val key = varint().toInt()
        when (key and 7) {
            0 -> varint()
            1 -> at += 8
            2 -> {
                val n = varint().toInt()
                if (n < 0 || at + n > frame.size) throw IOException("truncated cast frame")
                strings[key ushr 3] = String(frame, at, n)
                at += n
            }
            5 -> at += 4
            else -> throw IOException("unknown wire type in a cast frame")
        }
    }
    return CastMessage(strings[2].orEmpty(), strings[3].orEmpty(), strings[4].orEmpty(), strings[6].orEmpty())
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
