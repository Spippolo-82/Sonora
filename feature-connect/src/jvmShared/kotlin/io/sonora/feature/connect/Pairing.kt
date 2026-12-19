package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.feature.connect.ConnectCrypto.commitment
import io.sonora.feature.connect.ConnectCrypto.pairKey
import io.sonora.feature.connect.ConnectCrypto.qrProof
import io.sonora.feature.connect.ConnectCrypto.readFrame
import io.sonora.feature.connect.ConnectCrypto.writeFrame
import io.sonora.feature.connect.ConnectWire.COMMIT_NONCE_BYTES
import io.sonora.feature.connect.ConnectWire.ID_PATTERN
import io.sonora.feature.connect.ConnectWire.MAX_OUTDATED_ASKS
import io.sonora.feature.connect.ConnectWire.NAME_MAX
import io.sonora.feature.connect.ConnectWire.PAIRING_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.PROTOCOL
import io.sonora.feature.connect.ConnectWire.QR_VALID_MS
import io.sonora.feature.connect.ConnectWire.READ_TIMEOUT_MS
import io.sonora.feature.connect.ConnectWire.b64
import io.sonora.feature.connect.ConnectWire.unb64
import kmpcommon.log.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.stringOrNull
import java.io.IOException
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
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
 * The asking device first sends only a commitment to its key and shows the key after the answering device sent its
 * own, so neither can pick a key to steer the emoji. [onPaired] keeps the new pairing.
 */
