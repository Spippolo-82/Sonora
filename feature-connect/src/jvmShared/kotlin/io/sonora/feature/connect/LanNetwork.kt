package io.sonora.feature.connect

import io.sonora.core.spi.DeviceKind
import io.sonora.feature.connect.BeaconProof.prove
import io.sonora.feature.connect.BeaconProof.proven
import io.sonora.feature.connect.ConnectWire.APP
import io.sonora.feature.connect.ConnectWire.BEACON_INTERVAL_MS
import io.sonora.feature.connect.ConnectWire.BEACON_MAX
import io.sonora.feature.connect.ConnectWire.BEACON_MAX_ADDRESSES
import io.sonora.feature.connect.ConnectWire.BEACON_PORT
import io.sonora.feature.connect.ConnectWire.CONNECT_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.IDLE_BEACON_INTERVAL_MS
import io.sonora.feature.connect.ConnectWire.ID_PATTERN
import io.sonora.feature.connect.ConnectWire.LINK_PORT
import io.sonora.feature.connect.ConnectWire.NAME_MAX
import io.sonora.feature.connect.ConnectWire.PEER_ONLINE_MS
import io.sonora.feature.connect.ConnectWire.PROTOCOL
import io.sonora.feature.connect.ConnectWire.QR_MAX_ADDRESSES
import io.sonora.feature.connect.ConnectWire.READ_TIMEOUT_MS
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/**
 * [onlineMs]: how long the peer counts as online after this beacon, from the interval it announced. [provenTs]: the
 * time its sender put in it, when the beacon was proven with the pairing key. [version]: the protocol it speaks.
 */
internal data class Seen(
    val name: String,
    val address: InetAddress,
    val port: Int,
    val atMs: Long,
    val onlineMs: Long = PEER_ONLINE_MS,
    val provenTs: Long = 0,
    val version: Int = PROTOCOL,
    val kind: DeviceKind = DeviceKind.Unknown,
) {
    fun online(now: Long) = now - atMs < onlineMs
}

/**
 * Connect's side on the local network: each device announces itself with a UDP broadcast beacon and takes links on
 * a TCP port, whose connections go to [onSocket]. [active] slows the beacons down while false; [onLocalNetwork]
 * hears whether the network side runs. A device of [book] is found only where a beacon proven with its pairing key
 * says, once it has sent one.
 */
