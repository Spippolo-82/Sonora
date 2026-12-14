package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.core.spi.RoomLink
import io.sonora.feature.connect.ConnectCrypto.inboxTopic
import io.sonora.feature.connect.ConnectCrypto.newRid
import io.sonora.feature.connect.ConnectCrypto.openCompressed
import io.sonora.feature.connect.ConnectCrypto.sealCompressed
import io.sonora.feature.connect.ConnectWire.HERE_EVERY_MS
import io.sonora.feature.connect.ConnectWire.MAX_CLOCK_SKEW_MS
import io.sonora.feature.connect.ConnectWire.RELAY_CHUNK
import io.sonora.feature.connect.ConnectWire.RELAY_DONE_MAX
import io.sonora.feature.connect.ConnectWire.RELAY_MAX_PARTS
import io.sonora.feature.connect.ConnectWire.RELAY_TIMEOUT_MS
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** What the relay listens on: the paired devices' inbox topics on [server], and the link-code topic while pairing by code. */
internal data class RelayPlan(val server: String, val peers: Collection<PairedDevice>, val link: String?)

/**
 * Connect over an ntfy relay, for paired devices on other networks: relay messages on topics derived from the pair's
 * key that only the pair can name, link-code topics for pairing over the internet, and listening rooms. [serve]
 * answers a request from a paired device; [outcome] reads an answer.
 */