internal class Pairing(
    private val scope: CoroutineScope,
    private val log: Logger?,
    private val myId: suspend () -> String,
    private val deviceName: StateFlow<String>,
    private val onPaired: suspend (PairedDevice) -> Unit,
) {
    private class PendingPairing(val decision: CompletableDeferred<Boolean>)

    private class QrInvite(val token: ByteArray, val untilMs: Long)

    private class Agreed(val peerId: String, val peerName: String, val key: ByteArray, val qr: Boolean)

    private val pairingState = MutableStateFlow<ConnectPairing?>(null)
    val pairing: StateFlow<ConnectPairing?> = pairingState

    @Volatile private var pending: PendingPairing? = null

    @Volatile private var qrInvite: QrInvite? = null

    private val refusedOutdated = MutableSharedFlow<String>(extraBufferCapacity = MAX_OUTDATED_ASKS)
    private val toldOutdated = ConcurrentHashMap.newKeySet<String>()

    /** The name of each device refused for pairing the old way, once per device and for a few devices only. */
    val outdatedAsks: Flow<String> = refusedOutdated

    val busy: Boolean get() = pending != null

    /** [token] is this device's open QR invite from now on, used once and within [QR_VALID_MS]. */
    fun openQrInvite(token: ByteArray) {
        qrInvite = QrInvite(token, System.currentTimeMillis() + QR_VALID_MS)
    }

    fun closeQrInvite() {
        qrInvite = null
    }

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
     * Both sides: agree the key, show the code, then swap the users' verdicts. [theirHello] is set on the answering
     * side. With a scanned QR's [qr] token, or a hello naming this device's open QR invite, each side proves it knows
     * the token instead of the users comparing emoji. Returns the other device's id.
     */
    suspend fun run(link: PairLink, theirHello: JsonObject?, qr: ByteArray? = null): String {
        val myId = myId()
        val agreed = if (theirHello == null) ask(link, myId, qr != null) else answer(link, myId, theirHello)
        val peerId = agreed.peerId
        val key = agreed.key
        val paired = PairedDevice(peerId, agreed.peerName, key, signsBeacons = true)

        val token = qr ?: if (agreed.qr) takeQrInvite() ?: throw ConnectException(Reason.Refused, "no QR invite open") else null
        if (token != null) {
            link.send(buildJsonObject { put("t", "proof"); put("mac", b64(qrProof(token, key, myId))) })
            val theirs = link.receive(READ_TIMEOUT_MS.toLong())
            val proven = theirs.stringOrNull("t") == "proof" && MessageDigest.isEqual(unb64(theirs.stringOrNull("mac")), qrProof(token, key, peerId))
            link.close()
            if (!proven) throw ConnectException(Reason.Refused, "pairing with $peerId: the QR proof does not match")
            onPaired(paired)
            return peerId
        }

        val decision = CompletableDeferred<Boolean>()
        pending = PendingPairing(decision)
        pairingState.value = ConnectPairing(peerId, agreed.peerName, ConnectCrypto.code(key), incoming = theirHello != null, confirmedHere = false)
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
            onPaired(paired)
            return peerId
        } finally {
            pending = null
            pairingState.value = null
            link.close()
            remote.cancel()
        }
    }

    private suspend fun ask(link: PairLink, myId: String, qr: Boolean): Agreed {
        val keys = newKeys()
        val nonce = ByteArray(COMMIT_NONCE_BYTES).also(ConnectCrypto.random::nextBytes)
        link.send(
            hello(myId) {
                put("commit", b64(commitment(nonce, keys.public.encoded, myId)))
                if (qr) put("qr", true)
            },
        )
        val theirs = link.receive(READ_TIMEOUT_MS.toLong())
        if (theirs.stringOrNull("t") == "confirm") throw ConnectException(Reason.Refused, "the other device is pairing already")
        val (peerId, peerName) = who(theirs, myId)
        val theirKey = unb64(theirs.stringOrNull("pub"))
        val secret = secret(keys, theirKey)
        link.send(buildJsonObject { put("t", "reveal"); put("pub", b64(keys.public.encoded)); put("nonce", b64(nonce)) })
        return Agreed(peerId, peerName, pairKey(secret, myId, peerId, keys.public.encoded, theirKey, nonce), qr)
    }

    private suspend fun answer(link: PairLink, myId: String, theirs: JsonObject): Agreed {
        val (peerId, peerName) = try {
            who(theirs, myId)
        } catch (e: ConnectException) {
            link.send(buildJsonObject { put("t", "confirm"); put("ok", false) })
            if (e.reason == Reason.Outdated) tellOutdated(theirs)
            throw e
        }
        val commit = unb64(theirs.stringOrNull("commit"))
        val keys = newKeys()
        link.send(hello(myId) { put("pub", b64(keys.public.encoded)) })
        val reveal = link.receive(READ_TIMEOUT_MS.toLong())
        if (reveal.stringOrNull("t") != "reveal") throw ConnectException(Reason.Failed, "pairing with $peerId: no key shown")
        val theirKey = unb64(reveal.stringOrNull("pub"))
        val nonce = unb64(reveal.stringOrNull("nonce")).takeIf { it.size == COMMIT_NONCE_BYTES }
            ?: throw ConnectException(Reason.Failed, "pairing with $peerId: bad nonce")
        if (!MessageDigest.isEqual(commit, commitment(nonce, theirKey, peerId))) {
            throw ConnectException(Reason.Failed, "pairing with $peerId: the key shown is not the one committed to")
        }
        val secret = secret(keys, theirKey)
        return Agreed(peerId, peerName, pairKey(secret, peerId, myId, theirKey, keys.public.encoded, nonce), theirs.boolOrNull("qr") == true)
    }

    private fun hello(myId: String, more: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        put("t", "pair")
        put("v", PROTOCOL)
        put("id", myId)
        put("name", deviceName.value)
        more()
    }

    /** The id and name a hello gives. A hello of an earlier protocol has no commitment to offer or to check. */
    private fun who(hello: JsonObject, myId: String): Pair<String, String> {
        if ((hello.intOrNull("v") ?: 1) < PROTOCOL) throw ConnectException(Reason.Outdated, "the other device pairs the old way")
        val id = hello.stringOrNull("id")?.takeIf { ID_PATTERN.matches(it) && it != myId } ?: throw ConnectException(Reason.Failed, "bad pairing id")
        val name = hello.stringOrNull("name")?.take(NAME_MAX) ?: throw ConnectException(Reason.Failed, "bad pairing name")
        return id to name
    }

    /** Anyone on the network can send an old hello, so only the first few devices are told of. */
    private fun tellOutdated(hello: JsonObject) {
        val name = hello.stringOrNull("name")?.trim()?.take(NAME_MAX)?.takeIf { it.isNotEmpty() } ?: return
        val who = hello.stringOrNull("id")?.takeIf(ID_PATTERN::matches) ?: name
        if (toldOutdated.size < MAX_OUTDATED_ASKS && toldOutdated.add(who)) refusedOutdated.tryEmit(name)
    }

    private fun takeQrInvite(): ByteArray? {
        val invite = qrInvite ?: return null
        qrInvite = null
        return invite.token.takeIf { System.currentTimeMillis() < invite.untilMs }
    }

    private fun newKeys(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), ConnectCrypto.random) }.generateKeyPair()

    private fun secret(mine: KeyPair, theirKey: ByteArray): ByteArray = try {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirKey))
        KeyAgreement.getInstance("ECDH").apply { init(mine.private); doPhase(key, true) }.generateSecret()
    } catch (e: java.security.GeneralSecurityException) {
        throw ConnectException(Reason.Failed, "bad pairing key", e)
    }
}
