package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.core.spi.ConnectPeer
import io.sonora.core.spi.DeviceKind
import io.sonora.core.spi.RoomLink
import io.sonora.feature.connect.ConnectCrypto.open
import io.sonora.feature.connect.ConnectCrypto.readFrame
import io.sonora.feature.connect.ConnectCrypto.seal
import io.sonora.feature.connect.ConnectCrypto.writeFrame
import io.sonora.feature.connect.ConnectWire.ENABLED
import io.sonora.feature.connect.ConnectWire.ID
import io.sonora.feature.connect.ConnectWire.ID_BYTES
import io.sonora.feature.connect.ConnectWire.INTERNET
import io.sonora.feature.connect.ConnectWire.MAX_CLOCK_SKEW_MS
import io.sonora.feature.connect.ConnectWire.NAME
import io.sonora.feature.connect.ConnectWire.NAME_MAX
import io.sonora.feature.connect.ConnectWire.PEER_TICK_MS
import io.sonora.feature.connect.ConnectWire.PROTOCOL
import io.sonora.feature.connect.ConnectWire.READ_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.RELAY
import io.sonora.feature.connect.ConnectWire.RELAY_ONLINE_MS
import io.sonora.feature.connect.ConnectWire.hex
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import java.io.IOException
import java.net.Socket
import kotlin.math.abs

/**
 * Connect over the local network and, for paired devices elsewhere, over an ntfy relay. On the network each device
 * announces itself with a UDP broadcast beacon and answers on a TCP port. Pairing agrees an ECDH (P-256) key that
 * both users check as a row of emoji; after that every request and answer is AES-GCM sealed with it, one TCP
 * connection per request, or relay messages on topics derived from the key that only the pair can name, and the
 * beacons carry a proof of that key for each paired device.
 * [onLocalNetwork] lets Android hold a multicast lock while the network side runs.
 */
