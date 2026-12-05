package io.ymusic.ui.connect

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