internal class RelayChannel(
    private val scope: CoroutineScope,
    private val log: Logger?,
    private val myId: suspend () -> String,
    private val serve: suspend (PairedDevice, JsonObject) -> JsonObject,
    private val outcome: (peerId: String, response: JsonObject) -> JsonObject,
) {
    @Volatile private var relay: NtfyRelay? = null

    /** When each paired device was last heard over the relay. */
    val heard = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** The link-code topic while pairing by code, which the relay subscription then includes. */
    val linkTopic = MutableStateFlow<String?>(null)
    private val openTopics = MutableStateFlow<Set<String>>(emptySet())
    private val linkInbox = Channel<JsonObject>(Channel.UNLIMITED)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()
    private val parts = HashMap<String, Array<String?>>()
    private val done = LinkedHashSet<String>()
    private val lastHere = ConcurrentHashMap<String, Long>()

    suspend fun run(plan: RelayPlan) {
        val myId = myId()
        val r = NtfyRelay(plan.server, log)
        val byTopic = plan.peers.associateBy { inboxTopic(it.key, myId) }
        val topics = byTopic.keys + listOfNotNull(plan.link)
        if (topics.isEmpty()) return
        log?.log(Logger.Level.DEBUG, "connect: relay listening on ${topics.size} topics")
        relay = r
        var announced = false
        try {
            r.subscribe(topics).collect { event ->
                when (event) {
                    RelayEvent.Opened -> {
                        openTopics.value = topics.toSet()
                        if (!announced) {
                            announced = true
                            plan.peers.forEach { peer -> scope.launch { sendQuietly(r, peer, myId, "h", newRid(), JsonObject(emptyMap())) } }
                        }
                    }
                    is RelayEvent.Message -> if (event.topic == plan.link) {
                        onLinkMessage(event.text)
                    } else {
                        byTopic[event.topic]?.let { peer -> scope.launch { onMessage(r, peer, myId, event.text) } }
                    }
                }
            }
        } finally {
            if (relay === r) relay = null
            openTopics.value = emptySet()
        }
    }

    suspend fun request(peer: PairedDevice, message: JsonObject): JsonObject {
        val r = relay ?: throw ConnectException(Reason.Offline, "the relay is not connected")
        val rid = newRid()
        val answer = CompletableDeferred<JsonObject>()
        pending[rid] = answer
        try {
            val plain = buildJsonObject { put("ts", System.currentTimeMillis()); put("body", message) }
            send(r, peer, myId(), "q", rid, plain)
            val response = withTimeoutOrNull(RELAY_TIMEOUT_MS) { answer.await() } ?: run {
                heard.update { it - peer.id }
                throw ConnectException(Reason.Offline, "${peer.id} did not answer over the relay")
            }
            return outcome(peer.id, response)
        } finally {
            pending.remove(rid)
        }
    }

    /** Opens [topic] for pairing by link code; the caller clears [linkTopic] once done. */
    suspend fun openLink(topic: String): PairLink {
        while (linkInbox.tryReceive().isSuccess) Unit
        linkTopic.value = topic
        withTimeoutOrNull(RELAY_TIMEOUT_MS) { openTopics.first { topic in it } }
            ?: throw ConnectException(Reason.Offline, "the relay did not open the link topic")
        val r = relay ?: throw ConnectException(Reason.Offline, "the relay is not connected")
        return LinkTopic(r, topic, newRid())
    }

    fun room(server: String, topic: String, key: ByteArray): RoomLink = RelayRoom(NtfyRelay(server, log), topic, key, newRid())

    /** Seals [plain] for [peer] and posts it to the peer's inbox topic, split to fit the relay's message size. */
    private suspend fun send(r: NtfyRelay, peer: PairedDevice, myId: String, kind: String, rid: String, plain: JsonObject) {
        val sealed = sealCompressed(peer.key, plain.toString(), "relay|$kind|$myId|${peer.id}|$rid")
        val chunks = sealed.chunked(RELAY_CHUNK)
        if (chunks.size > RELAY_MAX_PARTS) throw ConnectException(Reason.Failed, "relay message of ${chunks.size} parts")
        val topic = inboxTopic(peer.key, peer.id)
        chunks.forEachIndexed { i, chunk ->
            val envelope = buildJsonObject {
                put("f", myId)
                put("r", rid)
                put("k", kind)
                put("p", i)
                put("n", chunks.size)
                put("d", chunk)
            }
            r.publish(topic, envelope.toString())
        }
    }

    /** For presence messages, whose loss only delays a device showing as online. */
    private suspend fun sendQuietly(r: NtfyRelay, peer: PairedDevice, myId: String, kind: String, rid: String, plain: JsonObject) {
        try {
            send(r, peer, myId, kind, rid, plain)
        } catch (e: ConnectException) {
            log?.log(Logger.Level.INFO, "connect: a relay presence message failed", e)
        }
    }

    private suspend fun onMessage(r: NtfyRelay, peer: PairedDevice, myId: String, text: String) {
        try {
            val envelope = Json.parseToJsonElement(text) as? JsonObject ?: return
            if (envelope.stringOrNull("f") != peer.id) return
            val rid = envelope.stringOrNull("r")?.takeIf { it.length in 8..32 } ?: return
            val kind = envelope.stringOrNull("k") ?: return
            val count = envelope.intOrNull("n")?.takeIf { it in 1..RELAY_MAX_PARTS } ?: return
            val index = envelope.intOrNull("p")?.takeIf { it in 0 until count } ?: return
            val whole = synchronized(parts) {
                val id = "${peer.id}|$rid|$kind"
                if (id in done) return
                val received = parts.getOrPut(id) { arrayOfNulls(count) }
                if (received.size != count) return
                received[index] = envelope.stringOrNull("d") ?: return
                if (received.any { it == null }) return
                parts.remove(id)
                done += id
                if (done.size > RELAY_DONE_MAX) done.remove(done.first())
                received.joinToString("")
            }
            val plain = Json.parseToJsonElement(openCompressed(peer.key, whole, "relay|$kind|${peer.id}|$myId|$rid")) as? JsonObject ?: return
            heard.update { it + (peer.id to System.currentTimeMillis()) }
            when (kind) {
                "q" -> {
                    val ts = plain.longOrNull("ts") ?: 0L
                    if (abs(System.currentTimeMillis() - ts) > MAX_CLOCK_SKEW_MS) throw ConnectException(Reason.Failed, "stale relay request")
                    val body = plain.objectOrNull("body") ?: throw ConnectException(Reason.Failed, "relay request has no body")
                    send(r, peer, myId, "a", rid, serve(peer, body))
                }
                "a" -> pending[rid]?.complete(plain)
                "h" -> {
                    val now = System.currentTimeMillis()
                    if (now - (lastHere[peer.id] ?: 0L) > HERE_EVERY_MS) {
                        lastHere[peer.id] = now
                        sendQuietly(r, peer, myId, "e", newRid(), JsonObject(emptyMap()))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "connect: a relay message could not be handled", e)
        }
    }

    private fun onLinkMessage(text: String) {
        val frame = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            log?.log(Logger.Level.INFO, "connect: an unreadable link message", e)
            null
        } ?: return
        linkInbox.trySend(frame)
    }

    /** Members tell their own messages apart by [memberId], since a subscriber gets what it publishes too. */
    private inner class RelayRoom(private val r: NtfyRelay, private val topic: String, private val key: ByteArray, private val memberId: String) : RoomLink {
        override val messages: Flow<JsonObject> = r.subscribe(listOf(topic)).mapNotNull { event ->
            val text = when (event) {
                RelayEvent.Opened -> return@mapNotNull JsonObject(emptyMap())
                is RelayEvent.Message -> event.text
            }
            try {
                val envelope = Json.parseToJsonElement(text) as? JsonObject ?: return@mapNotNull null
                val from = envelope.stringOrNull("f")?.takeIf { it != memberId } ?: return@mapNotNull null
                Json.parseToJsonElement(openCompressed(key, envelope.stringOrNull("d") ?: return@mapNotNull null, "room|$from")) as? JsonObject
            } catch (e: IllegalArgumentException) {
                log?.log(Logger.Level.INFO, "connect: an unreadable room message", e)
                null
            } catch (e: ConnectException) {
                log?.log(Logger.Level.INFO, "connect: a room message that does not open", e)
                null
            }
        }

        override suspend fun send(message: JsonObject) {
            val sealed = sealCompressed(key, message.toString(), "room|$memberId")
            if (sealed.length > RELAY_CHUNK) throw ConnectException(Reason.Failed, "a room message of ${sealed.length} characters")
            r.publish(topic, buildJsonObject { put("f", memberId); put("d", sealed) }.toString())
        }
    }

    /** Both devices subscribe to the link topic and so also get their own frames back; [nonce] tells them apart. */
    private inner class LinkTopic(private val r: NtfyRelay, private val topic: String, private val nonce: String) : PairLink {
        override suspend fun send(frame: JsonObject) {
            try {
                r.publish(topic, JsonObject(frame + ("nonce" to JsonPrimitive(nonce))).toString())
            } catch (e: ConnectException) {
                throw IOException("a link frame could not be sent", e)
            }
        }

        override suspend fun receive(timeoutMs: Long): JsonObject = withTimeoutOrNull(timeoutMs) {
            var frame: JsonObject
            do {
                frame = linkInbox.receive()
            } while (frame.stringOrNull("nonce") == nonce)
            frame
        } ?: throw IOException("no link frame within $timeoutMs ms")

        override fun close() = Unit
    }
}
