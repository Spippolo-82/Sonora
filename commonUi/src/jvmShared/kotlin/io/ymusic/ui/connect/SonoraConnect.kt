package io.ymusic.ui.connect

import io.ymusic.settings.SettingsStore
import io.ymusic.ui.connect.ConnectException.Reason
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs

/**
 * Connect over the local network and, for paired devices elsewhere, over an ntfy relay. On the network each device
 * announces itself with a UDP broadcast beacon and answers on a TCP port. Pairing agrees an ECDH (P-256) key that
 * both users check as a row of emoji; after that every request and answer is AES-GCM sealed with it, one TCP
 * connection per request, or relay messages on topics derived from the key that only the pair can name.
 * [onLocalNetwork] lets Android hold a multicast lock while the network side runs.
 */
@OptIn(ExperimentalEncodingApi::class)
class SonoraConnect(
    private val settings: SettingsStore,
    logger: Logger?,
    private val defaultName: String,
    private val onLocalNetwork: (Boolean) -> Unit = {},
) : ConnectTransport {
    private val log = logger?.fork("connect")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()

    private data class Paired(val id: String, val name: String, val key: ByteArray)

    /** [onlineMs]: how long the peer counts as online after this beacon, from the interval it announced. */
    private data class Seen(val name: String, val address: InetAddress, val port: Int, val atMs: Long, val onlineMs: Long = PEER_ONLINE_MS) {
        fun online(now: Long) = now - atMs < onlineMs
    }

    /** False while the app is in the background and not playing: beacons slow down and the multicast lock is let go. */
    private val active = MutableStateFlow(true)

    /** Set by the shell: the app is in front, or playing. */
    fun setActive(on: Boolean) {
        active.value = on
    }

    private class PendingPairing(val decision: CompletableDeferred<Boolean>)

    override val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, false)

    override val deviceName: StateFlow<String> = settings.string(NAME, defaultName)

    private val paired = MutableStateFlow(loadPaired())
    private val seen = MutableStateFlow<Map<String, Seen>>(emptyMap())
    private val ticks = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(PEER_TICK_MS)
        }
    }

    /** When each paired device was last heard over the relay. */
    private val relayHeard = MutableStateFlow<Map<String, Long>>(emptyMap())

    override val peers: StateFlow<List<ConnectPeer>> = combine(paired, seen, relayHeard, ticks) { paired, seen, heard, now ->
        val online = seen.filterValues { it.online(now) }
        paired.values.map { p ->
            val lan = p.id in online
            val remote = !lan && heard[p.id]?.let { now - it < RELAY_ONLINE_MS } == true
            ConnectPeer(p.id, p.name, paired = true, online = lan || remote, remote = remote)
        }.sortedBy { it.name.lowercase() } +
            online.filterKeys { it !in paired }.map { (id, s) -> ConnectPeer(id, s.name, paired = false, online = true) }.sortedBy { it.name.lowercase() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val pairingState = MutableStateFlow<ConnectPairing?>(null)
    override val pairing: StateFlow<ConnectPairing?> = pairingState

    @Volatile private var pending: PendingPairing? = null

    @Volatile private var tcpPort = 0

    @Volatile private var qrToken: ByteArray? = null

    @Volatile private var handler: (suspend (String, JsonObject) -> JsonObject)? = null

    override val internet: StateFlow<Boolean> = settings.boolean(INTERNET, false)

    override val relayServer: StateFlow<String> = settings.string(RELAY, NtfyRelay.DEFAULT_SERVER)

    @Volatile private var relay: NtfyRelay? = null

    /** The link-code topic while pairing by code, which the relay subscription then includes. */
    private val linkTopic = MutableStateFlow<String?>(null)
    private val openTopics = MutableStateFlow<Set<String>>(emptySet())
    private val linkInbox = Channel<JsonObject>(Channel.UNLIMITED)
    private val relayPending = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()
    private val relayParts = HashMap<String, Array<String?>>()
    private val relayDone = LinkedHashSet<String>()
    private val lastHere = ConcurrentHashMap<String, Long>()

    private data class RelayPlan(val server: String, val peers: Collection<Paired>, val link: String?)

    init {
        scope.launch {
            enabled.collectLatest { on -> if (on) runNetwork() }
        }
        scope.launch {
            combine(internet, relayServer, paired, linkTopic) { on, server, paired, link ->
                if (on) RelayPlan(server, paired.values, link) else null
            }.distinctUntilChanged().collectLatest { plan -> if (plan != null) runRelay(plan) }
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

    override suspend fun forget(peerId: String) {
        paired.update { it - peerId }
        savePaired()
    }

    private suspend fun myId(): String = settings.string(ID, "").value.ifEmpty {
        val id = hex(ByteArray(ID_BYTES).also(random::nextBytes))
        settings.putString(ID, id)
        id
    }

    // ---- network lifetime ----

    private suspend fun runNetwork() {
        val myId = myId()
        var opened: ServerSocket? = null
        val udp = DatagramSocket(null)
        val loops = scope.launch {
            val server = try {
                linkSocket().also { opened = it }
            } catch (e: IOException) {
                log?.log(Logger.Level.WARN, "connect: could not open its sockets", e)
                return@launch
            }
            try {
                udp.reuseAddress = true
                udp.broadcast = true
                udp.bind(InetSocketAddress(BEACON_PORT))
            } catch (e: IOException) {
                log?.log(Logger.Level.WARN, "connect: could not open its sockets", e)
                return@launch
            }
            launch { active.collect(onLocalNetwork) }
            tcpPort = server.localPort
            log?.log(Logger.Level.INFO, "connect: listening on tcp ${server.localPort} and udp $BEACON_PORT")
            launch { acceptLoop(server) }
            launch { listenLoop(udp, myId) }
            launch { beaconLoop(udp, myId, server.localPort) }
        }
        try {
            awaitCancellation()
        } finally {
            loops.cancel()
            tcpPort = 0
            qrToken = null
            opened?.close()
            udp.close()
            onLocalNetwork(false)
            seen.value = emptyMap()
        }
    }

    private fun linkSocket(): ServerSocket = try {
        ServerSocket(LINK_PORT)
    } catch (e: IOException) {
        log?.log(Logger.Level.INFO, "connect: port $LINK_PORT is taken, using any free one", e)
        ServerSocket(0)
    }

    private suspend fun acceptLoop(server: ServerSocket) {
        while (scope.isActive) {
            val socket = try {
                server.accept()
            } catch (e: SocketException) {
                if (server.isClosed) return
                throw e
            }
            scope.launch { answer(socket) }
        }
    }

    private fun listenLoop(udp: DatagramSocket, myId: String) {
        val buffer = ByteArray(BEACON_MAX)
        while (!udp.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                udp.receive(packet)
            } catch (e: SocketException) {
                if (udp.isClosed) return
                throw e
            }
            val beacon = try {
                Json.parseToJsonElement(String(packet.data, packet.offset, packet.length, Charsets.UTF_8)) as? JsonObject
            } catch (e: IllegalArgumentException) {
                null
            } ?: continue
            if (beacon.stringOrNull("app") != APP) continue
            val id = beacon.stringOrNull("id")?.takeIf(ID_PATTERN::matches) ?: continue
            val port = beacon.intOrNull("port")?.takeIf { it in 1..65535 } ?: continue
            if (id == myId) continue
            val name = beacon.stringOrNull("name")?.take(NAME_MAX) ?: continue
            val every = beacon.longOrNull("every")?.coerceIn(BEACON_INTERVAL_MS, IDLE_BEACON_INTERVAL_MS) ?: BEACON_INTERVAL_MS
            val onlineMs = PEER_ONLINE_MS + 3 * (every - BEACON_INTERVAL_MS)
            val before = seen.getAndUpdate { it + (id to Seen(name, packet.address, port, System.currentTimeMillis(), onlineMs)) }
            if (id !in before) log?.log(Logger.Level.INFO, "connect: a device is beaconing on the local network")
        }
    }

    private suspend fun beaconLoop(udp: DatagramSocket, myId: String, port: Int) {
        var warned = false
        while (!udp.isClosed) {
            val payload = buildJsonObject {
                put("app", APP)
                put("v", PROTOCOL)
                put("id", myId)
                put("name", deviceName.value)
                put("port", port)
                put("every", if (active.value) BEACON_INTERVAL_MS else IDLE_BEACON_INTERVAL_MS)
            }.toString().toByteArray(Charsets.UTF_8)
            for (target in broadcastAddresses()) {
                try {
                    udp.send(DatagramPacket(payload, payload.size, target, BEACON_PORT))
                } catch (e: IOException) {
                    if (udp.isClosed) return
                    // One warning per network session: an interface without broadcast fails every beacon.
                    if (!warned) log?.log(Logger.Level.WARN, "connect: beacon to $target failed", e)
                    warned = true
                }
            }
            if (active.value) {
                delay(BEACON_INTERVAL_MS)
            } else {
                withTimeoutOrNull(IDLE_BEACON_INTERVAL_MS) { active.first { it } }
            }
        }
    }

    private fun broadcastAddresses(): Set<InetAddress> {
        val subnets = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { it.broadcast }
        return (subnets + InetAddress.getByName("255.255.255.255")).toSet()
    }

    // ---- answering ----

    private suspend fun answer(socket: Socket) {
        socket.use {
            try {
                socket.soTimeout = READ_TIMEOUT_MS
                val first = readFrame(socket)
                when (first.stringOrNull("t")) {
                    "pair" -> answerPairing(socket, first)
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
        val senderId = frame.stringOrNull("id")
        val peer = senderId?.let { paired.value[it] }
        if (peer == null) {
            writeFrame(socket, buildJsonObject { put("t", "err"); put("reason", Reason.NotPaired.name) })
            return
        }
        val request = Json.parseToJsonElement(open(peer.key, frame, "req|${peer.id}|$myId")) as? JsonObject
            ?: throw ConnectException(Reason.Failed, "request is not an object")
        val ts = request.longOrNull("ts") ?: 0L
        if (abs(System.currentTimeMillis() - ts) > MAX_CLOCK_SKEW_MS) throw ConnectException(Reason.Failed, "stale request")
        val body = request.objectOrNull("body") ?: throw ConnectException(Reason.Failed, "request has no body")
        writeFrame(socket, seal(peer.key, serveBody(peer, body).toString(), "res|$myId|${peer.id}"))
    }

    /** The handler's answer to [body], as the `{ok, body | reason}` the requester opens. */
    private suspend fun serveBody(peer: Paired, body: JsonObject): JsonObject = try {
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

    // ---- requesting ----

    override suspend fun request(peerId: String, message: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val peer = paired.value[peerId] ?: throw ConnectException(Reason.NotPaired, "not paired with $peerId")
        val target = seen.value[peerId]?.takeIf { it.online(System.currentTimeMillis()) }
        if (target == null) {
            if (!internet.value) throw ConnectException(Reason.Offline, "$peerId not seen")
            return@withContext relayRequest(peer, message)
        }
        try {
            lanRequest(peer, target, message)
        } catch (e: ConnectException) {
            if (e.reason != Reason.Offline || !internet.value) throw e
            log?.log(Logger.Level.INFO, "connect: the network path failed; trying the relay", e)
            relayRequest(peer, message)
        }
    }

    private suspend fun lanRequest(peer: Paired, target: Seen, message: JsonObject): JsonObject {
        val peerId = peer.id
        val myId = myId()
        val plain = buildJsonObject { put("ts", System.currentTimeMillis()); put("body", message) }.toString()
        val reply = try {
            connect(target).use { socket ->
                writeFrame(socket, JsonObject(seal(peer.key, plain, "req|$myId|$peerId") + ("id" to kotlinx.serialization.json.JsonPrimitive(myId))))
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

    private fun connect(target: Seen): Socket = Socket().apply {
        connect(InetSocketAddress(target.address, target.port), CONNECT_TIMEOUT_MS)
        soTimeout = READ_TIMEOUT_MS
    }

    // ---- pairing ----

    override suspend fun pair(peerId: String) = withContext(Dispatchers.IO) {
        val target = seen.value[peerId] ?: throw ConnectException(Reason.Offline, "$peerId not seen")
        val socket = try {
            connect(target)
        } catch (e: IOException) {
            throw ConnectException(Reason.Offline, "pairing with $peerId: no connection", e)
        }
        socket.use { runPairing(SocketLink(it), theirHello = null) }
        Unit
    }

    override suspend fun newQrInvite(): String? {
        if (!enabled.value) return null
        val port = withTimeoutOrNull(QR_PORT_WAIT_MS) {
            while (tcpPort == 0) delay(100)
            tcpPort
        } ?: return null
        val addresses = withContext(Dispatchers.IO) { lanAddresses() }
        if (addresses.isEmpty()) return null
        val token = ByteArray(QR_TOKEN_BYTES).also(random::nextBytes)
        qrToken = token
        return listOf(QR_PREFIX + PROTOCOL, myId(), port.toString(), addresses.joinToString(","), b64(token)).joinToString("|")
    }

    override suspend fun pairWithQr(invite: String): String = withContext(Dispatchers.IO) {
        val parts = invite.trim().split('|')
        if (parts.size != 5 || parts[0] != QR_PREFIX + PROTOCOL) throw ConnectException(Reason.Failed, "not a Sonora pairing code")
        val peerId = parts[1].takeIf(ID_PATTERN::matches) ?: throw ConnectException(Reason.Failed, "bad id in the pairing code")
        val port = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: throw ConnectException(Reason.Failed, "bad port in the pairing code")
        val token = unb64(parts[4]).takeIf { it.size == QR_TOKEN_BYTES } ?: throw ConnectException(Reason.Failed, "bad token in the pairing code")
        val targets = listOfNotNull(seen.value[peerId]?.let { it.address to it.port }) +
            parts[3].split(',').filter { it.isNotBlank() }.mapNotNull { host ->
                try {
                    InetAddress.getByName(host) to port
                } catch (e: IOException) {
                    log?.log(Logger.Level.INFO, "connect: unusable address in a pairing code", e)
                    null
                }
            }
        var lastError: IOException? = null
        for ((address, p) in targets) {
            val socket = try {
                Socket().apply {
                    connect(InetSocketAddress(address, p), CONNECT_TIMEOUT_MS)
                    soTimeout = READ_TIMEOUT_MS
                }
            } catch (e: IOException) {
                lastError = e
                continue
            }
            val id = try {
                socket.use { runPairing(SocketLink(it), theirHello = null, qr = token) }
            } catch (e: IOException) {
                throw ConnectException(Reason.Refused, "pairing by QR: the other device closed it", e)
            }
            if (id != peerId) throw ConnectException(Reason.Failed, "the code's device answered with another id")
            val name = paired.value[id]?.name.orEmpty()
            seen.update { it + (id to Seen(name, address, p, System.currentTimeMillis())) }
            return@withContext id
        }
        throw ConnectException(Reason.Offline, "no address in the pairing code answered", lastError)
    }

    private fun lanAddresses(): List<String> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is java.net.Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
        .sortedByDescending { it.isSiteLocalAddress }
        .map { it.hostAddress }
        .distinct()
        .take(QR_MAX_ADDRESSES)

    private fun qrProof(token: ByteArray, key: ByteArray, deviceId: String): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(token, "HmacSHA256")) }.doFinal(key + QR_LABEL.toByteArray() + deviceId.toByteArray())

    override fun confirmPairing() {
        pairingState.update { it?.copy(confirmedHere = true) }
        pending?.decision?.complete(true)
    }

    override fun cancelPairing() {
        pending?.decision?.complete(false)
    }

    private suspend fun answerPairing(socket: Socket, hello: JsonObject) {
        if (pending != null) {
            writeFrame(socket, buildJsonObject { put("t", "confirm"); put("ok", false) })
            return
        }
        runPairing(SocketLink(socket), hello)
    }

    /**
     * Both sides: swap keys, show the code, then swap the users' verdicts. [theirHello] is set on the answering side.
     * With a scanned QR's [qr] token, or a hello naming this device's open QR invite, each side proves it knows the
     * token instead of the users comparing emoji. Returns the other device's id.
     */
    private suspend fun runPairing(link: PairLink, theirHello: JsonObject?, qr: ByteArray? = null): String {
        val myId = myId()
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()
        val myHello = buildJsonObject {
            put("t", "pair")
            put("v", PROTOCOL)
            put("id", myId)
            put("name", deviceName.value)
            put("pub", b64(keys.public.encoded))
            if (qr != null) put("qr", true)
        }
        link.send(myHello)
        val hello = theirHello ?: link.receive(READ_TIMEOUT_MS.toLong())
        if (hello.stringOrNull("t") == "confirm") throw ConnectException(Reason.Refused, "the other device is pairing already")
        val peerId = hello.stringOrNull("id")?.takeIf(ID_PATTERN::matches) ?: throw ConnectException(Reason.Failed, "bad pairing id")
        val peerName = hello.stringOrNull("name")?.take(NAME_MAX) ?: throw ConnectException(Reason.Failed, "bad pairing name")
        val theirKey = try {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(hello.stringOrNull("pub"))))
        } catch (e: java.security.GeneralSecurityException) {
            throw ConnectException(Reason.Failed, "bad pairing key", e)
        }
        val secret = KeyAgreement.getInstance("ECDH").apply { init(keys.private); doPhase(theirKey, true) }.generateSecret()
        val key = MessageDigest.getInstance("SHA-256").run {
            update(KDF_LABEL.toByteArray())
            update(secret)
            listOf(myId, peerId).sorted().forEach { update(it.toByteArray()) }
            digest()
        }

        val token = qr ?: if (hello.boolOrNull("qr") == true) qrToken ?: throw ConnectException(Reason.Refused, "no QR invite open") else null
        if (token != null) {
            if (qr == null) qrToken = null
            link.send(buildJsonObject { put("t", "proof"); put("mac", b64(qrProof(token, key, myId))) })
            val theirs = link.receive(READ_TIMEOUT_MS.toLong())
            val proven = theirs.stringOrNull("t") == "proof" && MessageDigest.isEqual(unb64(theirs.stringOrNull("mac")), qrProof(token, key, peerId))
            link.close()
            if (!proven) throw ConnectException(Reason.Refused, "pairing with $peerId: the QR proof does not match")
            paired.update { it + (peerId to Paired(peerId, peerName, key)) }
            savePaired()
            return peerId
        }

        val decision = CompletableDeferred<Boolean>()
        pending = PendingPairing(decision)
        pairingState.value = ConnectPairing(peerId, peerName, code(key), incoming = theirHello != null, confirmedHere = false)
        val remote = scope.async {
            try {
                link.receive(PAIRING_TIMEOUT_MS.toLong()).boolOrNull("ok") == true
            } catch (e: IOException) {
                log?.log(Logger.Level.INFO, "connect: the other device left the pairing", e)
                false
            }.also { ok -> if (!ok) decision.complete(false) }
        }
        try {
            val accepted = try {
                withTimeout(PAIRING_TIMEOUT_MS.toLong()) { decision.await() }
            } catch (e: TimeoutCancellationException) {
                false
            }
            link.send(buildJsonObject { put("t", "confirm"); put("ok", accepted) })
            if (!accepted || !remote.await()) throw ConnectException(Reason.Refused, "pairing with $peerId not confirmed")
            paired.update { it + (peerId to Paired(peerId, peerName, key)) }
            savePaired()
            return peerId
        } finally {
            pending = null
            pairingState.value = null
            link.close()
            remote.cancel()
        }
    }

    /** The emoji both screens show: six picks of 64 from the key, about 36 bits. */
    private fun code(key: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(SAS_LABEL.toByteArray())
        return (0 until SAS_LENGTH).joinToString(" ") { EMOJI[(mac[it].toInt() and 0xff) % EMOJI.size] }
    }

    /** The two pairing transports: a TCP socket on the network, or a link-code topic on the relay. */
    private interface PairLink {
        suspend fun send(frame: JsonObject)

        /** Throws [IOException] when nothing comes within [timeoutMs]. */
        suspend fun receive(timeoutMs: Long): JsonObject

        fun close()
    }

    private inner class SocketLink(private val socket: Socket) : PairLink {
        override suspend fun send(frame: JsonObject) = withContext(Dispatchers.IO) { writeFrame(socket, frame) }

        override suspend fun receive(timeoutMs: Long): JsonObject = withContext(Dispatchers.IO) {
            socket.soTimeout = timeoutMs.toInt()
            readFrame(socket)
        }

        override fun close() = socket.close()
    }

    // ---- the internet relay ----

    private suspend fun runRelay(plan: RelayPlan) {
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
                            plan.peers.forEach { peer -> scope.launch { relaySendQuietly(r, peer, myId, "h", newRid(), JsonObject(emptyMap())) } }
                        }
                    }
                    is RelayEvent.Message -> if (event.topic == plan.link) {
                        onLinkMessage(event.text)
                    } else {
                        byTopic[event.topic]?.let { peer -> scope.launch { onRelayMessage(r, peer, myId, event.text) } }
                    }
                }
            }
        } finally {
            if (relay === r) relay = null
            openTopics.value = emptySet()
        }
    }

    private suspend fun relayRequest(peer: Paired, message: JsonObject): JsonObject {
        val r = relay ?: throw ConnectException(Reason.Offline, "the relay is not connected")
        val rid = newRid()
        val answer = CompletableDeferred<JsonObject>()
        relayPending[rid] = answer
        try {
            val plain = buildJsonObject { put("ts", System.currentTimeMillis()); put("body", message) }
            relaySend(r, peer, myId(), "q", rid, plain)
            val response = withTimeoutOrNull(RELAY_TIMEOUT_MS) { answer.await() } ?: run {
                relayHeard.update { it - peer.id }
                throw ConnectException(Reason.Offline, "${peer.id} did not answer over the relay")
            }
            return outcome(peer.id, response)
        } finally {
            relayPending.remove(rid)
        }
    }

    /** Seals [plain] for [peer] and posts it to the peer's inbox topic, split to fit the relay's message size. */
    private suspend fun relaySend(r: NtfyRelay, peer: Paired, myId: String, kind: String, rid: String, plain: JsonObject) {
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
    private suspend fun relaySendQuietly(r: NtfyRelay, peer: Paired, myId: String, kind: String, rid: String, plain: JsonObject) {
        try {
            relaySend(r, peer, myId, kind, rid, plain)
        } catch (e: ConnectException) {
            log?.log(Logger.Level.INFO, "connect: a relay presence message failed", e)
        }
    }

    private suspend fun onRelayMessage(r: NtfyRelay, peer: Paired, myId: String, text: String) {
        try {
            val envelope = Json.parseToJsonElement(text) as? JsonObject ?: return
            if (envelope.stringOrNull("f") != peer.id) return
            val rid = envelope.stringOrNull("r")?.takeIf { it.length in 8..32 } ?: return
            val kind = envelope.stringOrNull("k") ?: return
            val count = envelope.intOrNull("n")?.takeIf { it in 1..RELAY_MAX_PARTS } ?: return
            val index = envelope.intOrNull("p")?.takeIf { it in 0 until count } ?: return
            val whole = synchronized(relayParts) {
                val id = "${peer.id}|$rid|$kind"
                if (id in relayDone) return
                val parts = relayParts.getOrPut(id) { arrayOfNulls(count) }
                if (parts.size != count) return
                parts[index] = envelope.stringOrNull("d") ?: return
                if (parts.any { it == null }) return
                relayParts.remove(id)
                relayDone += id
                if (relayDone.size > RELAY_DONE_MAX) relayDone.remove(relayDone.first())
                parts.joinToString("")
            }
            val plain = Json.parseToJsonElement(openCompressed(peer.key, whole, "relay|$kind|${peer.id}|$myId|$rid")) as? JsonObject ?: return
            relayHeard.update { it + (peer.id to System.currentTimeMillis()) }
            when (kind) {
                "q" -> {
                    val ts = plain.longOrNull("ts") ?: 0L
                    if (abs(System.currentTimeMillis() - ts) > MAX_CLOCK_SKEW_MS) throw ConnectException(Reason.Failed, "stale relay request")
                    val body = plain.objectOrNull("body") ?: throw ConnectException(Reason.Failed, "relay request has no body")
                    relaySend(r, peer, myId, "a", rid, serveBody(peer, body))
                }
                "a" -> relayPending[rid]?.complete(plain)
                "h" -> {
                    val now = System.currentTimeMillis()
                    if (now - (lastHere[peer.id] ?: 0L) > HERE_EVERY_MS) {
                        lastHere[peer.id] = now
                        relaySendQuietly(r, peer, myId, "e", newRid(), JsonObject(emptyMap()))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "connect: a relay message could not be handled", e)
        }
    }

    // ---- pairing by link code ----

    override fun newLinkCode(): String {
        val chars = (0 until LINK_LENGTH).map { LINK_ALPHABET[random.nextInt(LINK_ALPHABET.length)] }.joinToString("")
        return chars.chunked(4).joinToString("-")
    }

    override suspend fun pairWithCode(code: String, showing: Boolean) {
        if (!internet.value) throw ConnectException(Reason.Offline, "internet linking is off")
        val normalized = code.uppercase().filter { it in LINK_ALPHABET }
        if (normalized.length != LINK_LENGTH) throw ConnectException(Reason.Refused, "a link code has $LINK_LENGTH characters")
        val topic = "sonora-link-" + hex(MessageDigest.getInstance("SHA-256").digest("sonora-link|$normalized".toByteArray())).take(24)
        while (linkInbox.tryReceive().isSuccess) Unit
        linkTopic.value = topic
        try {
            withTimeoutOrNull(RELAY_TIMEOUT_MS) { openTopics.first { topic in it } }
                ?: throw ConnectException(Reason.Offline, "the relay did not open the link topic")
            val r = relay ?: throw ConnectException(Reason.Offline, "the relay is not connected")
            val link = RelayLink(r, topic, newRid())
            if (showing) {
                val hello = try {
                    link.receive(LINK_WAIT_MS)
                } catch (e: IOException) {
                    throw ConnectException(Reason.Refused, "nobody entered the link code", e)
                }
                if (pending != null) throw ConnectException(Reason.Busy, "already pairing")
                runPairing(link, hello)
            } else {
                runPairing(link, theirHello = null)
            }
        } catch (e: IOException) {
            throw ConnectException(Reason.Offline, "pairing over the relay failed", e)
        } finally {
            linkTopic.value = null
        }
    }

    // ---- listening rooms ----

    override fun room(code: String): RoomLink {
        val normalized = code.uppercase().filter { it in LINK_ALPHABET }
        if (normalized.length != LINK_LENGTH) throw ConnectException(Reason.Refused, "a room code has $LINK_LENGTH characters")
        val sha = MessageDigest.getInstance("SHA-256")
        val topic = "sonora-room-" + hex(sha.digest("sonora-room|$normalized".toByteArray())).take(24)
        val key = sha.digest("sonora-room-key|$normalized".toByteArray())
        return RelayRoom(NtfyRelay(relayServer.value, log), topic, key, newRid())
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

    private fun onLinkMessage(text: String) {
        val frame = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            log?.log(Logger.Level.INFO, "connect: an unreadable link message", e)
            null
        } ?: return
        linkInbox.trySend(frame)
    }

    /** Both devices subscribe to the link topic and so also get their own frames back; [nonce] tells them apart. */
    private inner class RelayLink(private val r: NtfyRelay, private val topic: String, private val nonce: String) : PairLink {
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

    private fun inboxTopic(key: ByteArray, deviceId: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal("relay-inbox|$deviceId".toByteArray())
        return "sonora-" + hex(mac).take(32)
    }

    private fun newRid(): String = hex(ByteArray(8).also(random::nextBytes))

    private fun sealCompressed(key: ByteArray, plain: String, aad: String): String {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val compressed = try {
            deflater.setInput(plain.toByteArray(Charsets.UTF_8))
            deflater.finish()
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            out.toByteArray()
        } finally {
            deflater.end()
        }
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad.toByteArray())
        }
        return b64(iv + cipher.doFinal(compressed))
    }

    private fun openCompressed(key: ByteArray, sealed: String, aad: String): String {
        val bytes = unb64(sealed)
        if (bytes.size <= IV_BYTES) throw ConnectException(Reason.Failed, "relay message too short")
        val compressed = try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
                updateAAD(aad.toByteArray())
            }.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        } catch (e: java.security.GeneralSecurityException) {
            throw ConnectException(Reason.Failed, "relay message does not open", e)
        }
        val inflater = Inflater()
        try {
            inflater.setInput(compressed)
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw ConnectException(Reason.Failed, "truncated relay message")
                out.write(buffer, 0, n)
                if (out.size() > FRAME_MAX) throw ConnectException(Reason.Failed, "relay message too large")
            }
            return String(out.toByteArray(), Charsets.UTF_8)
        } finally {
            inflater.end()
        }
    }

    // ---- sealing ----

    private fun seal(key: ByteArray, plain: String, aad: String): JsonObject {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad.toByteArray())
        }
        return buildJsonObject {
            put("t", "msg")
            put("iv", b64(iv))
            put("data", b64(cipher.doFinal(plain.toByteArray(Charsets.UTF_8))))
        }
    }

    private fun open(key: ByteArray, frame: JsonObject, aad: String): String = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, unb64(frame.stringOrNull("iv"))))
            updateAAD(aad.toByteArray())
        }
        String(cipher.doFinal(unb64(frame.stringOrNull("data"))), Charsets.UTF_8)
    } catch (e: java.security.GeneralSecurityException) {
        throw ConnectException(Reason.Failed, "frame does not open", e)
    }

    // ---- framing and storage ----

    private fun writeFrame(socket: Socket, frame: JsonObject) {
        val bytes = frame.toString().toByteArray(Charsets.UTF_8)
        DataOutputStream(socket.getOutputStream()).apply {
            writeInt(bytes.size)
            write(bytes)
            flush()
        }
    }

    private fun readFrame(socket: Socket): JsonObject {
        val input = DataInputStream(socket.getInputStream())
        val size = input.readInt()
        if (size !in 1..FRAME_MAX) throw IOException("frame of $size bytes")
        val bytes = ByteArray(size).also(input::readFully)
        return try {
            Json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: throw IOException("frame is not a JSON object")
    }

    private fun loadPaired(): Map<String, Paired> {
        val raw = settings.string(PEERS, "").value.ifEmpty { return emptyMap() }
        val list = Json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonArray ?: return emptyMap()
        return list.filterIsInstance<JsonObject>().mapNotNull { o ->
            val id = o.stringOrNull("id") ?: return@mapNotNull null
            val key = o.stringOrNull("key")?.let(::unb64)?.takeIf { it.size == KEY_BYTES } ?: return@mapNotNull null
            Paired(id, o.stringOrNull("name") ?: id, key)
        }.associateBy { it.id }
    }

    private suspend fun savePaired() {
        val json = buildJsonArray {
            paired.value.values.forEach { p ->
                addJsonObject {
                    put("id", p.id)
                    put("name", p.name)
                    put("key", b64(p.key))
                }
            }
        }
        settings.putString(PEERS, json.toString())
    }

    private companion object {
        const val APP = "sonora"
        const val PROTOCOL = 1
        const val ENABLED = "connect.enabled"
        const val NAME = "connect.name"
        const val ID = "connect.id"
        const val PEERS = "connect.peers"
        const val BEACON_PORT = 45819

        /** The TCP port links are taken on, fixed so a firewall rule can let them in; any free one when it is taken. */
        const val LINK_PORT = 45819
        const val BEACON_INTERVAL_MS = 4_000L
        const val IDLE_BEACON_INTERVAL_MS = 60_000L
        const val BEACON_MAX = 1024
        const val PEER_ONLINE_MS = 13_000L
        const val PEER_TICK_MS = 3_000L
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 20_000
        const val PAIRING_TIMEOUT_MS = 120_000
        const val MAX_CLOCK_SKEW_MS = 300_000L
        const val FRAME_MAX = 4 * 1024 * 1024
        const val NAME_MAX = 40
        const val ID_BYTES = 12
        const val KEY_BYTES = 32
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val SAS_LENGTH = 6
        const val KDF_LABEL = "sonora-connect-v1"
        const val SAS_LABEL = "sonora-connect-sas"
        val ID_PATTERN = Regex("[0-9a-f]{24}")
        const val INTERNET = "connect.internet"
        const val RELAY = "connect.relay"
        const val RELAY_ONLINE_MS = 10 * 60_000L
        const val RELAY_TIMEOUT_MS = 20_000L
        const val RELAY_CHUNK = 3_000
        const val LINK_WAIT_MS = 10 * 60_000L
        const val LINK_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val LINK_LENGTH = 8
        const val RELAY_MAX_PARTS = 24
        const val RELAY_DONE_MAX = 500
        const val HERE_EVERY_MS = 60_000L
        const val QR_PREFIX = "sonora-pair:"
        const val QR_LABEL = "sonora-connect-qr"
        const val QR_TOKEN_BYTES = 16
        const val QR_PORT_WAIT_MS = 5_000L
        const val QR_MAX_ADDRESSES = 4

        val EMOJI = listOf(
            "🐶", "🐱", "🦁", "🐎", "🦄", "🐷", "🐘", "🐰", "🐼", "🐓", "🐧", "🐢", "🐟", "🐙", "🦋", "🌷",
            "🌳", "🌵", "🍄", "🌏", "🌙", "☁️", "🔥", "🍌", "🍎", "🍓", "🌽", "🍕", "🎂", "❤️", "😀", "🤖",
            "🎩", "👓", "🔧", "🎅", "👍", "☂️", "⌛", "⏰", "🎁", "💡", "📕", "✏️", "📎", "✂️", "🔒", "🔑",
            "🔨", "☎️", "🏁", "🚂", "🚲", "✈️", "🚀", "🏆", "⚽", "🎸", "🎺", "🔔", "⚓", "🎧", "📁", "📌",
        )

        fun b64(bytes: ByteArray): String = Base64.encode(bytes)

        fun unb64(text: String?): ByteArray = try {
            Base64.decode(text ?: "")
        } catch (e: IllegalArgumentException) {
            throw ConnectException(Reason.Failed, "bad base64", e)
        }

        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
