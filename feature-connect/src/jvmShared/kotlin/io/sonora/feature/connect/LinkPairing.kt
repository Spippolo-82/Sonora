package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.core.spi.RoomLink
import io.sonora.feature.connect.ConnectWire.CONNECT_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.ID_PATTERN
import io.sonora.feature.connect.ConnectWire.LINK_ALPHABET
import io.sonora.feature.connect.ConnectWire.LINK_LENGTH
import io.sonora.feature.connect.ConnectWire.LINK_WAIT_MS
import io.sonora.feature.connect.ConnectWire.PROTOCOL
import io.sonora.feature.connect.ConnectWire.QR_PORT_WAIT_MS
import io.sonora.feature.connect.ConnectWire.QR_PREFIX
import io.sonora.feature.connect.ConnectWire.QR_TOKEN_BYTES
import io.sonora.feature.connect.ConnectWire.READ_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.b64
import io.sonora.feature.connect.ConnectWire.hex
import io.sonora.feature.connect.ConnectWire.unb64
import kmpcommon.log.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest

/** The ways to start a pairing: a device seen on the network, a scanned QR invite, a link code over the relay. */
internal class LinkPairing(
    private val log: Logger?,
    private val lan: LanNetwork,
    private val pairings: Pairing,
    private val relay: RelayChannel,
    private val paired: StateFlow<Map<String, PairedDevice>>,
    private val myId: suspend () -> String,
) {
    suspend fun pair(peerId: String) = withContext(Dispatchers.IO) {
        val target = lan.seen.value[peerId] ?: throw ConnectException(Reason.Offline, "$peerId not seen")
        val socket = try {
            lan.connect(target)
        } catch (e: IOException) {
            throw ConnectException(Reason.Offline, "pairing with $peerId: no connection", e)
        }
        try {
            socket.use { pairings.run(SocketLink(it), theirHello = null) }
        } catch (e: IOException) {
            throw ConnectException(Reason.Refused, "pairing with $peerId: the other device closed it", e)
        }
        Unit
    }

    suspend fun newQrInvite(): String? {
        val port = withTimeoutOrNull(QR_PORT_WAIT_MS) {
            while (lan.tcpPort == 0) delay(100)
            lan.tcpPort
        } ?: return null
        val addresses = withContext(Dispatchers.IO) { lan.lanAddresses() }
        if (addresses.isEmpty()) return null
        val token = ByteArray(QR_TOKEN_BYTES).also(ConnectCrypto.random::nextBytes)
        pairings.openQrInvite(token)
        return listOf(QR_PREFIX + PROTOCOL, myId(), port.toString(), addresses.joinToString(","), b64(token)).joinToString("|")
    }

    suspend fun pairWithQr(invite: String): String = withContext(Dispatchers.IO) {
        val parts = invite.trim().split('|')
        val version = parts[0].removePrefix(QR_PREFIX).toIntOrNull()?.takeIf { parts[0].startsWith(QR_PREFIX) }
        if (parts.size != 5 || version == null || version > PROTOCOL) throw ConnectException(Reason.Failed, "not a Sonora pairing code")
        if (version < PROTOCOL) throw ConnectException(Reason.Outdated, "a pairing code of the old protocol")
        val peerId = parts[1].takeIf(ID_PATTERN::matches) ?: throw ConnectException(Reason.Failed, "bad id in the pairing code")
        val port = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: throw ConnectException(Reason.Failed, "bad port in the pairing code")
        val token = unb64(parts[4]).takeIf { it.size == QR_TOKEN_BYTES } ?: throw ConnectException(Reason.Failed, "bad token in the pairing code")
        val targets = listOfNotNull(lan.seen.value[peerId]?.let { it.address to it.port }) +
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
                socket.use { pairings.run(SocketLink(it), theirHello = null, qr = token) }
            } catch (e: IOException) {
                throw ConnectException(Reason.Refused, "pairing by QR: the other device closed it", e)
            }
            if (id != peerId) throw ConnectException(Reason.Failed, "the code's device answered with another id")
            val name = paired.value[id]?.name.orEmpty()
            lan.seen.update { it + (id to Seen(name, address, p, System.currentTimeMillis())) }
            return@withContext id
        }
        throw ConnectException(Reason.Offline, "no address in the pairing code answered", lastError)
    }

    fun newLinkCode(): String {
        val chars = (0 until LINK_LENGTH).map { LINK_ALPHABET[ConnectCrypto.random.nextInt(LINK_ALPHABET.length)] }.joinToString("")
        return chars.chunked(4).joinToString("-")
    }

    suspend fun pairWithCode(code: String, showing: Boolean) {
        val normalized = code.uppercase().filter { it in LINK_ALPHABET }
        if (normalized.length != LINK_LENGTH) throw ConnectException(Reason.Refused, "a link code has $LINK_LENGTH characters")
        val topic = "sonora-link-" + hex(MessageDigest.getInstance("SHA-256").digest("sonora-link|$normalized".toByteArray())).take(24)
        try {
            val link = relay.openLink(topic)
            if (showing) {
                val hello = try {
                    link.receive(LINK_WAIT_MS)
                } catch (e: IOException) {
                    throw ConnectException(Reason.Refused, "nobody entered the link code", e)
                }
                if (pairings.busy) throw ConnectException(Reason.Busy, "already pairing")
                pairings.run(link, hello)
            } else {
                pairings.run(link, theirHello = null)
            }
        } catch (e: IOException) {
            throw ConnectException(Reason.Offline, "pairing over the relay failed", e)
        } finally {
            relay.linkTopic.value = null
        }
    }

    fun room(code: String, server: String): RoomLink {
        val normalized = code.uppercase().filter { it in LINK_ALPHABET }
        if (normalized.length != LINK_LENGTH) throw ConnectException(Reason.Refused, "a room code has $LINK_LENGTH characters")
        val sha = MessageDigest.getInstance("SHA-256")
        val topic = "sonora-room-" + hex(sha.digest("sonora-room|$normalized".toByteArray())).take(24)
        val key = sha.digest("sonora-room-key|$normalized".toByteArray())
        return relay.room(server, topic, key)
    }
}
