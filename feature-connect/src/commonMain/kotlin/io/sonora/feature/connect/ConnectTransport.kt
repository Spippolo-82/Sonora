package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.ConnectPeer
import io.sonora.core.spi.DeviceKind
import io.sonora.core.spi.RoomLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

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
     * one invite at a time, used once and within [ConnectFeature.QR_INVITE_LIFE_MS]. Null while Connect is off or has no network
     * address yet.
     */
    suspend fun newQrInvite(): String?

    /** Pairs with the device whose [newQrInvite] was scanned; returns its id. Throws [ConnectException]. */
    suspend fun pairWithQr(invite: String): String

    /** The relay channel of the listening room named by [code] (a [newLinkCode]); throws [ConnectException] for a bad code. */
    fun room(code: String): RoomLink

    /** This device's name as other devices list it. */
    val deviceName: StateFlow<String>

    /** What this device tells the others it is. */
    val deviceKind: DeviceKind

    suspend fun setDeviceName(name: String)

    val peers: StateFlow<List<ConnectPeer>>

    val pairing: StateFlow<ConnectPairing?>

    /** The name of each device that asked to pair and was refused because its Sonora is too old, once per device. */
    val outdatedAsks: Flow<String>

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
