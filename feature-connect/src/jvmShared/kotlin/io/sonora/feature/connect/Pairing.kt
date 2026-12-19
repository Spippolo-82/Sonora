package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.feature.connect.ConnectCrypto.qrProof
import io.sonora.feature.connect.ConnectCrypto.readFrame
import io.sonora.feature.connect.ConnectCrypto.writeFrame
import io.sonora.feature.connect.ConnectWire.ID_PATTERN
import io.sonora.feature.connect.ConnectWire.KDF_LABEL
import io.sonora.feature.connect.ConnectWire.NAME_MAX
import io.sonora.feature.connect.ConnectWire.PAIRING_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.PROTOCOL
import io.sonora.feature.connect.ConnectWire.READ_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.b64
import io.sonora.feature.connect.ConnectWire.unb64
import kmpcommon.log.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.stringOrNull
import java.io.IOException
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement

/** The two pairing transports: a TCP socket on the network, or a link-code topic on the relay. */
internal interface PairLink {
    suspend fun send(frame: JsonObject)

    /** Throws [IOException] when nothing comes within [timeoutMs]. */
    suspend fun receive(timeoutMs: Long): JsonObject

    fun close()
}

internal class SocketLink(private val socket: Socket) : PairLink {
    override suspend fun send(frame: JsonObject) = withContext(Dispatchers.IO) { writeFrame(socket, frame) }

    override suspend fun receive(timeoutMs: Long): JsonObject = withContext(Dispatchers.IO) {
        socket.soTimeout = timeoutMs.toInt()
        readFrame(socket)
    }

    override fun close() = socket.close()
}

/**
 * Pairing agrees an ECDH (P-256) key that both users check as a row of emoji, or that a scanned QR's token proves.
 * [onPaired] keeps the new pairing.
 */
internal class Pairing(
    private val scope: CoroutineScope,
    private val log: Logger?,
    private val myId: suspend () -> String,
    private val deviceName: StateFlow<String>,
    private val onPaired: suspend (PairedDevice) -> Unit,
) {
    private class PendingPairing(val decision: CompletableDeferred<Boolean>)

    private val pairingState = MutableStateFlow<ConnectPairing?>(null)
    val pairing: StateFlow<ConnectPairing?> = pairingState

    @Volatile private var pending: PendingPairing? = null

    /** The token of this device's open QR invite, used once. */
    @Volatile var qrToken: ByteArray? = null

    val busy: Boolean get() = pending != null

    fun confirm() {
        pairingState.update { it?.copy(confirmedHere = true) }
        pending?.decision?.complete(true)
    }

    fun cancel() {
        pending?.decision?.complete(false)
    }

    suspend fun answer(socket: Socket, hello: JsonObject) {
        if (pending != null) {
            writeFrame(socket, buildJsonObject { put("t", "confirm"); put("ok", false) })
            return
        }
        run(SocketLink(socket), hello)
    }

    /**
     * Both sides: swap keys, show the code, then swap the users' verdicts. [theirHello] is set on the answering side.
     * With a scanned QR's [qr] token, or a hello naming this device's open QR invite, each side proves it knows the
     * token instead of the users comparing emoji. Returns the other device's id.
     */
    suspend fun run(link: PairLink, theirHello: JsonObject?, qr: ByteArray? = null): String {
        val myId = myId()
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), ConnectCrypto.random) }.generateKeyPair()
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
        val secret = try {
            KeyAgreement.getInstance("ECDH").apply { init(keys.private); doPhase(theirKey, true) }.generateSecret()
        } catch (e: java.security.GeneralSecurityException) {
            throw ConnectException(Reason.Failed, "bad pairing key", e)
        }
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
            onPaired(PairedDevice(peerId, peerName, key))
            return peerId
        }

        val decision = CompletableDeferred<Boolean>()
        pending = PendingPairing(decision)
        pairingState.value = ConnectPairing(peerId, peerName, ConnectCrypto.code(key), incoming = theirHello != null, confirmedHere = false)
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
            onPaired(PairedDevice(peerId, peerName, key))
            return peerId
        } finally {
            pending = null
            pairingState.value = null
            link.close()
            remote.cancel()
        }
    }
}