internal class LanNetwork(
    private val scope: CoroutineScope,
    private val log: Logger?,
    private val deviceName: StateFlow<String>,
    private val deviceKind: DeviceKind,
    private val active: StateFlow<Boolean>,
    private val book: PairedBook,
    private val onLocalNetwork: (Boolean) -> Unit,
    private val onSocket: suspend (Socket) -> Unit,
) {
    val seen = MutableStateFlow<Map<String, Seen>>(emptyMap())

    @Volatile var tcpPort = 0
        private set

    /** Runs the network side until cancelled. */
    suspend fun run(myId: String) {
        var opened: ServerSocket? = null
        var beacons: DatagramSocket? = null
        val loops = scope.launch {
            val server = try {
                linkSocket().also { opened = it }
            } catch (e: IOException) {
                log?.log(Logger.Level.WARN, "connect: could not open its sockets", e)
                return@launch
            }
            val udp = try {
                DatagramSocket(null).also { beacons = it }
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
            opened?.close()
            beacons?.close()
            onLocalNetwork(false)
            seen.value = emptyMap()
        }
    }

    fun connect(target: Seen): Socket = Socket().apply {
        connect(InetSocketAddress(target.address, target.port), CONNECT_TIMEOUT_MS)
        soTimeout = READ_TIMEOUT_MS
    }

    fun lanAddresses(): List<String> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is java.net.Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
        .sortedByDescending { it.isSiteLocalAddress }
        .map { it.hostAddress }
        .distinct()
        .take(QR_MAX_ADDRESSES)

    private fun linkSocket(): ServerSocket = try {
        ServerSocket(LINK_PORT)
    } catch (e: IOException) {
        log?.log(Logger.Level.INFO, "connect: port $LINK_PORT is taken, using any free one", e)
        ServerSocket(0)
    }

    private suspend fun acceptLoop(server: ServerSocket) {
        val links = Semaphore(MAX_LINKS)
        while (scope.isActive) {
            val socket = try {
                server.accept()
            } catch (e: IOException) {
                if (server.isClosed) return
                log?.log(Logger.Level.WARN, "connect: taking a link failed", e)
                delay(ACCEPT_RETRY_MS)
                continue
            }
            if (!links.tryAcquire()) {
                log?.log(Logger.Level.INFO, "connect: too many links at once, one refused")
                socket.closeQuietly()
                continue
            }
            scope.launch {
                try {
                    onSocket(socket)
                } finally {
                    links.release()
                }
            }
        }
    }

    private fun Socket.closeQuietly() {
        try {
            close()
        } catch (e: IOException) {
            log?.log(Logger.Level.DEBUG, "connect: closing a refused link failed", e)
        }
    }

    private suspend fun listenLoop(udp: DatagramSocket, myId: String) {
        val buffer = ByteArray(BEACON_MAX)
        while (!udp.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                udp.receive(packet)
            } catch (e: IOException) {
                if (udp.isClosed) return
                log?.log(Logger.Level.WARN, "connect: hearing beacons failed", e)
                delay(ACCEPT_RETRY_MS)
                continue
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
            val now = System.currentTimeMillis()
            val peer = book.paired.value[id]
            val provenTs = peer?.let { proven(beacon, it, port, packet.address, now) }
            if (peer != null && provenTs == null && peer.signsBeacons) continue
            if (provenTs != null && provenTs < (seen.value[id]?.provenTs ?: 0)) continue
            if (peer != null && provenTs != null && !peer.signsBeacons) book.signsBeacons(id)
            val version = beacon.intOrNull("v") ?: 1
            val kind = deviceKind(beacon.stringOrNull("kind"))
            if (peer != null && kind != DeviceKind.Unknown && kind != peer.kind) book.kind(id, kind)
            val before = seen.getAndUpdate { known ->
                val kept = if (known.size < MAX_SEEN || id in known) known else known - known.minBy { it.value.atMs }.key
                kept + (id to Seen(name, packet.address, port, now, onlineMs, provenTs ?: 0, version, kind))
            }
            if (id !in before) log?.log(Logger.Level.INFO, "connect: a device is beaconing on the local network")
        }
    }

    private suspend fun beaconLoop(udp: DatagramSocket, myId: String, port: Int) {
        var warned = false
        var round = 0
        while (!udp.isClosed) {
            val every = if (active.value) BEACON_INTERVAL_MS else IDLE_BEACON_INTERVAL_MS
            val peers = book.paired.value.values
            val now = System.currentTimeMillis()
            for ((target, sources) in broadcastTargets()) {
                val payload = buildJsonObject {
                    put("app", APP)
                    put("v", PROTOCOL)
                    put("id", myId)
                    put("name", deviceName.value)
                    if (deviceKind != DeviceKind.Unknown) put("kind", deviceKind.wire())
                    put("port", port)
                    put("every", every)
                    prove(peers, myId, port, every, sources, now, round)
                }.toString().toByteArray(Charsets.UTF_8)
                try {
                    udp.send(DatagramPacket(payload, payload.size, target, BEACON_PORT))
                } catch (e: IOException) {
                    if (udp.isClosed) return
                    // One warning per network session: an interface without broadcast fails every beacon.
                    if (!warned) log?.log(Logger.Level.WARN, "connect: beacon to $target failed", e)
                    warned = true
                }
            }
            round++
            if (active.value) {
                delay(BEACON_INTERVAL_MS)
            } else {
                withTimeoutOrNull(IDLE_BEACON_INTERVAL_MS) { active.first { it } }
            }
        }
    }

    /** Each broadcast address with the addresses its beacon can leave from: the subnet's own, any of them for the limited one. */
    private fun broadcastTargets(): Map<InetAddress, List<String>> {
        val own = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses }
            .filter { it.address is java.net.Inet4Address }
        val subnets = own.filter { it.broadcast != null }.groupBy({ it.broadcast }, { it.address.hostAddress })
        val all = own.sortedByDescending { it.address.isSiteLocalAddress }.map { it.address.hostAddress }.distinct().take(BEACON_MAX_ADDRESSES)
        return subnets.mapValues { it.value.take(BEACON_MAX_ADDRESSES) } + (InetAddress.getByName("255.255.255.255") to all)
    }

    private companion object {
        const val MAX_LINKS = 8
        const val MAX_SEEN = 128
        const val ACCEPT_RETRY_MS = 1_000L
    }
}
