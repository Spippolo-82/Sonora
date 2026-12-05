package io.ymusic.android.connect

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.connect.ConnectException
import io.ymusic.ui.connect.ConnectException.Reason
import io.ymusic.ui.connect.ConnectPairing
import io.ymusic.ui.connect.ConnectPeer
import io.ymusic.ui.connect.ConnectTransport
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Connect over the local network. Each device announces itself with a UDP broadcast beacon and answers on a TCP
 * port. Pairing agrees an ECDH (P-256) key that both users check as a row of emoji; after that every request and
 * answer is AES-GCM sealed with it, one TCP connection per request.
 */
class LanConnect(context: Context, private val settings: SettingsStore, logger: Logger?) : ConnectTransport {
    private val log = logger?.fork("connect")
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()

    private data class Paired(val id: String, val name: String, val key: ByteArray)

    private data class Seen(val name: String, val address: InetAddress, val port: Int, val atMs: Long)

    private class PendingPairing(val decision: CompletableDeferred<Boolean>)

    override val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, false)

    override val deviceName: StateFlow<String> = settings.string(NAME, Build.MODEL ?: "Android")

    private val paired = MutableStateFlow(loadPaired())
    private val seen = MutableStateFlow<Map<String, Seen>>(emptyMap())
    private val ticks = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(PEER_TICK_MS)
        }
    }

    override val peers: StateFlow<List<ConnectPeer>> = combine(paired, seen, ticks) { paired, seen, now ->
        val online = seen.filterValues { now - it.atMs < PEER_ONLINE_MS }
        paired.values.map { ConnectPeer(it.id, it.name, paired = true, online = it.id in online) }.sortedBy { it.name.lowercase() } +
            online.filterKeys { it !in paired }.map { (id, s) -> ConnectPeer(id, s.name, paired = false, online = true) }.sortedBy { it.name.lowercase() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val pairingState = MutableStateFlow<ConnectPairing?>(null)
    override val pairing: StateFlow<ConnectPairing?> = pairingState

    @Volatile private var pending: PendingPairing? = null

    @Volatile private var handler: (suspend (String, JsonObject) -> JsonObject)? = null

    init {
        scope.launch {
            enabled.collectLatest { on -> if (on) runNetwork() }
        }
    }

    override suspend fun setEnabled(on: Boolean) {
        settings.putBoolean(ENABLED, on)
    }

    override suspend fun setDeviceName(name: String) {
        settings.putString(NAME, name.trim().take(NAME_MAX).ifEmpty { Build.MODEL ?: "Android" })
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
        val server = ServerSocket()
        val udp = DatagramSocket(null)
        val lock = wifi.createMulticastLock("sonora-connect").apply { setReferenceCounted(false) }
        val loops = scope.launch {
            try {
                server.bind(InetSocketAddress(0))
                udp.reuseAddress = true
                udp.broadcast = true
                udp.bind(InetSocketAddress(BEACON_PORT))
            } catch (e: IOException) {
                log?.log(Logger.Level.WARN, "connect: could not open its sockets", e)
                return@launch
            }
            lock.acquire()
            launch { acceptLoop(server) }
            launch { listenLoop(udp, myId) }
            launch { beaconLoop(udp, myId, server.localPort) }
        }
        try {
            awaitCancellation()
        } finally {
            loops.cancel()
            server.close()
            udp.close()
            if (lock.isHeld) lock.release()
            seen.value = emptyMap()
        }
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
            seen.update { it + (id to Seen(name, packet.address, port, System.currentTimeMillis())) }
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
            delay(BEACON_INTERVAL_MS)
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
        val response = try {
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
        writeFrame(socket, seal(peer.key, response.toString(), "res|$myId|${peer.id}"))
    }

    // ---- requesting ----

    override suspend fun request(peerId: String, message: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val peer = paired.value[peerId] ?: throw ConnectException(Reason.NotPaired, "not paired with $peerId")
        val target = seen.value[peerId] ?: throw ConnectException(Reason.Offline, "$peerId not seen")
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
        if (response.boolOrNull("ok") != true) throw ConnectException(reason(response.stringOrNull("reason")), "$peerId answered ${response.stringOrNull("reason")}")
        response.objectOrNull("body") ?: JsonObject(emptyMap())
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
        socket.use { runPairing(it, theirHello = null) }
    }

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
        runPairing(socket, hello)
    }

    /** Both sides: swap keys, show the code, then swap the users' verdicts. [theirHello] is set on the answering side. */
    private suspend fun runPairing(socket: Socket, theirHello: JsonObject?) {
        val myId = myId()
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()
        val myHello = buildJsonObject {
            put("t", "pair")
            put("v", PROTOCOL)
            put("id", myId)
            put("name", deviceName.value)
            put("pub", b64(keys.public.encoded))
        }
        val hello = if (theirHello == null) {
            writeFrame(socket, myHello)
            readFrame(socket)
        } else {
            writeFrame(socket, myHello)
            theirHello
        }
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

        val decision = CompletableDeferred<Boolean>()
        pending = PendingPairing(decision)
        pairingState.value = ConnectPairing(peerId, peerName, code(key), incoming = theirHello != null, confirmedHere = false)
        socket.soTimeout = PAIRING_TIMEOUT_MS
        val remote = scope.async {
            try {
                readFrame(socket).boolOrNull("ok") == true
            } catch (e: IOException) {
                false
            }.also { ok -> if (!ok) decision.complete(false) }
        }
        try {
            val accepted = try {
                withTimeout(PAIRING_TIMEOUT_MS.toLong()) { decision.await() }
            } catch (e: TimeoutCancellationException) {
                false
            }
            writeFrame(socket, buildJsonObject { put("t", "confirm"); put("ok", accepted) })
            if (!accepted || !remote.await()) throw ConnectException(Reason.Refused, "pairing with $peerId not confirmed")
            paired.update { it + (peerId to Paired(peerId, peerName, key)) }
            savePaired()
        } finally {
            pending = null
            pairingState.value = null
            socket.close()
            remote.cancel()
        }
    }

    /** The emoji both screens show: six picks of 64 from the key, about 36 bits. */
    private fun code(key: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(SAS_LABEL.toByteArray())
        return (0 until SAS_LENGTH).joinToString(" ") { EMOJI[(mac[it].toInt() and 0xff) % EMOJI.size] }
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
        const val BEACON_INTERVAL_MS = 4_000L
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

        val EMOJI = listOf(
            "🐶", "🐱", "🦁", "🐎", "🦄", "🐷", "🐘", "🐰", "🐼", "🐓", "🐧", "🐢", "🐟", "🐙", "🦋", "🌷",
            "🌳", "🌵", "🍄", "🌏", "🌙", "☁️", "🔥", "🍌", "🍎", "🍓", "🌽", "🍕", "🎂", "❤️", "😀", "🤖",
            "🎩", "👓", "🔧", "🎅", "👍", "☂️", "⌛", "⏰", "🎁", "💡", "📕", "✏️", "📎", "✂️", "🔒", "🔑",
            "🔨", "☎️", "🏁", "🚂", "🚲", "✈️", "🚀", "🏆", "⚽", "🎸", "🎺", "🔔", "⚓", "🎧", "📁", "📌",
        )

        fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

        fun unb64(text: String?): ByteArray = try {
            Base64.decode(text ?: "", Base64.NO_WRAP)
        } catch (e: IllegalArgumentException) {
            throw ConnectException(Reason.Failed, "bad base64", e)
        }

        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
