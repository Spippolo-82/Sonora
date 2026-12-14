package io.sonora.feature.connect.cast

import io.sonora.core.spi.cast.CastDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/** The CASTV2 frames of one TLS connection: writes, the read loop, heartbeat answers and replies matched by request id. */
internal class CastChannel private constructor(private val socket: SSLSocket) {
    private val input = DataInputStream(socket.inputStream)
    private val output = DataOutputStream(socket.outputStream)
    private val writeLock = Mutex()
    private val requestIds = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun nextRequestId(): Int = requestIds.getAndIncrement()

    /** The reply that a message carrying request id [id] will complete; [forget] it once answered or abandoned. */
    fun expect(id: Int): CompletableDeferred<JsonObject> = CompletableDeferred<JsonObject>().also { pending[id] = it }

    fun forget(id: Int) {
        pending.remove(id)
    }

    suspend fun send(namespace: String, destination: String, payload: JsonObject) {
        val frame = encode(SENDER, destination, namespace, payload.toString())
        writeLock.withLock {
            withContext(Dispatchers.IO) {
                output.writeInt(frame.size)
                output.write(frame)
                output.flush()
            }
        }
    }

    /**
     * Reads frames until the connection ends: [onMessage] sees each one before its reply is matched, [onFailure] the
     * error that ended it, and [onEnded] the error every waiting request fails with, named by [endReason].
     */
    suspend fun readLoop(
        onMessage: (CastMessage, JsonObject) -> Unit,
        onFailure: (Exception) -> Unit,
        endReason: () -> String?,
        onEnded: (IOException) -> Unit,
    ) {
        try {
            while (true) {
                val length = input.readInt()
                if (length !in 0..MAX_FRAME) throw IOException("cast frame of $length bytes")
                val frame = ByteArray(length)
                input.readFully(frame)
                val message = decode(frame)
                val payload = Json.parseToJsonElement(message.payload) as? JsonObject ?: continue
                if (message.namespace == HEARTBEAT && payload.string("type") == "PING") {
                    send(HEARTBEAT, message.source, buildJsonObject { put("type", "PONG") })
                } else {
                    onMessage(message, payload)
                }
                payload.int("requestId")?.takeIf { it != 0 }?.let { pending[it]?.complete(payload) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
        } finally {
            val ended = IOException(endReason() ?: "the cast connection ended")
            pending.values.forEach { it.completeExceptionally(ended) }
            onEnded(ended)
        }
    }

    suspend fun close() {
        scope.cancel()
        withContext(Dispatchers.IO) { socket.close() }
    }

    companion object {
        private const val MAX_FRAME = 1 shl 20

        suspend fun open(device: CastDevice): CastChannel = CastChannel(
            withContext(Dispatchers.IO) {
                // Cast devices present self-signed certificates; the protocol authenticates them separately.
                val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(TrustAnyCertificate), null) }
                (context.socketFactory.createSocket() as SSLSocket).apply {
                    connect(InetSocketAddress(device.host, device.port.takeIf { it > 0 } ?: 8009), 5_000)
                    startHandshake()
                }
            },
        )
    }
}
