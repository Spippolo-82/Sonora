package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

/** What a Sonora device is, as it says itself; [Unknown] for one that does not say. */
enum class DeviceKind { Unknown, Phone, Tablet, Computer, Tv }

/**
 * Another Sonora device: one seen on this network, one paired with this device, or both. [remote] when it is
 * reached over the internet relay rather than this network; [outdated] when its Sonora is too old to pair with
 * this one.
 */
data class ConnectPeer(
    val id: String,
    val name: String,
    val paired: Boolean,
    val online: Boolean,
    val remote: Boolean = false,
    val kind: DeviceKind = DeviceKind.Unknown,
    val outdated: Boolean = false,
)

/** Why a Connect action failed, for the message the user sees. */
class ConnectException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** [Outdated]: the other device runs a Sonora too old to pair with this one. */
    enum class Reason { Offline, NotPaired, NothingToPlay, Refused, Busy, Failed, Outdated }
}

/** A listening room's channel: every member sees what the others send, sealed with a key only the room code gives. */
interface RoomLink {
    /** What the other members send, and an empty object each time the channel (re)opens; collecting it keeps this member in the room. */
    val messages: Flow<JsonObject>

    /** Throws [ConnectException] when the relay can't take it. */
    suspend fun send(message: JsonObject)
}

/**
 * Sonora Connect as the app and other features use it: the user's other Sonora devices, end-to-end encrypted
 * requests to them, and listening rooms. Each request is a JSON object whose `t` names its type.
 */
interface ConnectFeature : AppFeatureComponent {
    val enabled: StateFlow<Boolean>

    suspend fun setEnabled(on: Boolean)

    /** Paired devices are also reached over the internet. */
    val internet: StateFlow<Boolean>

    /** This device's name as other devices list it. */
    val deviceName: StateFlow<String>

    val peers: StateFlow<List<ConnectPeer>>

    /** A fresh code for a room or for pairing over the internet. */
    fun newLinkCode(): String

    /**
     * What this device's QR shows so a phone on the same network can pair by scanning it; one invite at a time,
     * used once and within [QR_INVITE_LIFE_MS]: a screen that still shows one then asks for the next. Null while
     * Connect is off or has no network address yet.
     */
    suspend fun newQrInvite(): String?

    /** Pairs with the device whose [newQrInvite] was scanned; returns its id. Throws [ConnectException]. */
    suspend fun pairWithQr(invite: String): String

    /** The relay channel of the listening room named by [code] (a [newLinkCode]); throws [ConnectException] for a bad code. */
    fun room(code: String): RoomLink

    /** One request to a paired, online device and its answer. Throws [ConnectException]. */
    suspend fun request(peerId: String, message: JsonObject): JsonObject

    /** Answers linked devices' requests of [type] with [handler], run on the main thread; its throw goes back as a failure. */
    fun handle(type: String, handler: suspend (peerId: String, message: JsonObject) -> JsonObject)

    /** The message the user sees for [error]. */
    suspend fun errorMessage(error: ConnectException): String

    companion object {
        const val QR_INVITE_LIFE_MS = 5 * 60_000L
    }
}