class SonoraConnect(
    private val settings: SettingsStore,
    logger: Logger?,
    private val defaultName: String,
    override val deviceKind: DeviceKind = DeviceKind.Unknown,
    onLocalNetwork: (Boolean) -> Unit = {},
) : ConnectTransport {
    private val log = logger?.fork("connect")
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> log?.log(Logger.Level.ERROR, "connect: a background job failed", e) },
    )

    /** False while the app is in the background and not playing: beacons slow down and the multicast lock is let go. */
    private val active = MutableStateFlow(true)

    /** Set by the shell: the app is in front, or playing. */
    fun setActive(on: Boolean) {
        active.value = on
    }

    override val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, false)

    override val deviceName: StateFlow<String> = settings.string(NAME, defaultName)

    override val internet: StateFlow<Boolean> = settings.boolean(INTERNET, false)

    override val relayServer: StateFlow<String> = settings.string(RELAY, NtfyRelay.DEFAULT_SERVER)

    @Volatile private var handler: (suspend (String, JsonObject) -> JsonObject)? = null

    private val book = PairedBook(settings)
    private val answered = AnsweredRequests()
    private val lan = LanNetwork(scope, log, deviceName, deviceKind, active, book, onLocalNetwork, ::answer)
    private val pairings = Pairing(scope, log, ::myId, deviceName, book::add)
    private val relay = RelayChannel(scope, log, ::myId, ::serveBody, ::outcome)
    private val links = LinkPairing(log, lan, pairings, relay, book.paired, ::myId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ticks = combine(enabled, internet) { lan, relayed -> lan || relayed }.distinctUntilChanged().flatMapLatest { running ->
        flow {
            while (true) {
                emit(System.currentTimeMillis())
                // With both off nothing new is heard: a slow tick only lets the last heard devices go offline.
                delay(if (running) PEER_TICK_MS else RELAY_ONLINE_MS)
            }
        }
    }

    override val peers: StateFlow<List<ConnectPeer>> = combine(book.paired, lan.seen, relay.heard, ticks) { paired, seen, heard, now ->
        val online = seen.filterValues { it.online(now) }
        paired.values.map { p ->
            val near = p.id in online
            val remote = !near && heard[p.id]?.let { now - it < RELAY_ONLINE_MS } == true
            val kind = online[p.id]?.kind?.takeUnless { it == DeviceKind.Unknown } ?: p.kind
            ConnectPeer(p.id, p.name, paired = true, online = near || remote, remote = remote, kind = kind)
        }.sortedBy { it.name.lowercase() } +
            online.filterKeys { it !in paired }
                .map { (id, s) -> ConnectPeer(id, s.name, paired = false, online = true, kind = s.kind, outdated = s.version < PROTOCOL) }
                .sortedBy { it.name.lowercase() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val pairing: StateFlow<ConnectPairing?> = pairings.pairing

    override val outdatedAsks: Flow<String> = pairings.outdatedAsks

    init {
        scope.launch { book.sealStoredKeys() }
        scope.launch {
            enabled.collectLatest { on ->
                if (on) {
                    try {
                        lan.run(myId())
                    } finally {
                        pairings.closeQrInvite()
                    }
                }
            }
        }
        scope.launch {
            combine(internet, relayServer, book.paired, relay.linkTopic) { on, server, paired, link ->
                if (on) RelayPlan(server, paired.values, link) else null
            }.distinctUntilChanged().collectLatest { plan -> if (plan != null) relay.run(plan) }
        }
    }

    override suspend fun setInternet(on: Boolean) {
        settings.putBoolean(INTERNET, on)
    }

    override suspend fun setRelayServer(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isNotEmpty() && !clean.startsWith("https://") && !clean.startsWith("http://")) {
            throw ConnectException(Reason.Failed, "relay address must be http(s): $clean")
        }
        settings.putString(RELAY, clean.ifEmpty { NtfyRelay.DEFAULT_SERVER })
    }

    override suspend fun setEnabled(on: Boolean) {
        settings.putBoolean(ENABLED, on)
    }

    override suspend fun setDeviceName(name: String) {
        settings.putString(NAME, name.trim().take(NAME_MAX).ifEmpty { defaultName })
    }

    override fun serve(handler: suspend (peerId: String, message: JsonObject) -> JsonObject) {
        this.handler = handler
    }

    override suspend fun forget(peerId: String) = book.forget(peerId)

    override suspend fun pair(peerId: String) = links.pair(peerId)

    override suspend fun newQrInvite(): String? = if (enabled.value) links.newQrInvite() else null

    override suspend fun pairWithQr(invite: String): String = links.pairWithQr(invite)

    override fun newLinkCode(): String = links.newLinkCode()

    override suspend fun pairWithCode(code: String, showing: Boolean) {
        if (!internet.value) throw ConnectException(Reason.Offline, "internet linking is off")
        links.pairWithCode(code, showing)
    }

    override fun room(code: String): RoomLink = links.room(code, relayServer.value)

    override fun confirmPairing() = pairings.confirm()

    override fun cancelPairing() = pairings.cancel()

    private suspend fun myId(): String = settings.string(ID, "").value.ifEmpty {
        val id = hex(ByteArray(ID_BYTES).also(ConnectCrypto.random::nextBytes))
        settings.putString(ID, id)
        id
    }

    private suspend fun answer(socket: Socket) {
        socket.use {
            try {
                socket.soTimeout = READ_TIMEOUT_MS
                val slow = scope.launch {
                    delay(READ_TIMEOUT_MS.toLong())
                    socket.close()
                }
                val first = try {
                    readFrame(socket)
                } finally {
                    slow.cancel()
                }
                when (first.stringOrNull("t")) {
                    "pair" -> pairings.answer(socket, first)
                    "msg" -> answerRequest(socket, first)
                    else -> log?.log(Logger.Level.WARN, "connect: unknown frame ${first.stringOrNull("t")}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConnectException) {
                log?.log(Logger.Level.INFO, "connect: incoming ${e.reason}: ${e.message}")
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "connect: incoming connection failed", e)
            }
        }
    }

    private suspend fun answerRequest(socket: Socket, frame: JsonObject) {
        val myId = myId()
        val peer = frame.stringOrNull("id")?.let { book.paired.value[it] }
        if (peer == null) {
            writeFrame(socket, buildJsonObject { put("t", "err"); put("reason", Reason.NotPaired.name) })
            return
        }
        val request = Json.parseToJsonElement(open(peer.key, frame, "req|${peer.id}|$myId")) as? JsonObject
            ?: throw ConnectException(Reason.Failed, "request is not an object")
        val ts = request.longOrNull("ts") ?: 0L
        val now = System.currentTimeMillis()
        if (abs(now - ts) > MAX_CLOCK_SKEW_MS) throw ConnectException(Reason.Failed, "stale request")
        if (!answered.firstTime("${peer.id}|${frame.stringOrNull("iv")}", now)) throw ConnectException(Reason.Failed, "repeated request")
        val body = request.objectOrNull("body") ?: throw ConnectException(Reason.Failed, "request has no body")
        writeFrame(socket, seal(peer.key, serveBody(peer, body).toString(), "res|$myId|${peer.id}"))
    }

    /** The handler's answer to [body], as the `{ok, body | reason}` the requester opens. */
    private suspend fun serveBody(peer: PairedDevice, body: JsonObject): JsonObject = try {
        val serve = handler ?: throw ConnectException(Reason.Failed, "not serving")
        buildJsonObject { put("ok", true); put("body", serve(peer.id, body)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ConnectException) {
        buildJsonObject { put("ok", false); put("reason", e.reason.name) }
    } catch (e: Exception) {
        log?.fork("request", mapOf("t" to (body.stringOrNull("t") ?: "?")))?.log(Logger.Level.WARN, "connect: answering failed", e)
        buildJsonObject { put("ok", false); put("reason", Reason.Failed.name) }
    }

    override suspend fun request(peerId: String, message: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val peer = book.paired.value[peerId] ?: throw ConnectException(Reason.NotPaired, "not paired with $peerId")
        val target = lan.seen.value[peerId]?.takeIf { it.online(System.currentTimeMillis()) }
        if (target == null) {
            if (!internet.value) throw ConnectException(Reason.Offline, "$peerId not seen")
            return@withContext relay.request(peer, message)
        }
        try {
            lanRequest(peer, target, message)
        } catch (e: ConnectException) {
            if (e.reason != Reason.Offline || !internet.value) throw e
            log?.log(Logger.Level.INFO, "connect: the network path failed; trying the relay", e)
            relay.request(peer, message)
        }
    }

    private suspend fun lanRequest(peer: PairedDevice, target: Seen, message: JsonObject): JsonObject {
        val peerId = peer.id
        val myId = myId()
        val plain = buildJsonObject { put("ts", System.currentTimeMillis()); put("body", message) }.toString()
        val reply = try {
            lan.connect(target).use { socket ->
                writeFrame(socket, JsonObject(seal(peer.key, plain, "req|$myId|$peerId") + ("id" to JsonPrimitive(myId))))
                readFrame(socket)
            }
        } catch (e: IOException) {
            throw ConnectException(Reason.Offline, "request to $peerId failed", e)
        }
        if (reply.stringOrNull("t") == "err") throw ConnectException(reason(reply.stringOrNull("reason")), "refused by $peerId")
        val response = try {
            Json.parseToJsonElement(open(peer.key, reply, "res|$peerId|$myId")) as? JsonObject
        } catch (e: ConnectException) {
            log?.log(Logger.Level.WARN, "connect: unreadable answer from a paired device", e)
            throw e
        } ?: throw ConnectException(Reason.Failed, "answer is not an object")
        return outcome(peerId, response)
    }

    private fun outcome(peerId: String, response: JsonObject): JsonObject {
        if (response.boolOrNull("ok") != true) throw ConnectException(reason(response.stringOrNull("reason")), "$peerId answered ${response.stringOrNull("reason")}")
        return response.objectOrNull("body") ?: JsonObject(emptyMap())
    }

    private fun reason(name: String?): Reason = Reason.entries.firstOrNull { it.name == name } ?: Reason.Failed
}
