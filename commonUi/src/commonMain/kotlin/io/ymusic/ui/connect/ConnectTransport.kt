package io.ymusic.ui.connect

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

/**
 * Another Sonora device: one seen on this network, one paired with this device, or both. [remote] when it is
 * reached over the internet relay rather than this network.
 */
data class ConnectPeer(val id: String, val name: String, val paired: Boolean, val online: Boolean, val remote: Boolean = false)

/**
 * A pairing waiting on the user: both devices show the same [code] and each user confirms it. [incoming] when the
 * other device asked; [confirmedHere] once this device's user has confirmed.
 */
data class ConnectPairing(
    val peerId: String,
    val peerName: String,
    val code: String,
    val incoming: Boolean,
    val confirmedHere: Boolean,
)

/** Why a Connect action failed, for the message the user sees. */
class ConnectException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason { Offline, NotPaired, NothingToPlay, Refused, Busy, Failed }
}

/**
 * How this device finds, pairs with and talks to other Sonora devices; the shell provides it. Paired devices
 * exchange end-to-end encrypted JSON requests, each answered by one JSON response.
 */
interface ConnectTransport {
    val enabled: StateFlow<Boolean>

    suspend fun setEnabled(on: Boolean)

    /** Paired devices are also reached over the internet, through [relayServer]. */
    val internet: StateFlow<Boolean>

    suspend fun setInternet(on: Boolean)

    /** The ntfy server that relays sealed messages between devices on different networks. */
    val relayServer: StateFlow<String>

    suspend fun setRelayServer(url: String)

    /** A fresh code another device can enter to pair over the internet. */
    fun newLinkCode(): String

    /**
     * Pairs over the internet through a link code: [showing] waits for the device that enters [code], otherwise this
     * device entered it. Returns once both users confirmed the emoji; throws [ConnectException] otherwise.
     */
    suspend fun pairWithCode(code: String, showing: Boolean)

    /**
     * What this device's QR shows so a phone on the same network can pair by scanning it, with no emoji to compare;
     * one invite at a time, used once. Null while Connect is off or has no network address yet.
     */
    suspend fun newQrInvite(): String?

    /** Pairs with the device whose [newQrInvite] was scanned; returns its id. Throws [ConnectException]. */
    suspend fun pairWithQr(invite: String): String

    /** The relay channel of the listening room named by [code] (a [newLinkCode]); throws [ConnectException] for a bad code. */
    fun room(code: String): RoomLink

    /** This device's name as other devices list it. */
    val deviceName: StateFlow<String>

    suspend fun setDeviceName(name: String)

    val peers: StateFlow<List<ConnectPeer>>

    val pairing: StateFlow<ConnectPairing?>

    /** Asks [peerId] to pair; returns once both users confirmed the code. Throws [ConnectException] otherwise. */
    suspend fun pair(peerId: String)

    fun confirmPairing()

    fun cancelPairing()

    suspend fun forget(peerId: String)

    /** One request to a paired, online device and its answer. Throws [ConnectException]. */
    suspend fun request(peerId: String, message: JsonObject): JsonObject

    /** Answers paired devices' requests from now on; the handler's throw goes back as a failure. */
    fun serve(handler: suspend (peerId: String, message: JsonObject) -> JsonObject)
}

/** A listening room's channel: every member sees what the others send, sealed with a key only the room code gives. */
interface RoomLink {
    /** What the other members send, and an empty object each time the channel (re)opens; collecting it keeps this member in the room. */
    val messages: Flow<JsonObject>

    /** Throws [ConnectException] when the relay can't take it. */
    suspend fun send(message: JsonObject)
}
